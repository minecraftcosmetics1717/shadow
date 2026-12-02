package com.ghosts.abyss.mixin;

import com.ghosts.abyss.vessel.EnchainSequence;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Only the actual summon procedure, not the shared 618 wheel selection. */
@Mixin(targets = "net.mcreator.jujutsucraft.procedures.SummonMahoragaProcedure", remap = false)
public abstract class EnchainMahoragaRitualMixin {
    @Inject(method = "execute", at = @At("HEAD"), cancellable = true, remap = false)
    private static void abyss$beforeRitual(LevelAccessor world, double x, double y, double z,
                                           Entity entity, CallbackInfo ci) {
        EnchainSequence.endNativeRitual();
        if (!(entity instanceof LivingEntity living) || living.level().isClientSide()) return;
        if (EnchainSequence.beforeRitual(living)) ci.cancel();
        else EnchainSequence.beginNativeRitual(living);
    }

    @Inject(method = "execute", at = @At("RETURN"), remap = false)
    private static void abyss$afterRitual(LevelAccessor world, double x, double y, double z,
                                          Entity entity, CallbackInfo ci) {
        EnchainSequence.endNativeRitual();
    }
}
