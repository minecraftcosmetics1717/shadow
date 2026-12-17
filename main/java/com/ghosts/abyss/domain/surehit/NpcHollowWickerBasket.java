package com.ghosts.abyss.domain.surehit;

import com.ghosts.abyss.Abyss;
import com.ghosts.abyss.AbyssGamerules;
import com.ghosts.abyss.domain.core.DomainDimension;
import net.mcreator.jujutsucraft.init.JujutsucraftModMobEffects;
import net.mcreator.jujutsucraft.procedures.ActiveTickConditionProcedure;
import net.mcreator.jujutsucraft.procedures.GetEntityAnimationProcedure;
import net.mcreator.jujutsucraft.procedures.PlayAnimationEntity2Procedure;
import net.mcreator.jujutsucraft.procedures.AnimationResetProcedure;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import java.util.*;

/** NPC-only HWB. Native positive SD is a compatibility marker, never a shared ring. */
@Mod.EventBusSubscriber(modid="abyss",bus=Mod.EventBusSubscriber.Bus.FORGE)
public final class NpcHollowWickerBasket {
    private static final TagKey<EntityType<?>> HWB=TagKey.create(Registries.ENTITY_TYPE,
            new ResourceLocation("jujutsucraft","can_use_hollow_wicker_basket"));
    private static final String ACTIVE="hwb_active";
    private static final String REACTION="abyss_npc_hwb_reaction";
    private static final String NEXT_CAST="abyss_npc_hwb_next_cast";
    private static final boolean DEBUG=Boolean.getBoolean("abyss.debugNpcHwb");
    private static final String POSE="simple_domain2";
    private static final int REACTION_TICKS=30, HOLD_TICKS=20*15, COOLDOWN=60, BROKEN_COOLDOWN=200;
    private static final Map<UUID,Session> SESSIONS=new HashMap<>();
    private static final class Session {
        final Mob owner; final ServerLevel level; final long start,end;
        long lastHostile;
        Session(Mob owner,ServerLevel level){
            this.owner=owner;this.level=level;start=level.getGameTime();
            end=start+HOLD_TICKS;lastHostile=start;
        }
    }
    private NpcHollowWickerBasket(){}

    public static boolean knows(Entity e){return e instanceof Mob mob && mob.getType().is(HWB);}
    private static Session session(Mob mob){var s=SESSIONS.get(mob.getUUID());return s!=null&&s.owner==mob?s:null;}
    private static boolean enabled(Mob mob){return mob.level() instanceof ServerLevel level && level.getServer().getGameRules().getBoolean(AbyssGamerules.HOLLOW_WICKER_BASKET);}
    public static boolean protects(Entity e){
        if(!(e instanceof Mob mob))return false;
        var s=session(mob);
        return s!=null && mob.isAlive() && !mob.isRemoved() && mob.level()==s.level
                && enabled(mob) && s.level.getGameTime()<s.end;
        // The legacy Simple Domain effect is only an interoperability marker.
        // Native domain pressure/expiry must never own the HWB session.
    }
    public static boolean locksActions(Entity e){return protects(e);}

    private static boolean hostile(Mob mob){
        if(!(mob.level() instanceof ServerLevel level))return false;
        if(mob.hasEffect(JujutsucraftModMobEffects.DOMAIN_EXPANSION.get()))return false;
        if(level.dimension().equals(DomainDimension.ID)){
            var c=NpcDomainAwareness.context(mob);
            return c!=null&&c.hostileSureHit()&&c.arena().skillDomain!=29D;
        }
        // Outside Abyss's arena preserve the native anti-domain AI signal,
        // including open Shrine and JC/JC-S native domains.
        var n=mob.getEffect(JujutsucraftModMobEffects.NEUTRALIZATION.get());
        var unstable=mob.getEffect(JujutsucraftModMobEffects.UNSTABLE.get());
        return n!=null && n.getAmplifier()>0 && n.getDuration()>=5
                && n.getAmplifier()!=39 && (n.getAmplifier()!=37 || unstable==null || unstable.getAmplifier()<=0);
    }
    private static boolean ready(Mob mob){
        return knows(mob)&&enabled(mob)&&mob.isAlive()&&!mob.isRemoved()&&!mob.isNoAi()
                &&mob.onGround()&&!mob.isPassenger()&&!mob.isFallFlying()&&!mob.isUsingItem()
                &&mob.level().getGameTime()>=mob.getPersistentData().getLong(NEXT_CAST)
                &&mob.getPersistentData().getDouble("skill")==0D
                &&!mob.hasEffect(JujutsucraftModMobEffects.DOMAIN_EXPANSION.get())
                &&!mob.hasEffect(JujutsucraftModMobEffects.CURSED_TECHNIQUE.get())
                &&!mob.hasEffect(JujutsucraftModMobEffects.BRAIN_DAMAGE.get())
                &&!mob.hasEffect(JujutsucraftModMobEffects.COOLDOWN_TIME_SIMPLE_DOMAIN.get())
                && (mob.level().dimension().equals(DomainDimension.ID) || ActiveTickConditionProcedure.execute(mob));
    }
    /** Immediate arena response, independent of native combat targeting. */
    public static boolean reactToArena(Mob mob){
        if(!(mob.level() instanceof ServerLevel level)||!level.dimension().equals(DomainDimension.ID)
                ||session(mob)!=null||SimpleDomainController.protects(mob))return false;
        return start(mob);
    }
    private static void marker(Mob mob){
        var effect=JujutsucraftModMobEffects.SIMPLE_DOMAIN.get();
        var current=mob.getEffect(effect);
        if(current==null||current.getAmplifier()<=0||(!current.isInfiniteDuration()&&current.getDuration()<=40))
            mob.addEffect(new MobEffectInstance(effect,60,Math.max(1,current==null?1:current.getAmplifier()),true,false,false));
    }
    private static boolean start(Mob mob){
        if(!(mob.level() instanceof ServerLevel level)||!ready(mob)||!hostile(mob))return false;
        mob.removeEffect(JujutsucraftModMobEffects.FALLING_BLOSSOM_EMOTION.get());
        mob.removeEffect(JujutsucraftModMobEffects.GUARD.get());
        mob.stopUsingItem();
        SESSIONS.put(mob.getUUID(),new Session(mob,level));
        // Publish the authoritative defense before applying the native marker.
        // Domain gates may inspect hwb_active during effect application.
        mob.getPersistentData().putBoolean(ACTIVE,true);
        marker(mob);
        mob.getPersistentData().remove(REACTION);
        PlayAnimationEntity2Procedure.execute(mob,POSE);
        HwbVisualNetwork.broadcast(mob,true,false);
        return true;
    }
    private static void stop(Mob mob,int cooldown,String reason){
        Session s=session(mob);
        if(s==null)return;
        SESSIONS.remove(mob.getUUID(),s);
        long elapsed=s.level.getGameTime()-s.start;
        if(DEBUG||elapsed<20L)Abyss.LOGGER.info("[NPC HWB] {} ended after {} ticks: {} (skill={}, marker={})",mob.getName().getString(),elapsed,reason,mob.getPersistentData().getDouble("skill"),SimpleDomainController.nativeCast(mob));
        mob.getPersistentData().remove(ACTIVE);
        mob.getPersistentData().remove(REACTION);
        if(SimpleDomainController.nativeCast(mob))mob.removeEffect(JujutsucraftModMobEffects.SIMPLE_DOMAIN.get());
        if(POSE.equals(GetEntityAnimationProcedure.execute(mob)))AnimationResetProcedure.execute(mob);
        if(mob.isAlive()&&!mob.isRemoved()){
            if(cooldown>0){
                mob.getPersistentData().putLong(NEXT_CAST,mob.level().getGameTime()+cooldown);
                mob.addEffect(new MobEffectInstance(JujutsucraftModMobEffects.COOLDOWN_TIME_SIMPLE_DOMAIN.get(),cooldown,0,false,false));
            }
            if(mob.level()==s.level)HwbVisualNetwork.broadcast(mob,false,false);
        }
    }
    /** Native NPC toggle uses its existing awareness/eligibility decisions.
     * Once active, the NPC session owns termination instead of toggling repeatedly. */
    public static boolean handleNativeKey(Entity e){
        if(!(e instanceof Mob mob)||!(mob.level() instanceof ServerLevel)||!knows(mob))return false;
        if(session(mob)!=null)return true;
        if(!enabled(mob))return true;
        if(hostile(mob)&&ready(mob)){start(mob);return true;}
        if(!hostile(mob)&&mob.hasEffect(JujutsucraftModMobEffects.FALLING_BLOSSOM_EMOTION.get()))return false;
        // Preserve native FBE fallback when HWB is on cooldown. Do not start
        // a second positive Simple Domain effect if there is no hostile sure-hit.
        return !mob.getType().is(TagKey.create(Registries.ENTITY_TYPE,new ResourceLocation("jujutsucraft","can_use_falling_blossom_emotion")))
                || !mob.hasEffect(JujutsucraftModMobEffects.COOLDOWN_TIME_SIMPLE_DOMAIN.get());
    }
    @SubscribeEvent public static void tick(LivingEvent.LivingTickEvent event){
        if(!(event.getEntity() instanceof Mob mob)||!(mob.level() instanceof ServerLevel level)||!knows(mob))return;
        Session s=session(mob);
        if(s!=null){
            // Keep the real session independent of native effect churn.
            String reason=null;
            if(!protects(mob))reason="session expired, disabled or caster removed";
            else if(mob.isNoAi()||mob.isPassenger()||mob.isFallFlying())reason="invalid stance";
            // Do not re-run JC's generic cast predicate while the basket is active.
            // Addons may reject that predicate precisely because HWB's own action
            // locks or compatibility marker are present. Closed-arena activation
            // and established sessions use the explicit checks instead.
            else if(mob.hasEffect(JujutsucraftModMobEffects.BRAIN_DAMAGE.get()))reason="brain damage";
            else if(mob.hasEffect(JujutsucraftModMobEffects.DOMAIN_EXPANSION.get()))reason="own domain";
            else if(mob.hasEffect(JujutsucraftModMobEffects.CURSED_TECHNIQUE.get())
                    ||mob.getPersistentData().getDouble("skill")!=0D)reason="another native cast";
            else if(hostile(mob))s.lastHostile=level.getGameTime();
            // A native neutralization refresh or an arena tick can be briefly absent.
            // Do not end and restart the whole defense during that gap.
            else if(level.getGameTime()-s.lastHostile>10L)reason="hostile sure-hit ended";
            if(reason!=null){stop(mob,COOLDOWN,reason);return;}
            mob.getPersistentData().putBoolean(ACTIVE,true);
            marker(mob);
            mob.stopUsingItem();mob.removeEffect(JujutsucraftModMobEffects.GUARD.get());
            if(mob.tickCount%5==0&&!POSE.equals(GetEntityAnimationProcedure.execute(mob)))PlayAnimationEntity2Procedure.execute(mob,POSE);
            if(mob.tickCount%20==0)HwbVisualNetwork.broadcast(mob,true,false);
            return;
        }
        // Clear stale state copied by dimension transfer or loaded from a save.
        if(mob.getPersistentData().getBoolean(ACTIVE)){
            mob.getPersistentData().remove(ACTIVE);
            if(SimpleDomainController.nativeCast(mob))mob.removeEffect(JujutsucraftModMobEffects.SIMPLE_DOMAIN.get());
            if(POSE.equals(GetEntityAnimationProcedure.execute(mob)))AnimationResetProcedure.execute(mob);
        }
        // Adopt only a real positive native basket cast, never an amp-zero ally marker.
        if(SimpleDomainController.nativeCast(mob)){
            if(ready(mob)&&hostile(mob)&&start(mob))return;
            mob.removeEffect(JujutsucraftModMobEffects.SIMPLE_DOMAIN.get());
        }
        if(!ready(mob)||!hostile(mob)||SimpleDomainController.protects(mob)){
            mob.getPersistentData().remove(REACTION);return;
        }
        // Also covers native HWB-only mobs not in JC's Simple Domain AI tag.
        int ticks=mob.getPersistentData().getInt(REACTION)+1;
        if(ticks>=REACTION_TICKS){mob.getPersistentData().remove(REACTION);start(mob);}
        else mob.getPersistentData().putInt(REACTION,ticks);
    }
    @SubscribeEvent(priority=EventPriority.LOWEST) public static void hurt(LivingHurtEvent e){
        if(!(e.getEntity() instanceof Mob mob)||!protects(mob)||e.isCanceled()||e.getAmount()<=0F)return;
        var key=e.getSource().typeHolder().unwrapKey().orElse(null);
        if(key!=null&&key.location().equals(new ResourceLocation("jujutsucraft","start_animation")))return;
        float max=mob.getMaxHealth();
        if(max>0F&&(e.getAmount()/max>=.30F||(mob.getHealth()-e.getAmount())/max<.35F))stop(mob,BROKEN_COOLDOWN,"hand sign broken by damage");
    }
    @SubscribeEvent(priority=EventPriority.HIGHEST) public static void outgoing(LivingAttackEvent e){
        // Do not cancel damage from earlier projectile casts or native animation signals.
        Entity attacker=e.getSource().getEntity();
        if(attacker!=null&&attacker==e.getSource().getDirectEntity()&&attacker!=e.getEntity()&&locksActions(attacker))e.setCanceled(true);
    }
    @SubscribeEvent public static void sweep(TickEvent.ServerTickEvent e){
        if(e.phase!=TickEvent.Phase.END)return;
        for(var s:new ArrayList<>(SESSIONS.values())){
            if(!s.owner.isAlive()||s.owner.isRemoved()||s.owner.level()!=s.level||s.level.getEntity(s.owner.getUUID())!=s.owner)stop(s.owner,0,"caster unloaded or changed dimension");
        }
    }
    @SubscribeEvent public static void stopped(ServerStoppedEvent e){SESSIONS.clear();}
}
