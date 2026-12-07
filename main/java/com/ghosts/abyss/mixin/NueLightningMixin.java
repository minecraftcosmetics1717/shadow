package com.ghosts.abyss.mixin;

import com.ghosts.abyss.tenshadows.NueBehavior;
import net.mcreator.jujutsucraft.entity.NueEntity;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Suppress targetless scheduling, then let JC complete its entire lightning sequence. */
@Mixin(targets = "net.mcreator.jujutsucraft.procedures.AINueProcedure", priority = 20000, remap = false)
public abstract class NueLightningMixin {
    @Inject(method = "execute(Lnet/minecraft/world/level/LevelAccessor;DDDLnet/minecraft/world/entity/Entity;)V",
            at = @At("HEAD"), remap = false)
    private static void abyss$preventIdleLightning(LevelAccessor world, double x, double y, double z,
                                                   Entity entity, CallbackInfo ci) {
        if (world instanceof ServerLevel && entity instanceof NueEntity nue
                && nue.getPersistentData().getBoolean("Giant")
                && nue.getPersistentData().getDouble("skill") == 0D
                && !NueBehavior.hasLightningTarget(nue)) {
            // Prevent idle casts, but preserve JC's fallback counter when an enemy
            // exists and cnt_target has not yet reached the normal threshold.
            nue.getPersistentData().putDouble("cnt_x2", 0D);
            nue.getPersistentData().putDouble("cnt_x", 0D);
        }
    }

    @Mixin(targets = "net.mcreator.jujutsucraft.procedures.AttackNue2Procedure", priority = 20000, remap = false)
    public static abstract class RequireTarget {
        @Inject(method = "execute(Lnet/minecraft/world/level/LevelAccessor;Lnet/minecraft/world/entity/Entity;)V",
                at = @At("HEAD"), cancellable = true, remap = false)
        private static void abyss$requireTarget(LevelAccessor world, Entity entity, CallbackInfo ci) {
            if (!(entity instanceof NueEntity nue) || !nue.getPersistentData().getBoolean("Giant")) return;
            // JC increments cnt2 before spawning its first lightning entity.
            // Only validate the start; target loss must not truncate a running cast.
            if (world instanceof ServerLevel && nue.getPersistentData().getDouble("cnt2") == 0D
                    && !NueBehavior.hasLightningTarget(nue)) {
                NueBehavior.cancelLightning(nue);
                ci.cancel();
            }
        }
    }
}
