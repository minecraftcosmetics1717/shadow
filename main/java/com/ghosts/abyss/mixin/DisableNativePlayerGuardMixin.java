package com.ghosts.abyss.mixin;

import net.mcreator.jujutsucraft.procedures.StartGuardProcedure;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = StartGuardProcedure.class, remap = false)
public abstract class DisableNativePlayerGuardMixin {

    @Inject(
            method = "execute",
            at = @At("HEAD"),
            cancellable = true
    )
    private static void abyss$disableNativeGuard(
            LevelAccessor world,
            Entity entity,
            CallbackInfo ci
    ) {
        if (entity instanceof Player) {
            ci.cancel();
        }
    }
}