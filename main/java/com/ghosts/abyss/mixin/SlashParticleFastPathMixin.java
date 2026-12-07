package com.ghosts.abyss.mixin;

import com.ghosts.abyss.optimization.slash.FastDirectionalParticles;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Replace generated particle commands only when their arguments can be reproduced by the API. */
@Pseudo
@Mixin(targets = "net.mcreator.jujutsucraft.procedures.ParticleGeneratorProcedure", remap = false)
public abstract class SlashParticleFastPathMixin {
    @Inject(method = "execute(Lnet/minecraft/world/level/LevelAccessor;DDDDDDDDDDLjava/lang/String;)V",
            at = @At("HEAD"), cancellable = true, require = 0, remap = false)
    private static void abyss$directParticles(LevelAccessor world,
            double caliber, double count, double inaccuracy, double speed,
            double x1, double x2, double y1, double y2, double z1, double z2,
            String id, CallbackInfo ci) {
        if (FastDirectionalParticles.trySend(world, caliber, count, inaccuracy, speed,
                x1, x2, y1, y2, z1, z2, id)) ci.cancel();
    }
}
