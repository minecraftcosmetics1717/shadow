package com.ghosts.abyss.mixin.heavenlyrestriction;

import com.ghosts.abyss.domain.higuruma.HigurumaCourtroom;
import com.ghosts.abyss.heavenlyrestriction.HeavenlyRestriction;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = HigurumaCourtroom.class, remap = false)
public abstract class HeavenlyCourtMixin {
    @Inject(method = "eligible", at = @At("HEAD"), cancellable = true, remap = false)
    private static void abyss$excludePhysicalRestriction(LivingEntity target, CallbackInfoReturnable<Boolean> cir) {
        if (HeavenlyRestriction.full(target)) cir.setReturnValue(false);
    }
}
