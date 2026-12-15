package com.ghosts.abyss.mixin.client;

import com.ghosts.abyss.client.domain.DomainCastGlowClient;
import com.ghosts.abyss.client.sixeyes.SixEyesGlowRules;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = Entity.class, priority = 900)
public abstract class DomainCastGlowColorMixin {
    @Inject(method = "getTeamColor", at = @At("HEAD"), cancellable = true)
    private void abyss$domainCastColor(CallbackInfoReturnable<Integer> cir) {
        Entity entity = (Entity) (Object) this;
        int color = DomainCastGlowClient.color(entity);
        // Existing Six Eyes rules retain their original priority and exact RGB values.
        if (color >= 0 && !SixEyesGlowRules.shouldGlow(entity)) cir.setReturnValue(color);
    }
}
