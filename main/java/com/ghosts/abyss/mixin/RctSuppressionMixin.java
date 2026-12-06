package com.ghosts.abyss.mixin;

import com.ghosts.abyss.rct.RctSuppression;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "net.mcreator.jujutsucraft.procedures.KeyReverseCursedTechniqueOnKeyPressedProcedure",
        priority = 21000, remap = false)
public abstract class RctSuppressionMixin {
    @Inject(method = "execute", at = @At("HEAD"), cancellable = true, remap = false)
    private static void abyss$blockActivation(Entity entity, CallbackInfo ci) {
        if (RctSuppression.blocked(entity)) ci.cancel();
    }

    @Mixin(targets = "net.mcreator.jujutsucraft.procedures.ReverseCursedTechniqueOnEffectActiveTickProcedure",
            priority = 21000, remap = false)
    public static abstract class NativeHealing {
        @Inject(method = "execute", at = @At("HEAD"), cancellable = true, remap = false)
        private static void abyss$blockHealing(LevelAccessor world, double x, double y, double z,
                                                Entity entity, CallbackInfo ci) {
            if (RctSuppression.blocked(entity)) ci.cancel();
        }
    }

    @Mixin(targets = "com.ghosts.abyss.rct.RctEventHandler", remap = false)
    public static abstract class Output {
        @Inject(method = "setHoldingRctOutput", at = @At("HEAD"), cancellable = true, remap = false)
        private static void abyss$blockOutput(ServerPlayer player, boolean holding, CallbackInfo ci) {
            if (holding && RctSuppression.blocked(player)) ci.cancel();
        }
    }

    @Mixin(targets = "com.ghosts.abyss.rct.RctBurnout", remap = false)
    public static abstract class Burnout {
        @Inject(method = "setHolding", at = @At("HEAD"), cancellable = true, remap = false)
        private static void abyss$blockBurnout(ServerPlayer player, boolean holding, CallbackInfo ci) {
            if (holding && RctSuppression.blocked(player)) ci.cancel();
        }
    }
}
