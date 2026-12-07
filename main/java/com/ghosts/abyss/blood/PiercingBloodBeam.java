package com.ghosts.abyss.blood;

import com.ghosts.abyss.entity.PiercingBloodEntity;
import com.ghosts.abyss.tenshadows.MahoragaAdaptation;
import net.mcreator.jujutsucraft.procedures.LogicAttackProcedure;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import java.util.*;

/** Shared beam geometry and grade scaling. Water never applies blood poisoning. */
public final class PiercingBloodBeam {
    public static final double MAX_RANGE=48D;
    private static final double HIT_RADIUS=.20;
    private static final double MOVEMENT_EPS=.02;
    private static final double AIM_DOT=Math.cos(Math.toRadians(.25));
    private static final ResourceKey<DamageType> CURSED_DAMAGE=ResourceKey.create(Registries.DAMAGE_TYPE,
            new ResourceLocation("jujutsucraft", "damage_curse"));
    private static final Map<UUID,PiercingBloodEntity> ACTIVE=new HashMap<>();
    private static final Map<UUID,DamageState> STATES=new HashMap<>();
    private PiercingBloodBeam() {}
    private static final class DamageState {
        int ticks, still=5;
        long skill;
        Vec3 anchorPos, anchorAim;
        final Map<UUID,Integer> lastHit=new HashMap<>();
        boolean moving(ServerPlayer p,Vec3 aim) {
            Vec3 pos=p.position();
            if(anchorPos==null){
                anchorPos=pos;anchorAim=aim;
                if(p.getDeltaMovement().horizontalDistanceSqr()>MOVEMENT_EPS*MOVEMENT_EPS || !p.onGround()) still=0;
            }
            if(pos.distanceToSqr(anchorPos)>MOVEMENT_EPS*MOVEMENT_EPS || aim.dot(anchorAim)<AIM_DOT) {
                still=0; anchorPos=pos; anchorAim=aim;
            } else if(still<5) still++;
            return still<5;
        }
    }
    private static Vec3 clip(ServerLevel level,ServerPlayer p,Vec3 start,Vec3 end) {
        var hit=level.clip(new ClipContext(start,end,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,p));
        return hit.getType()==HitResult.Type.MISS?end:hit.getLocation();
    }
    /** Resolve the crosshair from the caster, then fire from the bag toward that point. */
    public static Vec3 aimPoint(ServerPlayer p) {
        Vec3 eye=p.getEyePosition(), end=clip(p.serverLevel(),p,eye,eye.add(p.getLookAngle().scale(MAX_RANGE)));
        Vec3 closest=end; double best=eye.distanceToSqr(end);
        for(LivingEntity e:p.serverLevel().getEntitiesOfClass(LivingEntity.class,new AABB(eye,end).inflate(1),e->e!=p&&e.isAlive()&&!e.isSpectator())) {
            var hit=e.getBoundingBox().inflate(.1).clip(eye,end);
            if (hit.isPresent()
                    && eye.distanceToSqr(hit.get()) < best
                    && LogicAttackProcedure.execute(p.serverLevel(), p, e)) {
                closest = hit.get();
                best = eye.distanceToSqr(closest);
            }}
        return closest;
    }
    public static boolean begin(ServerPlayer p,Vec3 origin,Vec3 direction) {
        stop(p);
        var beam=new PiercingBloodEntity(p.level(),p);
        if(origin!=null) beam.lock(origin,direction);
        if(!p.serverLevel().addFreshEntity(beam)) return false;
        ACTIVE.put(p.getUUID(),beam); DamageState state=new DamageState();
        state.skill=Math.round(p.getPersistentData().getDouble("skill"));
        STATES.put(p.getUUID(),state); return true;
    }
    public static boolean update(ServerPlayer p) {
        var beam=ACTIVE.get(p.getUUID()); var state=STATES.get(p.getUUID());
        if(beam==null||beam.isRemoved()||beam.level()!=p.level()||state==null)return false;
        beam.followOwner(p);
        ServerLevel level=p.serverLevel();
        Vec3 dir=beam.isFixed()?beam.fixedDirection():p.getLookAngle().normalize();
        Vec3 eye=p.getEyePosition();
        Vec3 start=beam.isFixed()?beam.position():eye.add(dir.scale(.85)).add(0,-.28,0);
        Vec3 desired=beam.isFixed()?start.add(dir.scale(MAX_RANGE)):clip(level,p,eye,eye.add(dir.scale(MAX_RANGE)));
        Vec3 end=clip(level,p,start,desired);
        beam.setBeamLength((float)Math.max(0,Math.min(MAX_RANGE,end.subtract(start).dot(dir))));
        if(end.distanceToSqr(desired)>.0001 || (!beam.isFixed() && desired.distanceToSqr(eye)<MAX_RANGE*MAX_RANGE-.01)) {
            if(p.tickCount%2==0) particles(level,end,beam.isWaterVariant());
        }
        boolean moving=!beam.isFixed()&&state.moving(p,dir);
        int interval=beam.isFixed()?Integer.MAX_VALUE:moving?10:20;
        float damage=BloodGradeScaling.beam(p,moving);
        DamageSource source=new DamageSource(level.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE)
                .getHolderOrThrow(CURSED_DAMAGE),p);
        for(LivingEntity target:level.getEntitiesOfClass(LivingEntity.class,new AABB(start,end).inflate(HIT_RADIUS+1),e->e.isAlive()&&e!=p&&!e.isSpectator())) {
            AABB hitbox=target.getBoundingBox().inflate(HIT_RADIUS);
            if(!hitbox.contains(start)&&hitbox.clip(start,end).isEmpty())continue;
            if (!LogicAttackProcedure.execute(level, p, target)) continue;
            Integer last=state.lastHit.get(target.getUUID());
            if(last!=null && state.ticks-last<interval)continue;
            // JC receives an attributed cursed-technique hit instead of anonymous
            // vanilla magic. Retain Abyss's grade scaling; do not run DamageFix.
            String adaptationKey="skill"+state.skill;
            if(state.skill>100) MahoragaAdaptation.prepareTechniqueGuard(target,adaptationKey);
            float before=target.getHealth();
            boolean accepted=target.hurt(source,damage);
            // A JC/Forge defense may cancel and redirect the original hurt call.
            boolean healthLost=target.getHealth()<before;
            if(accepted || healthLost) {
                if(state.skill>100) MahoragaAdaptation.expose(target,adaptationKey);
                state.lastHit.put(target.getUUID(),state.ticks);
                if(!beam.isWaterVariant() && healthLost) BloodPoisoningHandler.apply(p,target);
            }
        }
        state.ticks++; return true;
    }
    private static void particles(ServerLevel level,Vec3 p,boolean water) {
        var primary=new DustParticleOptions(water?new Vector3f(.25F,.65F,1F):new Vector3f(.47F,0,.05F),1F);
        level.sendParticles(primary,p.x,p.y,p.z,5,.10,.10,.10,.015);
        var secondary=new DustParticleOptions(water?new Vector3f(.70F,.90F,1F):new Vector3f(.85F,.08F,.12F),.7F);
        level.sendParticles(secondary,p.x,p.y,p.z,2,.035,.035,.035,.005);
    }
    public static void stop(ServerPlayer p) {
        var beam=ACTIVE.remove(p.getUUID()); if(beam!=null&&!beam.isRemoved())beam.discard(); STATES.remove(p.getUUID());
    }
}
