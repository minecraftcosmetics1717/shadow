package com.ghosts.abyss.mixin;

import com.ghosts.abyss.vessel.VesselGhostState;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Entity.class)
public abstract class VesselGhostEntityMixin {
    // Direct positioning by the possession session remains possible. Physics and travel do not.
    @Inject(method = "move", at = @At("HEAD"), cancellable = true)
    private void abyss$freezeShellPhysics(MoverType type, Vec3 movement, CallbackInfo ci) {
        Entity self = (Entity)(Object)this;
        if (VesselGhostState.hidden(self)) {
            self.setDeltaMovement(Vec3.ZERO);
            ci.cancel();
        }
    }

    @Inject(method = "isAttackable", at = @At("HEAD"), cancellable = true)
    private void abyss$notAttackable(CallbackInfoReturnable<Boolean> cir) {
        if (VesselGhostState.hidden((Entity)(Object)this)) cir.setReturnValue(false);
    }

    @Inject(method = {"isInvulnerable", "isIgnoringBlockTriggers"}, at = @At("HEAD"), cancellable = true)
    private void abyss$ignoreShellTriggers(CallbackInfoReturnable<Boolean> cir) {
        if (VesselGhostState.hidden((Entity)(Object)this)) cir.setReturnValue(true);
    }
}
