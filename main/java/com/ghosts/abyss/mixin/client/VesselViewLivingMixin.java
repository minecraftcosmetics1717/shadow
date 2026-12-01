package com.ghosts.abyss.mixin.client;

import com.ghosts.abyss.client.VesselRenderContext;
import com.ghosts.abyss.entity.VesselBodyEntity;
import net.mcreator.jujutsucraft.init.JujutsucraftModMobEffects;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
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

    private static boolean abyss$isVesselHudEffect(MobEffect effect) {
        return effect == JujutsucraftModMobEffects.SUKUNA_EFFECT.get()
                || effect == JujutsucraftModMobEffects.REVERSE_CURSED_TECHNIQUE.get()
                || effect == JujutsucraftModMobEffects.COOLDOWN_TIME.get()
                || effect == JujutsucraftModMobEffects.COOLDOWN_TIME_COMBAT.get()
                || effect == JujutsucraftModMobEffects.CURSED_TECHNIQUE.get()
                || effect == JujutsucraftModMobEffects.GUARD.get()
                || effect == JujutsucraftModMobEffects.COOLDOWN_TIME_GUARD.get()
                || effect == JujutsucraftModMobEffects.COOLDOWN_TIME_BACK_STEP.get()
                || effect == JujutsucraftModMobEffects.DOUBLE_JUMP_EFFECT.get()
                || effect == JujutsucraftModMobEffects.DOMAIN_AMPLIFICATION.get()
                || effect == JujutsucraftModMobEffects.SIMPLE_DOMAIN.get()
                || effect == JujutsucraftModMobEffects.COOLDOWN_TIME_SIMPLE_DOMAIN.get();
    }

    @Inject(method = "hasEffect", at = @At("HEAD"), cancellable = true)
    private void abyss$vesselHasEffect(MobEffect effect, CallbackInfoReturnable<Boolean> cir) {
        VesselBodyEntity body = VesselRenderContext.hudBody();
        if (body != null && VesselRenderContext.isLocal((LivingEntity)(Object)this)
                && abyss$isVesselHudEffect(effect)) cir.setReturnValue(body.hasEffect(effect));
    }

    @Inject(method = "getEffect", at = @At("HEAD"), cancellable = true)
    private void abyss$vesselGetEffect(MobEffect effect, CallbackInfoReturnable<MobEffectInstance> cir) {
        VesselBodyEntity body = VesselRenderContext.hudBody();
        if (body != null && VesselRenderContext.isLocal((LivingEntity)(Object)this)
                && abyss$isVesselHudEffect(effect)) cir.setReturnValue(body.getEffect(effect));
    }
}
