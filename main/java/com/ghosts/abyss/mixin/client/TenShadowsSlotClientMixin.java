package com.ghosts.abyss.mixin.client;

import com.ghosts.abyss.tenshadows.TenShadowsSlotBindings;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Do not predict a fake skill ID from a virtual binding or reset a live cast
 * before the server has checked ownership, progression and summon availability. */
@Mixin(targets = "com.ghosts.abyss.ClientForgeEvents", remap = false)
public abstract class TenShadowsSlotClientMixin {
    @Inject(method = "fireAbilityClientSide", at = @At("HEAD"), cancellable = true, remap = false)
    private static void abyss$serverAuthoritative(Minecraft mc, int selectValue, int targetCT,
                                                  boolean press, CallbackInfo ci) {
        if (TenShadowsSlotBindings.handles(targetCT, selectValue)) ci.cancel();
    }
}
