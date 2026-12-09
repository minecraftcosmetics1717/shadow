package com.ghosts.abyss.ishigori.beam;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Restrict movement only while a live beam exists. Never set noGravity or pin Y. */
@Mod.EventBusSubscriber(modid = "abyss", bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class DischargeBeamMovement {
    private DischargeBeamMovement() {}

    public static boolean isFiring(Player player) {
        return !player.level().getEntitiesOfClass(DischargeBeamEntity.class,
                player.getBoundingBox().inflate(3D), beam -> !beam.isRemoved()
                        && beam.isOwnedBy(player)).isEmpty()
                || !player.level().getEntitiesOfClass(MultipleDischargeEntity.class,
                player.getBoundingBox().inflate(12D), beam -> !beam.isRemoved()
                        && beam.isOwnedBy(player) && beam.isLaunching()).isEmpty();
    }

    public static void lock(ServerPlayer player) {
        // Short-lived speed restriction expires automatically on interruption,
        // death, logout or dimension change. Do not remove existing effects.
        player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN,
                2, 10, false, false, false));
        player.setSprinting(false);
        Vec3 motion = player.getDeltaMovement();
        // Leave gravity, falling and existing vertical velocity alone.
        if (motion.x != 0D || motion.z != 0D) {
            player.setDeltaMovement(0D, motion.y, 0D);
        }
    }

    @SubscribeEvent
    public static void onJump(LivingEvent.LivingJumpEvent event) {
        if (!(event.getEntity() instanceof Player player) || !isFiring(player)) return;
        // Forge posts this after vanilla applies the jump impulse. Remove that
        // impulse, not ordinary falling velocity. Also handles sprint jumping.
        Vec3 motion = player.getDeltaMovement();
        player.setDeltaMovement(0D, Math.min(0D, motion.y), 0D);
    }
}
