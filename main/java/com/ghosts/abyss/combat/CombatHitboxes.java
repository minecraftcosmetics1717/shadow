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

/** Stage 3: discrete, server-side game hit volumes evaluated at the existing impact tick.
 *  The sweep is sampled in aim-relative directions, not from the client model's bones. */
public final class CombatHitboxes {
    public static final double FIST_REACH = 2.0D;
    public static final double DAGGER_REACH = 2.25D;
    public static final double SWORD_REACH = 3.0D;
    public static final float SWORD_SWEEP_DEGREES = 120F;
    public static final float DAGGER_SWEEP_DEGREES = 85F;
    private static final float SWEEP_STEP_DEGREES = 3F;
    private static final float SWEEP_VERTICAL_DEGREES = 7F;

    private CombatHitboxes() {}

    static List<LivingEntity> findTargets(ServerPlayer player, int type, int index) {
        double reach = type == CombatProfiles.FIST ? FIST_REACH
                : type == CombatProfiles.DAGGER ? DAGGER_REACH : SWORD_REACH;
        Vec3 start = player.getEyePosition();
        AABB search = new AABB(start, start).inflate(reach + 0.01D);
        List<LivingEntity> candidates = player.level().getEntitiesOfClass(LivingEntity.class, search,
                e -> e != player && e.isAlive() && !e.isSpectator() && e.isPickable()
                        && (!(e instanceof Player other) || player.canHarmPlayer(other)));
        if (candidates.isEmpty()) return List.of();

        // Punches and the sword's third combo (thrust) retain exact crosshair targeting.
        if (type == CombatProfiles.FIST || (type == CombatProfiles.SWORD && index == 2)) {
            RayHit hit = trace(player, candidates, start, player.getLookAngle(), reach);
            return hit == null ? List.of() : List.of(hit.entity());
        }

        float arc = type == CombatProfiles.DAGGER ? DAGGER_SWEEP_DEGREES : SWORD_SWEEP_DEGREES;
        int steps = Math.max(1, (int)Math.ceil(arc / SWEEP_STEP_DEGREES));
        // Include both endpoints and the crosshair ray. Test a thin vertical band,
        // with no enlargement of any candidate's actual entity bounding box.
        Map<LivingEntity, Double> hits = new LinkedHashMap<>();
        for (int i = 0; i <= steps; i++) {
            float yawOffset = -arc * 0.5F + arc * i / steps;
            if (index == 1) yawOffset = -yawOffset;
            for (float pitchOffset : new float[]{-SWEEP_VERTICAL_DEGREES, 0F, SWEEP_VERTICAL_DEGREES}) {
                float pitch = Math.max(-90F, Math.min(90F, player.getXRot() + pitchOffset));
                Vec3 direction = Vec3.directionFromRotation(pitch, player.getYRot() + yawOffset);
                collect(hits, trace(player, candidates, start, direction, reach));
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
