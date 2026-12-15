package com.ghosts.abyss.mixin.heavenlyrestriction;

import com.ghosts.abyss.heavenlyrestriction.FlashStep;
import net.mcreator.jujutsucraft.procedures.KeyStartTechniqueOnKeyPressedProcedure;
import net.mcreator.jujutsucraft.procedures.StartCursedTechniqueProcedure;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Instant action like MahitoToggleKeyMixin: no JC skill/effect is started. */
@Mixin(value = KeyStartTechniqueOnKeyPressedProcedure.class, priority = Integer.MAX_VALUE, remap = false)
public abstract class FlashStepKeyMixin {
    @Inject(method = "execute", at = @At("HEAD"), cancellable = true, remap = false)
    private static void abyss$activate(LevelAccessor world, double x, double y, double z, Entity entity, CallbackInfo ci) {
        if (entity instanceof ServerPlayer p && FlashStep.handleSelected(p, true)) ci.cancel();
    }
    /** Block alternate native start paths from ever dispatching Flash Step or retired slots. */
    @Mixin(value = StartCursedTechniqueProcedure.class, priority = Integer.MAX_VALUE, remap = false)
    public static abstract class NativeGuard {
        @Inject(method = "execute", at = @At("HEAD"), cancellable = true, remap = false)
        private static void abyss$preventNative(LevelAccessor world, double x, double y, double z, Entity e, CallbackInfo ci) {
            if (e instanceof ServerPlayer p && FlashStep.handleSelected(p, false)) ci.cancel();
        }
    }
}
