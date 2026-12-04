package com.ghosts.abyss.mixin;

import com.ghosts.abyss.grab.RushHandler;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Don't let the ordinary activation key spend CE on a mouse-driven grab. */
@Pseudo
@Mixin(targets = "net.mcreator.jujutsucraft.procedures.StartCursedTechniqueProcedure", priority = 20001, remap = false)
public abstract class RushStartMixin {
    @Inject(method = "execute", at = @At("HEAD"), cancellable = true, remap = false)
    private static void abyss$noNativeRush(LevelAccessor world, double x, double y, double z, Entity entity, CallbackInfo ci) {
        if (!(entity instanceof ServerPlayer player) || !RushHandler.isSelected(player)) return;
        var tag = player.getMainHandItem().getTag();
        // Preserve actual item-activated skills.
        if (tag != null && tag.getBoolean("used_item")) return;
        player.getPersistentData().putBoolean("PRESS_Z", false);
        ci.cancel();
    }
}
