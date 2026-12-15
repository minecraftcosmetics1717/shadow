package com.ghosts.abyss.domain.surehit;

import com.ghosts.abyss.domain.clash.RefinementPoints;
import com.ghosts.abyss.reinforcement.CeEfficiency;
import net.mcreator.jujutsucraft.init.JujutsucraftModMobEffects;
import net.mcreator.jujutsucraft.init.JujutsucraftModParticleTypes;
import net.mcreator.jujutsucraft.network.JujutsucraftModVariables;
import net.mcreator.jujutsucraft.procedures.ActiveTickConditionProcedure;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Player FBE is a reactive counter; NPCs retain JC's original effect. */
@Mod.EventBusSubscriber(modid="abyss",bus=Mod.EventBusSubscriber.Bus.FORGE)
public final class FallingBlossomController {
    private static final double CE_PER_HP=2D;
    private static final ThreadLocal<Hit> HIT=new ThreadLocal<>();
    private record Hit(Entity target,Entity caster){}
    private FallingBlossomController(){}
    public static boolean active(LivingEntity e){return e.hasEffect(JujutsucraftModMobEffects.FALLING_BLOSSOM_EMOTION.get());}
    public static boolean available(ServerPlayer p){return p.isAlive()&&!p.isSpectator()&&active(p)&&!com.ghosts.abyss.vessel.VesselPossession.isActive(p)&&!com.ghosts.abyss.vessel.VesselAwakening.isAwakening(p)&&!SimpleDomainController.nativeCast(p)&&!p.getPersistentData().getBoolean("hwb_active");}
    /** Separate, server-authoritative toggle; mastery and CE prerequisites match JC. */
    public static void toggle(ServerPlayer p){
        if(active(p)){p.removeEffect(JujutsucraftModMobEffects.FALLING_BLOSSOM_EMOTION.get());return;}
        if(!p.isAlive()||p.isSpectator()||com.ghosts.abyss.vessel.VesselPossession.isActive(p)
                ||com.ghosts.abyss.vessel.VesselAwakening.isAwakening(p))return;
        if(SimpleDomainController.nativeCast(p)||HollowWickerBasketEvents.protects(p))return;
        var adv=p.server.getAdvancements().getAdvancement(new net.minecraft.resources.ResourceLocation("jujutsucraft","mastery_falling_blossom_emotion"));
        if(adv==null||!p.getAdvancements().getOrStartProgress(adv).isDone()){
            p.displayClientMessage(net.minecraft.network.chat.Component.translatable("jujutsu.message.not_mastered"),true);return;
        }
        var v=p.getCapability(JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY).orElse(null);
        if(v==null||v.PlayerCursePowerFormer<=50D||!ActiveTickConditionProcedure.execute(p))return;
        p.addEffect(new net.minecraft.world.effect.MobEffectInstance(JujutsucraftModMobEffects.FALLING_BLOSSOM_EMOTION.get(),-1,1,true,false,true));
        var sound=net.minecraftforge.registries.ForgeRegistries.SOUND_EVENTS.getValue(new net.minecraft.resources.ResourceLocation("jujutsucraft","frame_set"));
        if(sound!=null)p.level().playSound(null,p.blockPosition(),sound,net.minecraft.sounds.SoundSource.PLAYERS,1F,1F);
    }
    public static void tick(ServerPlayer p){
        if(!available(p)||!ActiveTickConditionProcedure.execute(p)){
            p.removeEffect(JujutsucraftModMobEffects.FALLING_BLOSSOM_EMOTION.get());return;
        }
        // No slowness, artificial cooldowns or cancellation on technique use.
        if(p.tickCount%4==0)particles(p,2,.25D,.35D);
    }
    private static void particles(ServerPlayer p,int count,double horizontal,double vertical){
        if(p.level() instanceof ServerLevel level)level.sendParticles((SimpleParticleType)JujutsucraftModParticleTypes.PARTICLE_CURSE_POWER_BLUE.get(),p.getX(),p.getY()+p.getBbHeight()*.5D,p.getZ(),count,horizontal,vertical,horizontal,0D);
    }
    /** Only explicit sure-hit provenance qualifies. Being inside an enemy domain alone is insufficient. */
    private static Entity caster(Entity source){
        if(source==null||!(source.level() instanceof ServerLevel level))return null;
        var data=source.getPersistentData();
        if(data.getBoolean("abyss_dagon_domain_fish")&&data.hasUUID("abyss_dagon_owner"))return level.getEntity(data.getUUID("abyss_dagon_owner"));
        return data.getBoolean("DomainAttack")?source:null;
    }
    private static boolean damaging(Entity caster){
        if(caster==null||!caster.isAlive())return false;
        var data=caster.getPersistentData();
        if(data.getBoolean("Failed")||data.getBoolean("Cover")||data.getBoolean("DomainDefeated"))return false;
        // Information, soul transformation, projection rules, trials, Angel and Hakari are not physical counters.
        return switch((int)data.getDouble("skill_domain")){case 2,15,19,27,28,29 -> false;default -> true;};
    }
    /** Keep source identity across native JC's synchronous damage re-dispatch. Always clear in finally. */
    public static boolean rangeHurt(Entity target,DamageSource source,float amount,Entity attacker){
        Entity owner=caster(attacker);
        if(!(target instanceof ServerPlayer p)||!available(p)||!damaging(owner)||source.getEntity()!=attacker)return target.hurt(source,amount);
        Hit previous=HIT.get();HIT.set(new Hit(target,owner));
        try{return target.hurt(source,amount);}finally{if(previous==null)HIT.remove();else HIT.set(previous);}
    }
    private static Entity sureHitCaster(LivingHurtEvent e){
        Hit context=HIT.get();
        if(context!=null&&context.target==e.getEntity())return context.caster;
        Entity owner=caster(e.getSource().getDirectEntity());
        return owner!=null?owner:caster(e.getSource().getEntity());
    }
    public static double protection(int level,int offensiveRefinement){
        double enemy=Math.max(0,Math.min(50,offensiveRefinement))*.4D;
        return Math.min(1D,(10D+Math.max(0,Math.min(20,level)))/(10D+enemy));
    }
    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void counter(LivingHurtEvent e){
        if(!(e.getEntity() instanceof ServerPlayer p)||!available(p)||SimpleDomainController.protects(p))return;
        float incoming=e.getAmount();if(!Float.isFinite(incoming)||incoming<=0F)return;
        Entity owner=sureHitCaster(e);if(!damaging(owner)||owner==p||owner.level()!=p.level())return;
        // Only explicitly sourced JC curse/combat damage (including its native re-dispatch).
        var type=e.getSource().typeHolder().unwrapKey().orElse(null);
        if(type==null||!type.location().getNamespace().equals("jujutsucraft")||
                !(type.location().getPath().equals("damage_curse")||type.location().getPath().equals("damage_combat")))return;
        int enemy=owner instanceof ServerPlayer sp?RefinementPoints.getRefinement(sp):25;
        double blocked=incoming*protection(FallingBlossomRefinement.level(p),enemy);
        var v=p.getCapability(JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY).orElse(null);if(v==null)return;
        double price=CeEfficiency.cost(p,CE_PER_HP);
        var eyes=p.getEffect(JujutsucraftModMobEffects.SIX_EYES.get());
        if(eyes!=null)price*=Math.pow(.1D,Math.min(eyes.getAmplifier()+1,6));
        if(p.isCreative())price=0D;
        double balance=Math.max(0D,Math.min(v.PlayerCursePower,v.PlayerCursePower+v.PlayerCursePowerChange));
        if(!Double.isFinite(balance)||!Double.isFinite(price))return;
        if(price>0D)blocked=Math.min(blocked,balance/price);
        if(blocked<=0D)return;
        // Direct deduction prevents a second Six Eyes discount in JC's pending-CE accounting.
        if(price>0D){v.PlayerCursePower=Math.max(0D,v.PlayerCursePower-blocked*price);v.syncPlayerVariables(p);}
        float remaining=(float)Math.max(0D,incoming-blocked);
        if(remaining<=.0001F){e.setAmount(0F);e.setCanceled(true);}else e.setAmount(remaining);
        particles(p,12,.45D,.55D);
        if(price>0D&&v.PlayerCursePower+v.PlayerCursePowerChange<=0D)p.removeEffect(JujutsucraftModMobEffects.FALLING_BLOSSOM_EMOTION.get());
    }
}
