package com.ghosts.abyss.blood;

import com.ghosts.abyss.network.ModNetwork;
import com.ghosts.abyss.network.PacketPiercingBloodPose;
import com.ghosts.abyss.technique.TechniqueCooldownManager;
import com.ghosts.abyss.tenshadows.TenShadowsAddonSkills;
import com.ghosts.abyss.vessel.VesselAwakening;
import com.ghosts.abyss.vessel.VesselPossession;
import com.ghosts.abyss.vessel.YujiProgression;
import net.mcreator.jujutsucraft.init.JujutsucraftModAttributes;
import net.mcreator.jujutsucraft.init.JujutsucraftModMobEffects;
import net.mcreator.jujutsucraft.network.JujutsucraftModVariables;
import net.mcreator.jujutsucraft.procedures.PlayAnimationProcedure;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.network.PacketDistributor;

/** Blood casts consume a prepared reserve; Max Elephant uses water directly. */
public final class AbyssPiercingBlood {
    public static final int BLOOD_SKILL=1007, YUJI_SKILL=2113;
    public static final int PREPARATION_TICKS=0;
    private static final String CHARGE_KEY="abyss_piercing_blood_charge", READY_KEY="abyss_piercing_blood_ready", POSE_KEY="abyss_piercing_blood_pose_active", ACTIVE_SKILL_KEY="abyss_piercing_blood_active_skill", FIXED_KEY="abyss_piercing_blood_fixed";
    private static final int CONTINUOUS_TICKS=100, BURST_TICKS=4;
    private AbyssPiercingBlood() {}
    public static boolean supportsSkill(int id){return id==BLOOD_SKILL||id==YUJI_SKILL;}
    private static boolean waterCast(ServerPlayer p,int skill){return skill==TenShadowsAddonSkills.ELEPHANT_PIERCING && TenShadowsAddonSkills.isElephantPiercingCast(p);}
    private static boolean supportsCast(ServerPlayer p,int skill){return supportsSkill(skill)||waterCast(p,skill);}
    public static void execute(LevelAccessor world,double x,double y,double z,Entity entity) { /* server tick owns cast */ }
    public static boolean isRunning(Entity e){return e.getPersistentData().getBoolean(READY_KEY);}
    public static boolean isReady(Entity e){return isRunning(e);}
    public static void tick(ServerPlayer p){
        var d=p.getPersistentData(); int skill=(int)d.getDouble("skill"); boolean holding=d.getBoolean("PRESS_Z");
        if(isRunning(p)){
            int active=d.getInt(ACTIVE_SKILL_KEY); boolean fixed=d.getBoolean(FIXED_KEY);
            boolean same=skill==active || (fixed&&skill==0);
            if(!same||!valid(p,active)||(!fixed&&!holding)){stop(p);return;}
            int ticks=d.getInt(CHARGE_KEY);
            if(ticks>=(fixed?BURST_TICKS:CONTINUOUS_TICKS)){stop(p);return;}
            if(!fixed&&!waterCast(p,active)&&!consumeEnergy(p,3)){stop(p);return;}
            if(!fixed)animate(p);
            if(!PiercingBloodBeam.update(p)){stop(p);return;}
            d.putInt(CHARGE_KEY,ticks+1); return;
        }
        if(!supportsCast(p,skill)) { syncPose(p,false); return; }
        if(!valid(p,skill)||!holding){clear(p,skill);return;}
        // JC already charged the 200 CE displayed for slot 11. Do not take
        // a blood reserve or charge the Convergence-specific upkeep as well.
        if(waterCast(p,skill)){
            if(!PiercingBloodBeam.begin(p,null,null)){clear(p,skill);return;}
            d.putInt(ACTIVE_SKILL_KEY,skill);d.putBoolean(FIXED_KEY,false);
            d.putBoolean(READY_KEY,true);d.putInt(CHARGE_KEY,1);
            animate(p);
            if(!PiercingBloodBeam.update(p))stop(p);
            return;
        }
        var bag=BloodReserveManager.bag(p); var ball=bag==null?BloodReserveManager.ball(p):null;
        if(bag==null&&ball==null){clear(p,skill);return;}
        boolean fixed=bag!=null; double cost=fixed?12:3;
        if(!hasEnergy(p,cost)){clear(p,skill);return;}
        Vec3 origin=null,dir=null;
        if(fixed){origin=bag.position().add(0,bag.getBbHeight()*.5,0); dir=PiercingBloodBeam.aimPoint(p).subtract(origin).normalize(); if(dir.lengthSqr()<.001)dir=p.getLookAngle();}
        if(!PiercingBloodBeam.begin(p,origin,dir)){clear(p,skill);return;}
        consumeEnergy(p,cost);
        if(fixed)bag.discard();else BloodReserveManager.consumeBall(ball);
        d.putInt(ACTIVE_SKILL_KEY,skill);d.putBoolean(FIXED_KEY,fixed);d.putBoolean(READY_KEY,true);d.putInt(CHARGE_KEY,1);
        if(!fixed)animate(p);
        if(!PiercingBloodBeam.update(p))stop(p);
    }
    private static boolean valid(ServerPlayer p,int skill){
        return supportsCast(p,skill)&&p.isAlive()&&!p.isSpectator()&&!VesselAwakening.isAwakening(p)&&!VesselPossession.isActive(p)
            &&!BloodSkillAvailability.wetBlocked(p,skill)
            &&(skill!=YUJI_SKILL||YujiProgression.allowed(p,13));
    }
    private static void animate(ServerPlayer p){
        syncPose(p,true); p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN,3,3,false,false,false));
        var a=p.getAttribute(JujutsucraftModAttributes.ANIMATION_1.get());if(a!=null){a.setBaseValue(-4D);PlayAnimationProcedure.execute(p.level(),p);}
    }
    private static void syncPose(ServerPlayer p,boolean active){var d=p.getPersistentData();if(d.getBoolean(POSE_KEY)==active)return;d.putBoolean(POSE_KEY,active);ModNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(()->p),new PacketPiercingBloodPose(active));}
    private static boolean hasEnergy(ServerPlayer p,double cost){return p.isCreative()||p.getCapability(JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY).map(v->v.PlayerCursePower>=cost).orElse(false);}
    private static boolean consumeEnergy(ServerPlayer p,double cost){if(p.isCreative())return true;var v=p.getCapability(JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY).orElse(null);if(v==null||v.PlayerCursePower<cost)return false;v.PlayerCursePower-=cost;v.syncPlayerVariables(p);return true;}
    private static void clear(ServerPlayer p,int skill){if((int)p.getPersistentData().getDouble("skill")==skill){p.getPersistentData().putDouble("skill",0);p.getPersistentData().putBoolean("PRESS_Z",false);p.removeEffect(JujutsucraftModMobEffects.CURSED_TECHNIQUE.get());}syncPose(p,false);}
    public static void stop(ServerPlayer p){var d=p.getPersistentData();int skill=d.getInt(ACTIVE_SKILL_KEY);boolean running=isRunning(p);reset(p);boolean beamSkill=supportsSkill(skill)||skill==TenShadowsAddonSkills.ELEPHANT_PIERCING;if(running&&beamSkill&&!p.isCreative())TechniqueCooldownManager.startCooldown(p,skill,100);if(beamSkill)clear(p,skill);else syncPose(p,false);}
    public static void reset(ServerPlayer p){PiercingBloodBeam.stop(p);var d=p.getPersistentData();d.remove(CHARGE_KEY);d.remove(READY_KEY);d.remove(ACTIVE_SKILL_KEY);d.remove(FIXED_KEY);syncPose(p,false);}
}
