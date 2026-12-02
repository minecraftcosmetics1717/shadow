package com.ghosts.abyss.mixin;

import com.ghosts.abyss.vessel.VesselAwakening;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Native item calls this after vanilla has consumed the food. Never refund a vessel. */
@Mixin(targets = "net.mcreator.jujutsucraft.procedures.DeathPaintingPlayerFinishesUsingItemProcedure", priority = 20000, remap = false)
public abstract class YujiDeathPaintingMixin {
    @Inject(method = "execute", at = @At("HEAD"), cancellable = true, remap = false)
    private static void abyss$wastePainting(LevelAccessor world, double x, double y, double z, Entity entity, CallbackInfo ci) {
        if (entity instanceof ServerPlayer player && VesselAwakening.isVessel(player)) {
            player.sendSystemMessage(Component.literal("Sukuna prevents you from absorbing the Death Painting."));
            ci.cancel();
        }
    }
}
