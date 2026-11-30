package com.ghosts.abyss.mixin.client;

import com.ghosts.abyss.client.VesselRenderContext;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Suppress new gameplay keybinds before mod-specific handlers see them. */
@Mixin(KeyMapping.class)
public abstract class VesselGameplayKeyMixin {
    @Inject(method = "set", at = @At("HEAD"), cancellable = true)
    private static void abyss$blockPossessionKeyDown(InputConstants.Key key, boolean down, CallbackInfo ci) {
        if (down && Minecraft.getInstance().screen == null && VesselRenderContext.isViewing()) {
            ci.cancel();
        }
    }

    @Inject(method = "click", at = @At("HEAD"), cancellable = true)
    private static void abyss$blockPossessionKeyClick(InputConstants.Key key, CallbackInfo ci) {
        if (Minecraft.getInstance().screen == null && VesselRenderContext.isViewing()) {
            ci.cancel();
        }
    }
}
