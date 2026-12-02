package com.ghosts.abyss.mixin.client;

import com.ghosts.abyss.vessel.VesselGhostState;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Skip world rendering (including shadows/name tags) without breaking the inventory model preview. */
@Mixin(EntityRenderDispatcher.class)
public abstract class VesselGhostRenderMixin {
    @Inject(method = "shouldRender", at = @At("HEAD"), cancellable = true)
    private <E extends Entity> void abyss$hideController(E entity, Frustum frustum, double x, double y,
                                                       double z, CallbackInfoReturnable<Boolean> cir) {
        if (VesselGhostState.hidden(entity)) cir.setReturnValue(false);
    }
}
