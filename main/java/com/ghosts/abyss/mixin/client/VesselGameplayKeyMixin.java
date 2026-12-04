package com.ghosts.abyss.mixin.client;

import com.ghosts.abyss.client.VesselRenderContext;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Suppress new gameplay keybinds before mod-specific handlers see them. */
@Mixin(KeyMapping.class)
public abstract class VesselGameplayKeyMixin {
    @Unique
    private static boolean abyss$allowed(InputConstants.Key key) {
        Minecraft mc = Minecraft.getInstance();
        return mc.screen == null && (key.equals(mc.options.keyInventory.getKey())
                || key.equals(mc.options.keyTogglePerspective.getKey())
                || key.equals(mc.options.keyPlayerList.getKey()));
    }

    @Inject(method = "set", at = @At("HEAD"), cancellable = true)
    private static void abyss$blockPossessionKeyDown(InputConstants.Key key, boolean down, CallbackInfo ci) {
        if (down && VesselRenderContext.isViewing() && !abyss$allowed(key)) {
            ci.cancel();
        }
    }

    @Inject(method = "click", at = @At("HEAD"), cancellable = true)
    private static void abyss$blockPossessionKeyClick(InputConstants.Key key, CallbackInfo ci) {
        if (VesselRenderContext.isViewing() && !abyss$allowed(key)) {
            ci.cancel();
        }
    }
}
