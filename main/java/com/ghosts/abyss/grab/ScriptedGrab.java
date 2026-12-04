package com.ghosts.abyss.grab;

import net.mcreator.jujutsucraft.init.JujutsucraftModMobEffects;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Explicitly controlled non-player grab reservations. */
public final class ScriptedGrab {
    private static final Map<UUID, LivingEntity> HELD = new HashMap<>();
    private static final Map<UUID, UUID> BY_GRABBER = new HashMap<>();
    private ScriptedGrab() {}

    public static boolean isHeld(LivingEntity entity) { return HELD.containsKey(entity.getUUID()); }
    public static boolean isHolding(LivingEntity entity) { return BY_GRABBER.containsKey(entity.getUUID()); }

    public static boolean start(LivingEntity grabber, LivingEntity target) {
        return startAtRange(grabber, target, 4D);
    }

    /** Share the existing reservations with ranged grab callers, without changing melee ranges. */
    public static boolean startAtRange(LivingEntity grabber, LivingEntity target, double range) {
        if (!(grabber.level() instanceof ServerLevel) || grabber == target
                || !grabber.isAlive() || !target.isAlive() || target.level() != grabber.level()
                || !Double.isFinite(range) || range < 0D
                || grabber.distanceToSqr(target) > range * range || target.isPassenger()
                || (target instanceof Player p && (p.isCreative() || p.isSpectator()))
                || isHolding(grabber) || isHeld(grabber) || isHolding(target)
                || isHeld(target) || GrabManager.isGrabbed(grabber) || GrabManager.isGrabbed(target)
                || (target instanceof ServerPlayer serverTarget && GrabManager.isGrabbing(serverTarget))
                || blocks(grabber, target)) return false;
        HELD.put(target.getUUID(), target);
        BY_GRABBER.put(grabber.getUUID(), target.getUUID());
        return true;
    }

    private static boolean blocks(LivingEntity grabber, LivingEntity target) {
        return target.hasEffect(JujutsucraftModMobEffects.INFINITY_EFFECT.get())
                && !grabber.hasEffect(JujutsucraftModMobEffects.DOMAIN_AMPLIFICATION.get());
    }

    /** Returns false on an invalid hold; caller must abort and release the reservation. */
    public static boolean follow(LivingEntity grabber, LivingEntity target) {
        if (!target.getUUID().equals(BY_GRABBER.get(grabber.getUUID()))
                || HELD.get(target.getUUID()) != target || !grabber.isAlive() || !target.isAlive()
                || grabber.level() != target.level() || grabber.distanceToSqr(target) > 64D
                || blocks(grabber, target)) return false;
        Vec3 horizontal = grabber.getLookAngle().multiply(1D, 0D, 1D);
        if (horizontal.lengthSqr() < 1E-4D) horizontal = Vec3.directionFromRotation(0F, grabber.getYRot());
        Vec3 desired = grabber.position().subtract(horizontal.normalize().scale(1.25D));
        if (!grabber.level().noCollision(target, target.getBoundingBox().move(desired.subtract(target.position())))) return true;
        target.setDeltaMovement(Vec3.ZERO);
        target.fallDistance = 0F;
        if (target instanceof ServerPlayer player) {
            player.connection.teleport(desired.x, desired.y, desired.z, player.getYRot(), player.getXRot(), Set.of());
        } else target.teleportTo(desired.x, desired.y, desired.z);
        target.hurtMarked = true;
        return true;
    }

    public static boolean release(LivingEntity grabber, LivingEntity target, boolean throwTarget) {
        if (!target.getUUID().equals(BY_GRABBER.get(grabber.getUUID()))) return false;
        BY_GRABBER.remove(grabber.getUUID());
        HELD.remove(target.getUUID());
        if (!throwTarget || !grabber.isAlive() || !target.isAlive() || target.level() != grabber.level()
                || blocks(grabber, target)) return false;
        target.setDeltaMovement(grabber.getLookAngle().normalize().scale(1.65D).add(0D, 0.22D, 0D));
        target.hasImpulse = true;
        target.hurtMarked = true;
        if (target instanceof ServerPlayer p) p.connection.send(new ClientboundSetEntityMotionPacket(target));
        return true;
    }
}
