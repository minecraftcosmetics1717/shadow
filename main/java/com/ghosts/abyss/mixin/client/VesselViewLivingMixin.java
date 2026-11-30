package com.ghosts.abyss.mixin.client;

import com.ghosts.abyss.client.VesselRenderContext;
import com.ghosts.abyss.entity.VesselBodyEntity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LivingEntity.class)
public abstract class VesselViewLivingMixin {
    @Inject(method = "getHealth", at = @At("HEAD"), cancellable = true)
    private void abyss$vesselHealth(CallbackInfoReturnable<Float> cir) {
        VesselBodyEntity body = VesselRenderContext.hudBody();
        if (body != null && VesselRenderContext.isLocal((LivingEntity)(Object)this)) {
            cir.setReturnValue(body.getHealth());
        }
    }

    @Inject(method = "getAttribute", at = @At("HEAD"), cancellable = true)
    private void abyss$vesselMaxHealth(Attribute attribute, CallbackInfoReturnable<AttributeInstance> cir) {
        VesselBodyEntity body = VesselRenderContext.hudBody();
        if (body != null && attribute == Attributes.MAX_HEALTH
                && VesselRenderContext.isLocal((LivingEntity)(Object)this)) {
            AttributeInstance max = body.getAttribute(attribute);
            if (max != null) cir.setReturnValue(max);
        }
    }

    @Inject(method = "getMaxHealth", at = @At("HEAD"), cancellable = true)
    private void abyss$vesselMaxHealthValue(CallbackInfoReturnable<Float> cir) {
        VesselBodyEntity body = VesselRenderContext.hudBody();
        if (body != null && VesselRenderContext.isLocal((LivingEntity)(Object)this)) {
            cir.setReturnValue(body.getMaxHealth());
        }
    }

    /** Vanilla first-person swing animation follows the body, not input. */
    @Inject(method = "getAttackAnim", at = @At("HEAD"), cancellable = true)
    private void abyss$vesselSwing(float partialTick, CallbackInfoReturnable<Float> cir) {
        VesselBodyEntity body = VesselRenderContext.handBody();
        if (body != null && VesselRenderContext.isLocal((LivingEntity)(Object)this)) {
            cir.setReturnValue(body.getAttackAnim(partialTick));
        }
    }
}
