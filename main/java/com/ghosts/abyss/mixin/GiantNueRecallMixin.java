package com.ghosts.abyss.mixin;

import com.ghosts.abyss.tenshadows.NueOwnerFlightGoal;
import net.mcreator.jujutsucraft.entity.NueEntity;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

/** Change only the two native recall thresholds for tamed Giant Nue.
 * Ownership checks, ritual behavior, teleport destination and despawning stay native. */
@Mixin(targets = "net.mcreator.jujutsucraft.procedures.FollowEntityProcedure", remap = false)
public abstract class GiantNueRecallMixin {
    @ModifyConstant(method = "execute(Lnet/minecraft/world/level/LevelAccessor;Lnet/minecraft/world/entity/Entity;)V",
            constant = @Constant(doubleValue = 16D, ordinal = 0), require = 1, remap = false)
    private static double abyss$giantIdleRecall(double original, LevelAccessor world, Entity entity) {
        return abyss$isGiant(entity) ? NueOwnerFlightGoal.GIANT_IDLE_RECALL : original;
    }

    @ModifyConstant(method = "execute(Lnet/minecraft/world/level/LevelAccessor;Lnet/minecraft/world/entity/Entity;)V",
            constant = @Constant(doubleValue = 64D, ordinal = 0), require = 1, remap = false)
    private static double abyss$giantCombatRecall(double original, LevelAccessor world, Entity entity) {
        return abyss$isGiant(entity) ? NueOwnerFlightGoal.GIANT_COMBAT_RECALL : original;
    }

    private static boolean abyss$isGiant(Entity entity) {
        return entity instanceof NueEntity && entity.getPersistentData().getBoolean("Giant");
    }
}
