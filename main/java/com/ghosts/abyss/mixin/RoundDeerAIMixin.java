package com.ghosts.abyss.mixin;

import com.ghosts.abyss.tenshadows.RoundDeerBehavior;
import com.ghosts.abyss.tenshadows.ShikigamiRctBehavior;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = {
        "net.mcreator.jujutsucraft.procedures.AIRoundDeerProcedure",
        "net.mcreator.jujutsucraft.procedures.AIMergedBeastAgitoProcedure"
}, remap = false)
public abstract class RoundDeerAIMixin {
    @Inject(method = "execute", at = @At("HEAD"), remap = false)
    private static void abyss$prepareShikigami(LevelAccessor world, double x, double y, double z,
                                               Entity entity, CallbackInfo ci) {
        RoundDeerBehavior.beforeNativeAI(entity);
        ShikigamiRctBehavior.clearManualState(entity);
    }

    @Inject(method = "execute", at = @At("RETURN"), remap = false)
    private static void abyss$finishShikigami(LevelAccessor world, double x, double y, double z,
                                              Entity entity, CallbackInfo ci) {
        RoundDeerBehavior.afterNativeAI(entity);
        ShikigamiRctBehavior.afterNativeAI(entity);
    }

    /** Only the supported shikigami bypass the shared manual RCT activation/burnout cycle. */
    @Mixin(targets = "net.mcreator.jujutsucraft.procedures.KeyReverseCursedTechniqueOnKeyPressedProcedure",
            priority = 20000, remap = false)
    public static abstract class NativeRCT {
        @Inject(method = "execute", at = @At("HEAD"), cancellable = true, remap = false)
        private static void abyss$skipManualShikigamiRCT(Entity entity, CallbackInfo ci) {
            if (ShikigamiRctBehavior.supports(entity)) ci.cancel();
        }
    }

    /** Self-healing is owned by the independent server living tick for both supported shikigami. */
    @Mixin(targets = "net.mcreator.jujutsucraft.procedures.ReverseCursedTechniqueOnEffectActiveTickProcedure",
            priority = 20000, remap = false)
    public static abstract class SelfRCT {
        @Inject(method = "execute", at = @At("HEAD"), cancellable = true, remap = false)
        private static void abyss$skipNativeShikigamiHealing(LevelAccessor world, double x, double y, double z,
                                                        Entity entity, CallbackInfo ci) {
            if (ShikigamiRctBehavior.supports(entity)) ci.cancel();
        }
    }
}
