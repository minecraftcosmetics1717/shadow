package com.ghosts.abyss.mixin.client;

import com.ghosts.abyss.client.VesselRenderContext;
import net.minecraft.client.player.AbstractClientPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(AbstractClientPlayer.class)
public abstract class VesselViewPlayerMixin {
    @Inject(method = "isSpectator", at = @At("HEAD"), cancellable = true)
    private void abyss$renderNormalPlayer(CallbackInfoReturnable<Boolean> cir) {
        if (VesselRenderContext.rendering()
                && VesselRenderContext.isLocal((AbstractClientPlayer)(Object)this)) {
            cir.setReturnValue(false);
        }
    }
}
