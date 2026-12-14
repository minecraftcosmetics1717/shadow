package com.ghosts.abyss.movement.dash;

import com.ghosts.abyss.combat.CombatManager;
import com.ghosts.abyss.combat.chain.ChainController;
import com.ghosts.abyss.domain.surehit.SimpleDomainController;
import com.ghosts.abyss.mixin.dash.DashCombatAccess;
import com.ghosts.abyss.movement.MovementReinforcement;
import com.ghosts.abyss.reinforcement.ReinforcementData;
import com.ghosts.abyss.reinforcement.ReinforcementStat;
import com.ghosts.abyss.vessel.VesselAwakening;
import com.ghosts.abyss.vessel.VesselPossession;
import net.mcreator.jujutsucraft.init.JujutsucraftModMobEffects;
import net.mcreator.jujutsucraft.network.JujutsucraftModVariables;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffects;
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
    public static final int DURATION=6, BASE_COOLDOWN=40;
    public static final double BASE_DISTANCE=4D;
    private static final String READY="abyss_dash_ready", COOLDOWN="abyss_dash_cooldown";
    private static final Map<UUID,State> STATES=new HashMap<>();
    private DashController(){}
    private static final class State {
        final ServerLevel level;final Vec3 direction;final double speed;
        int remaining=DURATION, lastStep=Integer.MIN_VALUE;
        State(ServerPlayer p,Vec3 direction,double distance){level=p.serverLevel();this.direction=direction;speed=distance/DURATION;}
    }
    public static boolean active(ServerPlayer p){return STATES.containsKey(p.getUUID());}
    private static long now(ServerPlayer p){return p.server.overworld().getGameTime();}
    private static int remaining(ServerPlayer p){return (int)Math.max(0,Math.min(BASE_COOLDOWN,p.getPersistentData().getLong(READY)-now(p)));}
    private static int cooldown(ServerPlayer p){return Math.max(24,(int)Math.round(BASE_COOLDOWN*(1D-.02D*ReinforcementData.level(p,ReinforcementStat.AGILITY))));}
    private static void syncCooldown(ServerPlayer p){DashNetwork.cooldown(p,remaining(p),Math.max(1,p.getPersistentData().getInt(COOLDOWN)));}
    private static boolean staggered(ServerPlayer p){Integer deadline=DashCombatAccess.abyss$staggerDeadlines().get(p.getUUID());return deadline!=null&&p.server.getTickCount()-deadline<0;}
    private static boolean valid(ServerPlayer p){
        if(!p.isAlive()||p.isRemoved()||p.isSpectator()||p.isPassenger()||p.isFallFlying()||p.getAbilities().flying||p.isInWaterOrBubble()||p.isInLava()
                ||VesselAwakening.isAwakening(p)||VesselPossession.isActive(p)||SimpleDomainController.nativeCast(p)
                ||p.hasEffect(JujutsucraftModMobEffects.CURSED_TECHNIQUE.get())||p.hasEffect(JujutsucraftModMobEffects.DAMAGE_EFFECT.get())
                ||p.getPersistentData().getDouble("skill")!=0D||p.isUsingItem()||staggered(p))return false;
        var slow=p.getEffect(MobEffects.MOVEMENT_SLOWDOWN);if(slow!=null&&slow.getAmplifier()>=7)return false;
        return p.getCapability(JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY).map(v->v.PlayerCurseTechnique!=0D).orElse(false);
    }
    /** Innate body bonuses are deliberately smaller than walking-speed multipliers. */
    private static double distance(ServerPlayer p){
        if(MovementReinforcement.fullRestriction(p))return 6D;
        var v=p.getCapability(JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY).orElse(null);
        if(v==null)return BASE_DISTANCE;
        double ct=v.SecondTechnique?v.PlayerCurseTechnique2:v.PlayerCurseTechnique;
        if(ct==21D||v.PlayerCurseTechnique==21D)return 4.8D;
        if(ct==2D||ct==7D)return 5D;
        if(ct==1D||p.hasEffect(JujutsucraftModMobEffects.SUKUNA_EFFECT.get()))return 4.8D;
        return BASE_DISTANCE;
    }
    public static void request(ServerPlayer p,int forward,int left){
        if(active(p)||remaining(p)>0||!p.onGround()||!valid(p))return;
        var phase=CombatManager.phase(p);
        if(phase==CombatManager.Phase.ATTACKING||phase==CombatManager.Phase.STAGGERED||ChainController.active(p))return;
        if(forward==0&&left==0)forward=-1;
        double yaw=Math.toRadians(p.getYRot());
        Vec3 dir=new Vec3(-Math.sin(yaw)*forward+Math.cos(yaw)*left,0D,Math.cos(yaw)*forward+Math.sin(yaw)*left).normalize();
        if(!Double.isFinite(dir.x)||!Double.isFinite(dir.z)||dir.lengthSqr()<.9D)return;
        State s=new State(p,dir,distance(p));
        if(!clearStep(p,s))return;
        // Cancel ordinary block and any pending noncommitted attack, but never erase a stagger timer.
        DashCombatAccess.abyss$clearCombat(p);
        p.setSprinting(false);
        STATES.put(p.getUUID(),s);
        int cooldown=cooldown(p);p.getPersistentData().putLong(READY,now(p)+cooldown);p.getPersistentData().putInt(COOLDOWN,cooldown);
        syncCooldown(p);DashNetwork.pose(p,true,dir,DURATION);step(p,s);
    }
    private static boolean clearStep(ServerPlayer p,State s){
        // Conservative horizontal collision samples also prevent crossing a thin obstacle in one tick.
        for(double f:new double[]{.25D,.5D,.75D,1D})if(!p.level().noCollision(p,p.getBoundingBox().move(s.direction.scale(s.speed*f))))return false;
        return true;
    }
    private static void velocity(ServerPlayer p,Vec3 v){p.setDeltaMovement(v);p.connection.send(new ClientboundSetEntityMotionPacket(p));}
    private static void step(ServerPlayer p,State s){
        s.lastStep=p.server.getTickCount();s.remaining--;
        // Keep gravity, jumps/falls and vertical motion under vanilla control.
        Vec3 old=p.getDeltaMovement();velocity(p,new Vec3(s.direction.x*s.speed,old.y,s.direction.z*s.speed));
    }
    private static void stop(ServerPlayer p,boolean brake){
        State s=STATES.remove(p.getUUID());if(s==null)return;
        if(brake&&p.isAlive()&&p.level()==s.level){Vec3 v=p.getDeltaMovement();velocity(p,new Vec3(v.x*.18D,v.y,v.z*.18D));}
        DashNetwork.pose(p,false,s.direction,0);
    }
    @SubscribeEvent(priority=EventPriority.LOWEST) public static void tick(TickEvent.PlayerTickEvent e){
        if(e.phase!=TickEvent.Phase.END||!(e.player instanceof ServerPlayer p))return;
        State s=STATES.get(p.getUUID());if(s==null)return;
        if(p.level()!=s.level||!valid(p)){stop(p,false);return;}
        if(s.lastStep==p.server.getTickCount())return;
        if(s.remaining<=0||!clearStep(p,s)){stop(p,true);return;}
        step(p,s);
    }
    /** A hit cancels the remaining movement; do not overwrite the attack's knockback. */
    @SubscribeEvent(priority=EventPriority.LOWEST) public static void hurt(LivingHurtEvent e){if(!(e.getEntity() instanceof ServerPlayer p)||e.getAmount()<=0F)return;
        var key=e.getSource().typeHolder().unwrapKey().orElse(null);
        if(key!=null&&key.location().getNamespace().equals("jujutsucraft")&&key.location().getPath().equals("start_animation"))return;
        stop(p,false);}
    @SubscribeEvent(priority=EventPriority.HIGHEST) public static void attack(AttackEntityEvent e){if(e.getEntity() instanceof ServerPlayer p&&active(p))e.setCanceled(true);}
    @SubscribeEvent public static void login(PlayerEvent.PlayerLoggedInEvent e){if(e.getEntity() instanceof ServerPlayer p){p.getPersistentData().putBoolean("PRESS_S",false);p.removeEffect(JujutsucraftModMobEffects.COOLDOWN_TIME_BACK_STEP.get());syncCooldown(p);}}
    @SubscribeEvent public static void logout(PlayerEvent.PlayerLoggedOutEvent e){if(e.getEntity() instanceof ServerPlayer p)stop(p,false);}
    @SubscribeEvent public static void dimension(PlayerEvent.PlayerChangedDimensionEvent e){if(e.getEntity() instanceof ServerPlayer p){stop(p,false);syncCooldown(p);}}
    @SubscribeEvent public static void clone(PlayerEvent.Clone e){if(e.getOriginal() instanceof ServerPlayer p)stop(p,false);}
    @SubscribeEvent public static void respawn(PlayerEvent.PlayerRespawnEvent e){if(e.getEntity() instanceof ServerPlayer p)syncCooldown(p);}
    @SubscribeEvent public static void tracking(PlayerEvent.StartTracking e){if(e.getEntity() instanceof ServerPlayer viewer&&e.getTarget() instanceof ServerPlayer p){State s=STATES.get(p.getUUID());if(s!=null)DashNetwork.poseTo(viewer,p,s.direction,Math.max(1,s.remaining));}}
    @SubscribeEvent public static void stopped(ServerStoppedEvent e){STATES.clear();}
}
