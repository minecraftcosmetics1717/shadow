package com.ghosts.abyss.mixin;

import com.ghosts.abyss.vessel.YujiProgression;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "net.mcreator.jujutsucraft.procedures.KeySwitchCursedTechniqueOnKeyPressedProcedure", priority = 20000, remap = false)
public abstract class YujiSwitchTechniqueMixin {
    @Inject(method = "execute", at = @At("HEAD"), cancellable = true, remap = false)
    private static void abyss$noBloodSwitch(LevelAccessor world, double x, double y, double z, Entity entity, CallbackInfo ci) {
        if (entity instanceof ServerPlayer player && YujiProgression.clearBloodSecondary(player)) ci.cancel();
    }
}
