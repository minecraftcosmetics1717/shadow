package com.ghosts.abyss.combat;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Server-side game hit volumes evaluated at the existing impact tick. */
public final class CombatHitboxes {
    // Preserve the user's current ranges and sword sweep, including combo 3.
    public static final double FIST_REACH = 4.0D;
    // Half-angle: about 0.24 blocks of lateral tolerance at maximum reach.
    public static final double FIST_AIM_TOLERANCE_DEGREES = 3.5D;
    private static final int FIST_AIM_SAMPLES = 12;
    public static final double DAGGER_REACH = 3.25D;
    public static final double SWORD_REACH = 4.0D;
    public static final double CUTLASS_REACH = 4.0D, SCYTHE_REACH = 4.5D,
            STAFF_REACH = 4.25D, SPEAR_REACH = 5.0D, MACE_REACH = 3.5D, HAMMER_REACH = 4.0D;
    public static final double GLAIVE_REACH = 5.0D, BATTLESTAFF_REACH = 4.25D,
            HALBERD_REACH = 5.0D, RAPIER_REACH = 4.0D, CLAW_REACH = 3.0D;
    public static final double BLACK_ROPE_REACH = 5.0D, PLAYFUL_CLOUD_REACH = 4.5D, SHARPENED_PLAYFUL_CLOUD_REACH = 4.5D;
    public static final float BLACK_ROPE_ARC = 100F, PLAYFUL_CLOUD_ARC = 150F, SHARPENED_PLAYFUL_CLOUD_ARC = 150F;
    public static final float SWORD_SWEEP_DEGREES = 120F;
    public static final float DAGGER_SWEEP_DEGREES = 85F;
    private static final float SWEEP_STEP_DEGREES = 3F;
    private static final float SWEEP_VERTICAL_DEGREES = 7F;

    private CombatHitboxes() {}

    public static double reach(int type) {
        return switch (type) {
            case CombatProfiles.FIST -> FIST_REACH;
            case CombatProfiles.DAGGER -> DAGGER_REACH;
            case CombatProfiles.CUTLASS -> CUTLASS_REACH;
            case CombatProfiles.SCYTHE -> SCYTHE_REACH;
            case CombatProfiles.STAFF -> STAFF_REACH;
            case CombatProfiles.SPEAR -> SPEAR_REACH;
            case CombatProfiles.MACE -> MACE_REACH;
            case CombatProfiles.HAMMER -> HAMMER_REACH;
            case CombatProfiles.GLAIVE -> GLAIVE_REACH;
            case CombatProfiles.BATTLESTAFF -> BATTLESTAFF_REACH;
            case CombatProfiles.HALBERD -> HALBERD_REACH;
            case CombatProfiles.RAPIER -> RAPIER_REACH;
            case CombatProfiles.CLAW -> CLAW_REACH;
            case CombatProfiles.BLACK_ROPE -> BLACK_ROPE_REACH;
            case CombatProfiles.PLAYFUL_CLOUD -> PLAYFUL_CLOUD_REACH;
            case CombatProfiles.SHARPENED_PLAYFUL_CLOUD -> SHARPENED_PLAYFUL_CLOUD_REACH;
            default -> SWORD_REACH;
        };
    }
    public static float arc(int type) { return arc(type, 0); }
    public static float arc(int type, int index) {
        if (CombatProfiles.directHit(type, index)) return 0F;
        return switch (type) {
            case CombatProfiles.DAGGER -> DAGGER_SWEEP_DEGREES;
            case CombatProfiles.SCYTHE -> 150F;
            case CombatProfiles.STAFF -> index == 2 ? 90F : 160F;
            case CombatProfiles.MACE -> index == 2 ? 90F : 100F;
            case CombatProfiles.HAMMER -> 90F;
            case CombatProfiles.GLAIVE -> index == 2 ? 180F : 150F;
            case CombatProfiles.BATTLESTAFF -> index == 2 ? 360F : index == 3 ? 160F : 180F;
            case CombatProfiles.HALBERD -> 150F;
            case CombatProfiles.RAPIER -> 90F;
            case CombatProfiles.CLAW -> 120F;
            case CombatProfiles.BLACK_ROPE -> BLACK_ROPE_ARC;
            case CombatProfiles.PLAYFUL_CLOUD -> PLAYFUL_CLOUD_ARC;
            case CombatProfiles.SHARPENED_PLAYFUL_CLOUD -> SHARPENED_PLAYFUL_CLOUD_ARC;
            case CombatProfiles.SPEAR, CombatProfiles.FIST -> 0F;
            default -> SWORD_SWEEP_DEGREES;
        };
    }
    static List<LivingEntity> findTargets(ServerPlayer player, int type, int index) {
        double reach = reach(type);
        Vec3 start = player.getEyePosition();
        AABB search = new AABB(start, start).inflate(reach + 0.01D);
        List<LivingEntity> candidates = player.level().getEntitiesOfClass(LivingEntity.class, search,
                e -> e != player && e.isAlive() && !e.isSpectator() && e.isPickable()
                        && (!(e instanceof Player other) || player.canHarmPlayer(other)));
        if (candidates.isEmpty()) return List.of();

        // Only profile-defined direct attacks use a crosshair ray. The sword's
        // third attack still sweeps, despite its thrust animation.
        if (CombatProfiles.directHit(type, index)) {
            RayHit hit = type == CombatProfiles.FIST
                    ? traceFist(player, candidates, start, reach)
                    : trace(player, candidates, start, player.getLookAngle(), reach);
            return hit == null ? List.of() : List.of(hit.entity());
        }

        boolean vertical = CombatProfiles.verticalSweep(type, index);
        float arc = arc(type, index);
        int steps = Math.max(1, (int)Math.ceil(arc / SWEEP_STEP_DEGREES));
        Map<LivingEntity, Double> hits = new LinkedHashMap<>();
        for (int i = 0; i <= steps; i++) {
            float offset = -arc * 0.5F + arc * i / steps;
            if (CombatProfiles.reverseSweep(type, index)) offset = -offset;
            for (float band : new float[]{-SWEEP_VERTICAL_DEGREES, 0F, SWEEP_VERTICAL_DEGREES}) {
                float pitch = Math.max(-90F, Math.min(90F, player.getXRot() + (vertical ? offset : band)));
                float yaw = player.getYRot() + (vertical ? band : offset);
                collect(hits, trace(player, candidates, start, Vec3.directionFromRotation(pitch, yaw), reach));
            }
        }
        collect(hits, trace(player, candidates, start, player.getLookAngle(), reach));
        List<LivingEntity> targets = new ArrayList<>(hits.keySet());
        targets.sort(Comparator.comparingDouble(hits::get));
        return targets;
    }

    /** A narrow circular aim cone, not a multi-target sweep. Prefer the exact
     * crosshair ray, then the smallest angular ring that reaches a target.
     * Every ray checks real entity bounds and collidable blocks independently. */
    private static RayHit traceFist(ServerPlayer player, List<LivingEntity> candidates,
                                    Vec3 start, double reach) {
        Vec3 forward = player.getLookAngle().normalize();
        RayHit exact = trace(player, candidates, start, forward, reach);
        if (exact != null || FIST_AIM_TOLERANCE_DEGREES <= 0D) return exact;

        // Camera-relative basis remains stable even when looking straight up/down.
        Vec3 side = Vec3.directionFromRotation(0F, player.getYRot() + 90F);
        Vec3 up = forward.cross(side).normalize();
        for (double fraction : new double[]{0.5D, 1.0D}) {
            double angle = Math.toRadians(FIST_AIM_TOLERANCE_DEGREES * fraction);
            RayHit best = null;
            for (int i = 0; i < FIST_AIM_SAMPLES; i++) {
                double azimuth = 2D * Math.PI * i / FIST_AIM_SAMPLES;
                Vec3 offset = side.scale(Math.cos(azimuth)).add(up.scale(Math.sin(azimuth)));
                Vec3 direction = forward.scale(Math.cos(angle)).add(offset.scale(Math.sin(angle))).normalize();
                RayHit candidate = trace(player, candidates, start, direction, reach);
                if (candidate != null && (best == null || candidate.distanceSquared() < best.distanceSquared())) {
                    best = candidate;
                }
            }
            if (best != null) return best;
        }
        return null;
    }

    private static void collect(Map<LivingEntity, Double> hits, RayHit hit) {
        if (hit != null) hits.merge(hit.entity(), hit.distanceSquared(), Math::min);
    }

    private record RayHit(LivingEntity entity, double distanceSquared) {}

    /** Stop each sample at the first collidable block or living entity. */
    private static RayHit trace(ServerPlayer player, List<LivingEntity> candidates,
                                Vec3 start, Vec3 direction, double reach) {
        Vec3 end = start.add(direction.scale(reach));
        var block = player.level().clip(new ClipContext(start, end, ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, player));
        if (block.getType() != HitResult.Type.MISS) end = block.getLocation();
        double best = start.distanceToSqr(end);
        LivingEntity nearest = null;
        for (LivingEntity candidate : candidates) {
            AABB bounds = candidate.getBoundingBox();
            double distance = bounds.contains(start) ? 0D : bounds.clip(start, end)
                    .map(start::distanceToSqr).orElse(Double.POSITIVE_INFINITY);
            if (distance < best) {
                best = distance;
                nearest = candidate;
            }
        }
        return nearest == null ? null : new RayHit(nearest, best);
    }
}
