package com.ghosts.abyss.mixin;

import com.ghosts.abyss.optimization.slash.SlashDestructionPasses;
import net.mcreator.jujutsucraft.procedures.ParticleGeneratorProcedure;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Observe native debris, never cap or suppress it. The earlier direct-particle
 * optimization is still invoked through ParticleGeneratorProcedure. */
@Pseudo
@Mixin(targets = "net.mcreator.jujutsucraft.procedures.BlockDestroyAllDirectionProcedure", remap = false)
public abstract class SlashDestructionParticleObserverMixin {
    @Redirect(method = "execute(Lnet/minecraft/world/level/LevelAccessor;DDDLnet/minecraft/world/entity/Entity;)V",
            at = @At(value = "INVOKE", target = "Lnet/mcreator/jujutsucraft/procedures/ParticleGeneratorProcedure;execute(Lnet/minecraft/world/level/LevelAccessor;DDDDDDDDDDLjava/lang/String;)V", remap = false),
            remap = false, require = 8)
    private static void abyss$observeParticles(LevelAccessor world, double caliber, double count,
            double inaccuracy, double speed, double x1, double x2, double y1, double y2,
            double z1, double z2, String id) {
        SlashDestructionPasses.terrainParticles();
        ParticleGeneratorProcedure.execute(world, caliber, count, inaccuracy, speed,
                x1, x2, y1, y2, z1, z2, id);
    }
}
