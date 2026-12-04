package com.ghosts.abyss.mixin.client;

import com.ghosts.abyss.client.VesselRenderContext;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Entity.class)
public abstract class VesselViewEntityMixin {
    @Inject(method = "isInvisible", at = @At("HEAD"), cancellable = true)
    private void abyss$showVesselHands(CallbackInfoReturnable<Boolean> cir) {
        if (VesselRenderContext.handBody() != null
                && VesselRenderContext.isLocal((Entity)(Object)this)) {
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "turn", at = @At("HEAD"), cancellable = true)
    private void abyss$disablePossessedMouseRotation(double yaw, double pitch, CallbackInfo ci) {
        if (VesselRenderContext.isLocal((Entity)(Object)this) && VesselRenderContext.isViewing()) {
            ci.cancel();
        }
    }
}
