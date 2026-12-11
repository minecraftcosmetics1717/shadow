package com.ghosts.abyss.mixin;

import com.ghosts.abyss.domain.core.AbyssDomainCast;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = "net.mcreator.jujutsucraft.procedures.CursedTechniqueAngelProcedure", remap = false)
public abstract class AngelDomainExecuteMixin {
    @Inject(method = "execute", at = @At("HEAD"), cancellable = true, remap = false)
    private static void abyss$angelDomain(LevelAccessor world, double x, double y, double z,
                                           Entity entity, CallbackInfo ci) {
        if (!(entity instanceof LivingEntity living) || entity.getPersistentData().getDouble("skill") != 2820D) return;
        ci.cancel();
        AbyssDomainCast.tickAngelDomain(world, living);
    }
}
