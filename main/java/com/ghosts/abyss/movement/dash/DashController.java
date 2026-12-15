package com.ghosts.abyss.movement.dash;

import com.ghosts.abyss.combat.CombatManager;
import com.ghosts.abyss.combat.chain.ChainController;
import com.ghosts.abyss.domain.surehit.SimpleDomainController;
import com.ghosts.abyss.mixin.dash.DashCombatAccess;
import com.ghosts.abyss.reinforcement.ReinforcementData;
import com.ghosts.abyss.reinforcement.ReinforcementStat;
import com.ghosts.abyss.vessel.VesselAwakening;
import com.ghosts.abyss.vessel.VesselPossession;
import net.mcreator.jujutsucraft.init.JujutsucraftModMobEffects;
import net.mcreator.jujutsucraft.network.JujutsucraftModVariables;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Server validates each dash, drives horizontal velocity, and never teleports through blocks. */
@Mod.EventBusSubscriber(modid="abyss",bus=Mod.EventBusSubscriber.Bus.FORGE)
public final class DashController {
    public static final int DURATION=3, BASE_COOLDOWN=100;
    // Attribute .1 is vanilla walking speed. Use a gently compressed scaling curve
    // to let reinforcement, innate movement and temporary bonuses all matter.
    public static final double BASE_BURST_SPEED=1.85D, MOMENTUM_WEIGHT=1.0D;
    public static final double MIN_BURST_SPEED=.75D, MAX_BURST_SPEED=3.50D;
    private static final int MOMENTUM_RECOVERY_TICKS=8;
    private static final String READY="abyss_dash_ready", COOLDOWN="abyss_dash_cooldown";
    private static final Map<UUID,State> STATES=new HashMap<>();
    private static final Map<UUID,MotionSample> MOTION=new HashMap<>();
    private static final Map<UUID,Integer> SAMPLE_AFTER=new HashMap<>();
    private record MotionSample(ServerLevel level,Vec3 position,int tick,Vec3 motion){}
    private DashController(){}
    private static final class State {
        final ServerLevel level;final Vec3 direction;final double speed;
        int remaining=DURATION, lastStep=Integer.MIN_VALUE;
        State(ServerPlayer p,Vec3 direction,double speed){
            level=p.serverLevel();this.direction=direction;this.speed=speed;
        }
    }
    public static boolean active(ServerPlayer p){return STATES.containsKey(p.getUUID());}
    private static long now(ServerPlayer p){return p.server.overworld().getGameTime();}
    private static int remaining(ServerPlayer p){return (int)Math.max(0,Math.min(BASE_COOLDOWN,p.getPersistentData().getLong(READY)-now(p)));}
    private static int cooldown(ServerPlayer p){return Math.max(60,(int)Math.round(BASE_COOLDOWN*(1D-.02D*ReinforcementData.level(p,ReinforcementStat.AGILITY))));}
    private static void syncCooldown(ServerPlayer p){
        int total=p.getPersistentData().getInt(COOLDOWN);
        DashNetwork.cooldown(p,remaining(p),total>0?total:cooldown(p));
    }
    private static boolean staggered(ServerPlayer p){Integer deadline=DashCombatAccess.abyss$staggerDeadlines().get(p.getUUID());return deadline!=null&&p.server.getTickCount()-deadline<0;}
    private static boolean valid(ServerPlayer p){
        if(!p.isAlive()||p.isRemoved()||p.isSpectator()||p.isPassenger()||p.isFallFlying()||p.getAbilities().flying||p.isInWaterOrBubble()||p.isInLava()
                ||VesselAwakening.isAwakening(p)||VesselPossession.isActive(p)||SimpleDomainController.nativeCast(p)
                ||p.hasEffect(JujutsucraftModMobEffects.CURSED_TECHNIQUE.get())||p.hasEffect(JujutsucraftModMobEffects.DAMAGE_EFFECT.get())
                ||p.getPersistentData().getDouble("skill")!=0D||p.isUsingItem()||staggered(p))return false;
        var slow=p.getEffect(MobEffects.MOVEMENT_SLOWDOWN);if(slow!=null&&slow.getAmplifier()>=7)return false;
        return p.getCapability(JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY).map(v->v.PlayerCurseTechnique!=0D).orElse(false);
    }
    private static double movementSpeed(ServerPlayer p){
        double value=p.getAttributeValue(Attributes.MOVEMENT_SPEED);
        return Double.isFinite(value)?Math.max(.01D,value):.1D;
    }
    private static Vec3 horizontal(Vec3 v){return new Vec3(v.x,0D,v.z);}
    private static boolean plausible(Vec3 v,double limit){
        return Double.isFinite(v.x)&&Double.isFinite(v.z)&&v.horizontalDistanceSqr()<=limit*limit;
    }
    private static double momentumLimit(ServerPlayer p){
        // Ignore teleports and unusually large packet jumps instead of rewarding them.
        return Math.min(1.4D,Math.max(.55D,movementSpeed(p)*5D));
    }
    private static void sampleMotion(ServerPlayer p){
        UUID id=p.getUUID();int tick=p.server.getTickCount();
        Integer after=SAMPLE_AFTER.get(id);
        if(after!=null&&tick-after<0){MOTION.remove(id);return;}
        SAMPLE_AFTER.remove(id);
        MotionSample old=MOTION.get(id);
        Vec3 position=p.position(), motion=Vec3.ZERO;
        if(old!=null&&old.level()==p.serverLevel()&&tick-old.tick()==1){
            Vec3 delta=horizontal(position.subtract(old.position()));
            if(plausible(delta,momentumLimit(p)))motion=delta;
        }
        MOTION.put(id,new MotionSample(p.serverLevel(),position,tick,motion));
    }
    private static Vec3 incomingMotion(ServerPlayer p){
        UUID id=p.getUUID();int tick=p.server.getTickCount();
        Integer after=SAMPLE_AFTER.get(id);
        if(after!=null&&tick-after<0)return Vec3.ZERO;
        MotionSample sample=MOTION.get(id);
        double limit=momentumLimit(p);
        if(sample!=null&&sample.level()==p.serverLevel()&&tick-sample.tick()>=0&&tick-sample.tick()<=2){
            // ServerPlayer's stored velocity does not always reflect client walking.
            // Prefer recent actual displacement, including this tick's move if available.
            Vec3 latest=horizontal(p.position().subtract(sample.position()));
            if(latest.horizontalDistanceSqr()>1E-6D&&plausible(latest,limit))return latest;
            if(plausible(sample.motion(),limit))return sample.motion();
        }
        Vec3 motion=horizontal(p.getDeltaMovement());
        return plausible(motion,limit)?motion:Vec3.ZERO;
    }
    private static double burstSpeed(ServerPlayer p,Vec3 momentum){
        double ratio=movementSpeed(p)/.1D;
        double speed=BASE_BURST_SPEED*Math.sqrt(ratio)+MOMENTUM_WEIGHT*momentum.horizontalDistance();
        return Math.max(MIN_BURST_SPEED,Math.min(MAX_BURST_SPEED,speed));
    }
    private static void forgetMotion(ServerPlayer p){MOTION.remove(p.getUUID());SAMPLE_AFTER.remove(p.getUUID());}
    private static void suppressSamples(ServerPlayer p){
        MOTION.remove(p.getUUID());SAMPLE_AFTER.put(p.getUUID(),p.server.getTickCount()+MOMENTUM_RECOVERY_TICKS);
    }
    public static void request(ServerPlayer p,int forward,int left){
        if(active(p)||remaining(p)>0||!valid(p))return;
        var phase=CombatManager.phase(p);
        if(phase==CombatManager.Phase.ATTACKING||phase==CombatManager.Phase.STAGGERED||ChainController.active(p))return;
        if(forward==0&&left==0)forward=-1;
        double yaw=Math.toRadians(p.getYRot());
        Vec3 dir=new Vec3(-Math.sin(yaw)*forward+Math.cos(yaw)*left,0D,Math.cos(yaw)*forward+Math.sin(yaw)*left).normalize();
        if(!Double.isFinite(dir.x)||!Double.isFinite(dir.z)||dir.lengthSqr()<.9D)return;
        // A blocking speed penalty must not become the dash's speed multiplier.
        // Clear ordinary block and pending noncommitted attacks, retaining stagger timers.
        Vec3 momentum=incomingMotion(p);
        DashCombatAccess.abyss$clearCombat(p);
        State s=new State(p,dir,burstSpeed(p,momentum));
        if(!clearStep(p,s))return;
        // Keep the vanilla sprint state and let movement keys remain usable.
        MOTION.remove(p.getUUID());
        STATES.put(p.getUUID(),s);
        DashLandingGuard.begin(p);
        int cooldown=cooldown(p);p.getPersistentData().putLong(READY,now(p)+cooldown);p.getPersistentData().putInt(COOLDOWN,cooldown);
        syncCooldown(p);DashNetwork.pose(p,true,dir,DURATION);step(p,s);
    }
    private static boolean clearStep(ServerPlayer p,State s){
        // Conservative horizontal collision samples also prevent crossing a thin obstacle in one tick.
        int samples=Math.max(1,(int)Math.ceil(s.speed/.15D));
        for(int i=1;i<=samples;i++)if(!p.level().noCollision(p,p.getBoundingBox().move(s.direction.scale(s.speed*i/samples))))return false;
        return true;
    }
    private static void velocity(ServerPlayer p,Vec3 horizontal){
        // Do not replace LocalPlayer's Y velocity with a potentially stale server Y sample.
        Vec3 current=p.getDeltaMovement();
        p.setDeltaMovement(horizontal.x,current.y,horizontal.z);
        DashNetwork.velocity(p,horizontal.x,horizontal.z);
    }
    private static void step(ServerPlayer p,State s){
        s.lastStep=p.server.getTickCount();s.remaining--;
        // Keep gravity, jumps/falls and vertical motion under vanilla control.
        velocity(p,s.direction.scale(s.speed));
    }
    private static void stop(ServerPlayer p,boolean brake){
        State s=STATES.remove(p.getUUID());if(s==null)return;
        suppressSamples(p);
        // Only a physical obstruction brakes the horizontal burst. On normal completion
        // leave the last velocity untouched so vanilla friction, air drag and movement
        // input naturally carry the player forward. Damage/other interruptions likewise
        // never replace incoming knockback with a saved pre-dash velocity.
        if(brake&&p.isAlive()&&p.level()==s.level)velocity(p,Vec3.ZERO);
        DashNetwork.pose(p,false,s.direction,0);
    }
    @SubscribeEvent(priority=EventPriority.LOWEST) public static void tick(TickEvent.PlayerTickEvent e){
        if(e.phase!=TickEvent.Phase.END||!(e.player instanceof ServerPlayer p))return;
        DashLandingGuard.observe(p);
        State s=STATES.get(p.getUUID());
        if(s==null){if(p.isAlive()&&!p.isSpectator())sampleMotion(p);else forgetMotion(p);return;}
        if(p.level()!=s.level||!valid(p)){stop(p,false);return;}
        if(s.lastStep==p.server.getTickCount())return;
        if(s.remaining<=0){stop(p,false);return;}
        if(!clearStep(p,s)){stop(p,true);return;}
        step(p,s);
    }
    /** A hit cancels the remaining movement; do not overwrite the attack's knockback. */
    @SubscribeEvent(priority=EventPriority.LOWEST) public static void hurt(LivingHurtEvent e){if(!(e.getEntity() instanceof ServerPlayer p)||e.getAmount()<=0F)return;
        var key=e.getSource().typeHolder().unwrapKey().orElse(null);
        if(key!=null&&key.location().getNamespace().equals("jujutsucraft")&&key.location().getPath().equals("start_animation"))return;
        DashLandingGuard.clear(p);
        stop(p,false);}
    @SubscribeEvent(priority=EventPriority.HIGHEST) public static void attack(AttackEntityEvent e){if(e.getEntity() instanceof ServerPlayer p&&active(p))e.setCanceled(true);}
    @SubscribeEvent public static void login(PlayerEvent.PlayerLoggedInEvent e){if(e.getEntity() instanceof ServerPlayer p){p.getPersistentData().putBoolean("PRESS_S",false);p.removeEffect(JujutsucraftModMobEffects.COOLDOWN_TIME_BACK_STEP.get());syncCooldown(p);}}
    @SubscribeEvent public static void logout(PlayerEvent.PlayerLoggedOutEvent e){if(e.getEntity() instanceof ServerPlayer p){stop(p,false);forgetMotion(p);DashLandingGuard.clear(p);}}
    @SubscribeEvent public static void dimension(PlayerEvent.PlayerChangedDimensionEvent e){if(e.getEntity() instanceof ServerPlayer p){stop(p,false);forgetMotion(p);DashLandingGuard.clear(p);syncCooldown(p);}}
    @SubscribeEvent public static void clone(PlayerEvent.Clone e){if(e.getOriginal() instanceof ServerPlayer p){stop(p,false);forgetMotion(p);DashLandingGuard.clear(p);}}
    @SubscribeEvent public static void respawn(PlayerEvent.PlayerRespawnEvent e){if(e.getEntity() instanceof ServerPlayer p)syncCooldown(p);}
    @SubscribeEvent public static void tracking(PlayerEvent.StartTracking e){if(e.getEntity() instanceof ServerPlayer viewer&&e.getTarget() instanceof ServerPlayer p){State s=STATES.get(p.getUUID());if(s!=null)DashNetwork.poseTo(viewer,p,s.direction,Math.max(1,s.remaining));}}
    @SubscribeEvent public static void stopped(ServerStoppedEvent e){STATES.clear();MOTION.clear();SAMPLE_AFTER.clear();}
}
