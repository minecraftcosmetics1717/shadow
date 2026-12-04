package com.ghosts.abyss.mixin.client;

import com.ghosts.abyss.client.VesselCameraEvents;
import com.ghosts.abyss.client.VesselInventoryScreen;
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
    @Inject(method = "getCameraEntity", at = @At("HEAD"), cancellable = true)
    private void abyss$hudPlayer(CallbackInfoReturnable<Entity> cir) {
        if (VesselRenderContext.hudBody() != null) {
            cir.setReturnValue(((Minecraft)(Object)this).player);
        }
    }

    /** Consume only the two observation keys; never run vanilla gameplay key handling. */
    @Inject(method = "handleKeybinds", at = @At("HEAD"), cancellable = true)
    private void abyss$disableVesselKeys(CallbackInfo ci) {
        if (!VesselRenderContext.isViewing()) return;
        Minecraft mc = (Minecraft)(Object)this;
        if (mc.screen == null) {
            while (mc.options.keyTogglePerspective.consumeClick()) {
                VesselCameraEvents.cyclePerspective();
            }
            if (mc.options.keyInventory.consumeClick() && mc.player != null) {
                mc.setScreen(new VesselInventoryScreen(mc.player));
            }
        }
        boolean showTab = mc.screen == null && mc.options.keyPlayerList.isDown();
        KeyMapping.releaseAll();
        mc.options.keyPlayerList.setDown(showTab);
        ci.cancel();
    }
}
