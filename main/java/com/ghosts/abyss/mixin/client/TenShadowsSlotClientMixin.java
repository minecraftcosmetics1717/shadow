package com.ghosts.abyss.mixin.client;

import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Keep the existing registered mixin name; all dedicated ability slots now await server acceptance. */
@Mixin(targets = "com.ghosts.abyss.ClientForgeEvents", remap = false)
public abstract class TenShadowsSlotClientMixin {
    @Inject(method = "fireAbilityClientSide", at = @At("HEAD"), cancellable = true, remap = false)
    private static void abyss$serverAuthoritative(Minecraft mc, int selectValue, int targetCT, boolean press, CallbackInfo ci) {
        ci.cancel();
    }
}
