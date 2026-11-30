package com.ghosts.abyss.mixin.client;

import com.ghosts.abyss.client.VesselRenderContext;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.world.level.GameType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Restore the ordinary HUD/hand checks only within the rendering scope. */
@Mixin(MultiPlayerGameMode.class)
public abstract class VesselViewGameModeMixin {
    @Inject(method = "getPlayerMode", at = @At("HEAD"), cancellable = true)
    private void abyss$renderMode(CallbackInfoReturnable<GameType> cir) {
        if (VesselRenderContext.rendering()) cir.setReturnValue(GameType.SURVIVAL);
    }

    @Inject(method = {"canHurtPlayer", "hasExperience"}, at = @At("HEAD"), cancellable = true)
    private void abyss$renderSurvivalBars(CallbackInfoReturnable<Boolean> cir) {
        if (VesselRenderContext.hudBody() != null) cir.setReturnValue(true);
    }
}
