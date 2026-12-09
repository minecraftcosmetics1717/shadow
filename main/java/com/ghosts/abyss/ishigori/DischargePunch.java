package com.ghosts.abyss.ishigori;

import com.ghosts.abyss.technique.TechniqueCooldownManager;
import com.ghosts.abyss.tenshadows.MahoragaAdaptation;
import com.ghosts.abyss.vessel.VesselAwakening;
import com.ghosts.abyss.vessel.VesselPossession;
import net.mcreator.jujutsucraft.init.JujutsucraftModAttributes;
import net.mcreator.jujutsucraft.init.JujutsucraftModMobEffects;
import net.mcreator.jujutsucraft.procedures.LogicAttackProcedure;
import net.mcreator.jujutsucraft.procedures.PlayAnimationProcedure;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/** Short physical discharge. JC accepts the cast and pays its initial CE cost. */
public final class DischargePunch {
    public static final int SKILL = 1208;
    public static final double CE_COST = 80D;
    public static final int COOLDOWN_TICKS = 80;
    private static final int HIT_TICK = 6, END_TICK = 12;
    private static final double REACH = 7D, DIRECT_REACH = 2.5D;
    private static final double DIRECT_RADIUS = .55D, WAVE_RADIUS = 1.1D;
    private static final float DIRECT_DAMAGE = 22F, WAVE_DAMAGE = 13F;
    private static final ResourceKey<DamageType> CURSED_DAMAGE = ResourceKey.create(
            Registries.DAMAGE_TYPE, new ResourceLocation("jujutsucraft", "damage_curse"));
    private static final DustParticleOptions BLUE = new DustParticleOptions(new Vector3f(.4F, 194F / 255F, 1F), 1.35F);
    private DischargePunch() {}

    public static void tick(ServerPlayer player) {
        if (!player.isAlive() || player.isSpectator() || VesselAwakening.isAwakening(player)
                || VesselPossession.isActive(player)) {
            finish(player);
            return;
        }
        var d = player.getPersistentData();
        int tick = (int)d.getDouble("cnt1") + 1;
        d.putDouble("cnt1", tick);
        d.putBoolean("attack", true);
        if (tick == 1 && !player.isCreative()) {
            TechniqueCooldownManager.startCooldown(player, SKILL, COOLDOWN_TICKS);
        }
        if (tick == HIT_TICK) {
            animate(player);
            discharge(player);
        }
        if (tick >= END_TICK) finish(player);
    }

    private static void animate(ServerPlayer player) {
        var a = player.getAttribute(JujutsucraftModAttributes.ANIMATION_1.get());
        var b = player.getAttribute(JujutsucraftModAttributes.ANIMATION_2.get());
        // JC's AttackStrongPunchProcedure uses animation -6, second channel 0.
        if (a != null && a.getBaseValue() == 0D) {
            a.setBaseValue(-6D);
            if (b != null) b.setBaseValue(0D);
            PlayAnimationProcedure.execute(player.serverLevel(), player);
        }
        player.swing(InteractionHand.MAIN_HAND, true);
    }

    private static void discharge(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        Vec3 dir = player.getLookAngle().normalize();
        Vec3 start = player.getEyePosition().add(0D, -.35D, 0D);
        Vec3 end = clip(player, start, start.add(dir.scale(REACH)));
        double length = start.distanceTo(end);
        Vec3 directEnd = start.add(dir.scale(Math.min(DIRECT_REACH, length)));
        level.playSound(null, player.blockPosition(), SoundEvents.PLAYER_ATTACK_STRONG, SoundSource.PLAYERS, 1F, .8F);
        level.playSound(null, player.blockPosition(), SoundEvents.WITHER_SHOOT, SoundSource.PLAYERS, .45F, 1.5F);
        waveParticles(level, start, dir, length);
        if (length < .05D) return;
        // Same native grade/Strength damage scaling as Ryu's other discharges.
        float directDamage = GraniteBlast.scaledDamage(player, DIRECT_DAMAGE);
        float waveDamage = GraniteBlast.scaledDamage(player, WAVE_DAMAGE);
        DamageSource source = new DamageSource(level.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE)
                .getHolderOrThrow(CURSED_DAMAGE), player);
        String key = "skill" + SKILL;
        // One bounded query and at most one damage attempt per target. The visible
        // pulse is instantaneous; no projectile entity or repeated per-tick checks.
        for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class,
                new AABB(start, end).inflate(WAVE_RADIUS),
                t -> t != player && t.isAlive() && !t.isSpectator())) {
            var box = target.getBoundingBox();
            if (!box.inflate(WAVE_RADIUS).contains(start) && box.inflate(WAVE_RADIUS).clip(start, end).isEmpty()) continue;
            Vec3 center = box.getCenter();
            if (center.subtract(start).dot(dir) < 0D) continue;
            if (clip(player, start, center).distanceToSqr(center) > .0001D) continue;
            if (!LogicAttackProcedure.execute(level, player, target)) continue;
            var close = box.inflate(DIRECT_RADIUS);
            boolean direct = close.contains(start) || close.clip(start, directEnd).isPresent();
            MahoragaAdaptation.prepareTechniqueGuard(target, key);
            float before = target.getHealth();
            boolean accepted = target.hurt(source, direct ? directDamage : waveDamage);
            if (accepted || target.getHealth() < before) {
                MahoragaAdaptation.expose(target, key);
                double dx = player.getX() - target.getX(), dz = player.getZ() - target.getZ();
                if (dx * dx + dz * dz < 1E-6) { dx = -dir.x; dz = -dir.z; }
                if (dx * dx + dz * dz >= 1E-6) target.knockback(direct ? 3.2D : 2.0D, dx, dz);
                level.sendParticles(ParticleTypes.CRIT, center.x, center.y, center.z, 5, .2D, .2D, .2D, .08D);
            }
        }
    }

    private static Vec3 clip(ServerPlayer player, Vec3 from, Vec3 to) {
        var hit = player.serverLevel().clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
        return hit.getType() == HitResult.Type.MISS ? to : hit.getLocation();
    }

    private static void waveParticles(ServerLevel level, Vec3 start, Vec3 dir, double length) {
        Vec3 reference = Math.abs(dir.y) > .95D ? new Vec3(1D, 0D, 0D) : new Vec3(0D, 1D, 0D);
        Vec3 u = dir.cross(reference).normalize(), v = dir.cross(u).normalize();
        // Three widening rings along the pulse, clipped to the same length as damage.
        if (length > .05D) for (int ring = 1; ring <= 3; ring++) {
            double distance = length * ring / 3D;
            Vec3 center = start.add(dir.scale(distance));
            double radius = .25D + .25D * ring;
            for (int i = 0; i < 10; i++) {
                double angle = i * Math.PI * 2D / 10D;
                Vec3 pos = center.add(u.scale(Math.cos(angle) * radius)).add(v.scale(Math.sin(angle) * radius));
                level.sendParticles(BLUE, pos.x, pos.y, pos.z, 1, 0D, 0D, 0D, 0D);
            }
        }
        Vec3 front = start.add(dir.scale(Math.min(length, 1.1D)));
        level.sendParticles(ParticleTypes.CLOUD, front.x, front.y, front.z, 6, .22D, .22D, .22D, .06D);
    }

    private static void finish(ServerPlayer player) {
        var d = player.getPersistentData();
        if (d.getDouble("skill") != SKILL) return;
        d.putDouble("skill", 0D);
        d.putDouble("Damage", 0D);
        d.putBoolean("attack", false);
        d.putBoolean("PRESS_Z", false);
        player.removeEffect(JujutsucraftModMobEffects.CURSED_TECHNIQUE.get());
    }
}
