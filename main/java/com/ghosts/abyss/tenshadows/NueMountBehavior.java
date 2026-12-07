package com.ghosts.abyss.tenshadows;

import net.mcreator.jujutsucraft.entity.NueEntity;
import net.mcreator.jujutsucraft.init.JujutsucraftModMobEffects;
import net.mcreator.jujutsucraft.procedures.FollowEntityProcedure;
import net.mcreator.jujutsucraft.procedures.ResetCounterProcedure;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.EntityLeaveLevelEvent;
import net.minecraftforge.event.entity.EntityMountEvent;
import net.minecraftforge.event.entity.living.LivingChangeTargetEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;

/** Server-driven riding for either Nue variant; ordinary unmounted AI is unchanged. */
@Mod.EventBusSubscriber(modid = "abyss", bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class NueMountBehavior {
    public static final int FORWARD = 1, BACK = 2, LEFT = 4, RIGHT = 8, SPRINT = 16;
    public static final double CRUISE_SPEED = .75D;
    public static final double SPRINT_SPEED = 1.15D;
    private static final int INPUT_TIMEOUT = 10;
    private static final double ACCELERATION = .35D;
    private static final double BRAKING = .55D;
    private record Input(UUID rider, int flags, long time) {}
    // All access is on the server thread; the client never writes here.
    private static final Map<NueEntity, Input> INPUTS = new WeakHashMap<>();

    private NueMountBehavior() {}

    public static boolean hasPlayerRider(NueEntity nue) {
        return nue.getFirstPassenger() instanceof Player;
    }

    private static boolean mayRide(NueEntity nue, Player player) {
        var tag = nue.getPersistentData();
        return nue.isAlive() && !nue.isRemoved() && player.isAlive() && !player.isSpectator()
                && player.level() == nue.level() && tag.getBoolean("Ambush")
                && !tag.getBoolean("flag_despawn") && !tag.getBoolean("Despawn")
                && player.getStringUUID().equals(tag.getString("OWNER_UUID"));
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onMount(EntityMountEvent event) {
        if (!(event.getEntityBeingMounted() instanceof NueEntity nue)
                || event.getLevel().isClientSide()) return;
        if (event.isMounting()) {
            if (!(event.getEntityMounting() instanceof Player player) || !mayRide(nue, player)
                    || nue.isVehicle()) {
                event.setCanceled(true);
                return;
            }
            INPUTS.remove(nue);
            stopCombat(nue);
            nue.setDeltaMovement(Vec3.ZERO);
        } else if (event.isDismounting()) {
            // Never cancel dismount: the vanilla sneak key remains the exit control.
            INPUTS.remove(nue);
            nue.setDeltaMovement(Vec3.ZERO);
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onTarget(LivingChangeTargetEvent event) {
        if (event.getEntity() instanceof NueEntity nue && !nue.level().isClientSide()
                && hasPlayerRider(nue) && event.getNewTarget() != null) {
            event.setNewTarget(null);
        }
    }

    @SubscribeEvent
    public static void onLeave(EntityLeaveLevelEvent event) {
        if (!event.getLevel().isClientSide() && event.getEntity() instanceof NueEntity nue) INPUTS.remove(nue);
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) { INPUTS.clear(); }

    public static void acceptInput(ServerPlayer player, int entityId, int flags) {
        if (!(player.getVehicle() instanceof NueEntity nue) || nue.getId() != entityId
                || nue.getFirstPassenger() != player || !mayRide(nue, player)) return;
        INPUTS.put(nue, new Input(player.getUUID(), flags & 31, nue.level().getGameTime()));
    }

    private static int inputFlags(NueEntity nue, Player rider) {
        Input input = INPUTS.get(nue);
        if (input == null || !input.rider().equals(rider.getUUID())
                || nue.level().getGameTime() - input.time() > INPUT_TIMEOUT) return 0;
        return input.flags();
    }

    private static void stopCombat(NueEntity nue) {
        var tag = nue.getPersistentData();
        double skill = tag.getDouble("skill");
        if (skill == 1D || skill == 2D) {
            ResetCounterProcedure.execute(nue);
            tag.putDouble("skill", 0D);
            tag.putBoolean("swing", false);
            nue.removeEffect(JujutsucraftModMobEffects.CURSED_TECHNIQUE.get());
            nue.setAnimation("empty");
            nue.setDeltaMovement(Vec3.ZERO);
            // Combat cooldown stays in place, including on dismount.
        }
        tag.putDouble("cnt_x", 0D);
        tag.putDouble("cnt_x2", 0D);
        tag.putDouble("cnt_target", 0D);
        tag.putString("TARGET_UUID", "");
        if (nue.getTarget() != null) nue.setTarget(null);
        nue.getNavigation().stop();
    }

    /** Replaces only mounted AINue calls. Native owner and despawn checks still run. */
    public static void tickMountedAi(NueEntity nue) {
        if (!(nue.level() instanceof ServerLevel level)) return;
        if (!(nue.getFirstPassenger() instanceof Player rider)) return;
        if (!mayRide(nue, rider)) {
            INPUTS.remove(nue);
            rider.stopRiding();
            nue.setDeltaMovement(Vec3.ZERO);
            return;
        }
        stopCombat(nue);
        FollowEntityProcedure.execute(level, nue);
    }

    /** Called instead of JC's travel method only when a player is mounted. */
    public static void travel(NueEntity nue) {
        if (!(nue.getFirstPassenger() instanceof Player rider)) return;
        if (nue.level().isClientSide()) {
            // Let ordinary server entity tracking interpolate the mount; do not move it twice.
            nue.calculateEntityAnimation(true);
            return;
        }
        if (!mayRide(nue, rider)) {
            INPUTS.remove(nue);
            rider.stopRiding();
            nue.setDeltaMovement(Vec3.ZERO);
            return;
        }
        float yaw = rider.getYRot();
        float pitch = Mth.clamp(rider.getXRot(), -90F, 90F);
        nue.setYRot(yaw);
        nue.setXRot(pitch * .5F); // Retain JC's original visual tilt.
        nue.yBodyRot = yaw;
        nue.setYHeadRot(yaw);
        nue.setNoGravity(true);
        nue.fallDistance = 0F;

        int flags = inputFlags(nue, rider);
        if (nue.hasEffect(JujutsucraftModMobEffects.STUN.get())
                || rider.hasEffect(JujutsucraftModMobEffects.STUN.get()) || rider.isShiftKeyDown()) flags = 0;
        int forward = ((flags & FORWARD) != 0 ? 1 : 0) - ((flags & BACK) != 0 ? 1 : 0);
        int sideways = ((flags & LEFT) != 0 ? 1 : 0) - ((flags & RIGHT) != 0 ? 1 : 0);
        Vec3 desired = Vec3.directionFromRotation(pitch, yaw).scale(forward)
                .add(Vec3.directionFromRotation(0F, yaw - 90F).scale(sideways));
        if (desired.lengthSqr() > 1D) desired = desired.normalize();
        desired = desired.scale((flags & SPRINT) != 0 && forward > 0 ? SPRINT_SPEED : CRUISE_SPEED);
        Vec3 previous = nue.getDeltaMovement();
        if (previous.lengthSqr() > SPRINT_SPEED * SPRINT_SPEED) previous = previous.normalize().scale(SPRINT_SPEED);
        Vec3 motion = desired.lengthSqr() < 1E-8D ? previous.scale(1D - BRAKING)
                : previous.lerp(desired, ACCELERATION);
        if (motion.lengthSqr() < 1E-5D) motion = Vec3.ZERO;
        Vec3 before = nue.position();
        nue.setDeltaMovement(motion);
        nue.move(MoverType.SELF, motion);
        // Feed actual displacement back into the next tick so wall collisions do not accumulate velocity.
        nue.setDeltaMovement(nue.position().subtract(before));
        nue.calculateEntityAnimation(true);
    }
}
