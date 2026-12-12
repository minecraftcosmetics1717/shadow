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
    public static final double FIST_REACH = 3.0D;
    public static final double DAGGER_REACH = 3.25D;
    public static final double SWORD_REACH = 4.0D;
    public static final double CUTLASS_REACH = 4.0D, SCYTHE_REACH = 4.5D,
            STAFF_REACH = 4.25D, SPEAR_REACH = 5.0D, MACE_REACH = 3.5D, HAMMER_REACH = 4.0D;
    public static final double GLAIVE_REACH = 5.0D, BATTLESTAFF_REACH = 4.25D,
            HALBERD_REACH = 5.0D, RAPIER_REACH = 4.0D, CLAW_REACH = 3.0D;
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
            RayHit hit = trace(player, candidates, start, player.getLookAngle(), reach);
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
