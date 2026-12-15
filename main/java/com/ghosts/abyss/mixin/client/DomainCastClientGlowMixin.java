package com.ghosts.abyss.mixin.client;

import com.ghosts.abyss.client.domain.DomainCastGlowClient;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Minecraft.class)
public abstract class DomainCastClientGlowMixin {
    @Inject(method = "shouldEntityAppearGlowing", at = @At("RETURN"), cancellable = true)
    private void abyss$domainCastGlow(Entity entity, CallbackInfoReturnable<Boolean> cir) {
        // Only add a glow. Never turn off a vanilla or Six Eyes outline.
        if (DomainCastGlowClient.color(entity) >= 0) cir.setReturnValue(true);
    }
}
