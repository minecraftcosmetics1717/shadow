package com.ghosts.abyss.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Disable only JC's native RCT acquisition roll, not its domain-amplification roll or other hurt logic. */
@Mixin(targets = "net.mcreator.jujutsucraft.procedures.WhenBeforeEntityisHurtNoSourceProcedure", remap = false)
public abstract class RctAcquisitionMixin {
    @Redirect(method = "execute(Lnet/minecraftforge/eventbus/api/Event;Lnet/minecraft/world/level/LevelAccessor;Lnet/minecraft/world/damagesource/DamageSource;Lnet/minecraft/world/entity/Entity;)V", at = @At(value = "INVOKE", target = "Ljava/lang/Math;random()D", ordinal = 0), remap = false)
    private static double abyss$disableRandomRctLearning() {
        return 1D;
    }
}
