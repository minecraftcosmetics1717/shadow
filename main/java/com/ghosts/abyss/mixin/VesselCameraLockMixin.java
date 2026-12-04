package com.ghosts.abyss.mixin;

import com.ghosts.abyss.vessel.VesselPossession;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerPlayer.class)
public abstract class VesselCameraLockMixin {
    @Inject(method = "setCamera", at = @At("HEAD"), cancellable = true)
    private void abyss$keepVesselCamera(Entity target, CallbackInfo ci) {
        if (VesselPossession.rejectCamera((ServerPlayer)(Object)this, target)) ci.cancel();
    }
}
