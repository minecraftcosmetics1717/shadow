package com.ghosts.abyss.mixin.client;

import com.ghosts.abyss.client.VesselRenderContext;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Minecraft.class)
public abstract class VesselViewMinecraftMixin {
    /** Forge's health and hotbar renderers expect their camera to be a Player.
     * Only the HUD gets this substitute; world/hand camera remains the vessel. */
    @Inject(method = "getCameraEntity", at = @At("HEAD"), cancellable = true)
    private void abyss$hudPlayer(CallbackInfoReturnable<Entity> cir) {
        if (VesselRenderContext.hudBody() != null) {
            cir.setReturnValue(((Minecraft)(Object)this).player);
        }
    }

    /** Prevent normal hotbar, inventory and gameplay key actions during possession. */
    @Inject(method = "handleKeybinds", at = @At("HEAD"), cancellable = true)
    private void abyss$disableVesselKeys(CallbackInfo ci) {
        if (VesselRenderContext.isViewing()) {
            KeyMapping.releaseAll();
            ci.cancel();
        }
    }
}
