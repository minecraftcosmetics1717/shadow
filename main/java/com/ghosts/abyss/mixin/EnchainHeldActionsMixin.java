package com.ghosts.abyss.mixin;

import com.ghosts.abyss.vessel.EnchainSequence;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Only Enchain-held characters lose spell/AI activation; regular grabs stay unchanged. */
public final class EnchainHeldActionsMixin {
    private EnchainHeldActionsMixin() {}

    @Mixin(targets = "net.mcreator.jujutsucraft.procedures.StartCursedTechniqueProcedure", priority = 20000, remap = false)
    public static abstract class PlayerStart {
        @Inject(method = "execute", at = @At("HEAD"), cancellable = true, remap = false)
        private static void abyss$held(LevelAccessor world, double x, double y, double z, Entity entity, CallbackInfo ci) {
            if (entity instanceof LivingEntity living && !living.level().isClientSide()
                    && EnchainSequence.suppressHeldActions(living)) {
                entity.getPersistentData().putBoolean("PRESS_Z", false);
                ci.cancel();
            }
        }
    }

    @Mixin(targets = "net.mcreator.jujutsucraft.procedures.AIFushiguroMegumiProcedure", priority = 20000, remap = false)
    public static abstract class MegumiAI {
        @Inject(method = "execute", at = @At("HEAD"), cancellable = true, remap = false)
        private static void abyss$held(LevelAccessor world, double x, double y, double z, Entity entity, CallbackInfo ci) {
            if (entity instanceof LivingEntity living && !living.level().isClientSide()
                    && EnchainSequence.suppressHeldActions(living)) ci.cancel();
        }
    }
}
