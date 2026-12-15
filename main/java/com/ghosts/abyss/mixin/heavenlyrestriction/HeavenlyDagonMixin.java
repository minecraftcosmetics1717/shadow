package com.ghosts.abyss.mixin.heavenlyrestriction;

import com.ghosts.abyss.domain.core.DomainInstance;
import com.ghosts.abyss.domain.surehit.DagonDomainFish;
import com.ghosts.abyss.heavenlyrestriction.HeavenlyRestriction;
import net.mcreator.jujutsucraft.entity.SeaSerpentEntity;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = DagonDomainFish.class, remap = false)
public abstract class HeavenlyDagonMixin {
    @Inject(method = "isValidTarget", at = @At("HEAD"), cancellable = true, remap = false)
    private static void abyss$fishIgnorePhysicalRestriction(ServerLevel level, SeaSerpentEntity fish, LivingEntity target,
                                                             DomainInstance inst, CallbackInfoReturnable<Boolean> cir) {
        if (HeavenlyRestriction.full(target)) cir.setReturnValue(false);
    }
}
