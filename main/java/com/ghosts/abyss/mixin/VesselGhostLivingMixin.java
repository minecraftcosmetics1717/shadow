package com.ghosts.abyss.mixin;

import com.ghosts.abyss.vessel.VesselGhostState;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LivingEntity.class)
public abstract class VesselGhostLivingMixin {
    @Inject(method = {"isPickable", "isPushable", "canBeSeenAsEnemy"}, at = @At("HEAD"), cancellable = true)
    private void abyss$excludePossessedShell(CallbackInfoReturnable<Boolean> cir) {
        if (VesselGhostState.hidden((LivingEntity)(Object)this)) cir.setReturnValue(false);
    }
}
