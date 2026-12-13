package com.ghosts.abyss.gojo;

import com.ghosts.abyss.combat.TechniqueGuard;
import net.mcreator.jujutsucraft.entity.BlueEntity;
import net.mcreator.jujutsucraft.entity.RedEntity;
import net.mcreator.jujutsucraft.procedures.LogicAttackProcedure;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

public final class ControlledRedProjectile {
    private static final double SPEED = 3.5D;
    private static final double MAX_TRAVEL = 48.0D;
    private static final double COLLISION_PADDING = 1.5D;
    private ControlledRedProjectile() {}

    public static void tick(RedEntity red) {
        if (!(red.level() instanceof ServerLevel level) || !red.isAlive()) return;
        CompoundTag tag = red.getPersistentData();
        if (tag.getInt(ControlledRedManager.MODE) != ControlledRedManager.FLYING) return;
        Vec3 direction = new Vec3(tag.getDouble("abyss_red_dir_x"), tag.getDouble("abyss_red_dir_y"), tag.getDouble("abyss_red_dir_z"));
        if (direction.lengthSqr() < 0.0001D) { red.discard(); return; }
        direction = direction.normalize();
        Vec3 start = red.position();
        Vec3 end = start.add(direction.scale(SPEED));
        var blockHit = level.clip(new ClipContext(start, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, red));
        Vec3 reachableEnd = blockHit.getType() == HitResult.Type.MISS ? end : blockHit.getLocation();
        AABB path = new AABB(start, reachableEnd).inflate(COLLISION_PADDING);

        // Preserve the original Red + anchored Blue interaction.
        for (BlueEntity blue : level.getEntitiesOfClass(BlueEntity.class, path)) {
            if (!blue.isAlive()) continue;
            if (blue.getPersistentData().getInt(ControlledBlueManager.MODE) != ControlledBlueManager.ANCHORED) continue;
            AABB hitbox = blue.getBoundingBox().inflate(COLLISION_PADDING);
            if (!hitbox.contains(start) && hitbox.clip(start, reachableEnd).isEmpty()) continue;
            if (RedBluePurple.combine(red, blue, blue.position())) return;
        }
        Vec3 impactPoint = null;
        LivingEntity impactTarget = null;
        double closestDistance = Double.POSITIVE_INFINITY;
        for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, path)) {
            if (target == red || !target.isAlive() || target instanceof RedEntity || target instanceof BlueEntity) continue;
            if (target instanceof Player player && (player.isCreative() || player.isSpectator())) continue;
            if (tag.hasUUID("abyss_red_caster") && tag.getUUID("abyss_red_caster").equals(target.getUUID())) continue;
            AABB hitbox = target.getBoundingBox().inflate(0.5D);
            Vec3 hit = hitbox.contains(start) ? start : hitbox.clip(start, reachableEnd).orElse(null);
            if (hit == null || !LogicAttackProcedure.execute(level, red, target)) continue;
            double distance = start.distanceToSqr(hit);
            if (distance < closestDistance) {
                closestDistance = distance;
                impactPoint = hit;
                impactTarget = target;
            }
        }
        if (impactPoint != null) {
            // Intercept the actual first collision, not any defender behind it.
            if (impactTarget instanceof ServerPlayer defender
                    && TechniqueGuard.interceptRed(defender, red, start, direction)) return;
            red.setPos(impactPoint.x, impactPoint.y, impactPoint.z);
            red.setDeltaMovement(Vec3.ZERO);
            red.hasImpulse = true;
            impact(red, direction);
            return;
        }
        red.setDeltaMovement(Vec3.ZERO);
        red.setPos(reachableEnd.x, reachableEnd.y, reachableEnd.z);
        red.hasImpulse = true;
        double traveled = tag.getDouble("abyss_red_travel") + start.distanceTo(reachableEnd);
        tag.putDouble("abyss_red_travel", traveled);
        if (blockHit.getType() != HitResult.Type.MISS) { impact(red, direction); return; }
        if (traveled >= MAX_TRAVEL) impact(red, direction);
    }

    private static void impact(RedEntity red, Vec3 direction) {
        CompoundTag tag = red.getPersistentData();
        tag.putInt(ControlledRedManager.MODE, ControlledRedManager.FIRED);
        tag.putDouble("x_power", direction.x * 3.0D);
        tag.putDouble("y_power", direction.y * 3.0D);
        tag.putDouble("z_power", direction.z * 3.0D);
        tag.putDouble("x_pos", red.getX());
        tag.putDouble("y_pos", red.getY());
        tag.putDouble("z_pos", red.getZ());
        tag.putDouble("cnt1", 0.0D);
        tag.putDouble("cnt_life", 0.0D);
        tag.putDouble("cnt6", 0.0D);
        red.setDeltaMovement(Vec3.ZERO);
        red.getEntityData().set(RedEntity.DATA_flag_start, true);
    }
}
