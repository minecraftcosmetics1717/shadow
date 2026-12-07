package com.ghosts.abyss.mixin;

import com.ghosts.abyss.tenshadows.MahoragaAdaptation;
import net.mcreator.jujutsucraft.init.JujutsucraftModMobEffects;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "net.mcreator.jujutsucraft.procedures.AIEightHandledSwrodDivergentSilaDivineGeneralMahoragaProcedure", remap = false)
public abstract class MahoragaWorldSlashMixin {
    // Read zero only for the AI's WCS eligibility check. Do not erase Infinity adaptation.
    @Redirect(method = "execute", at = @At(value = "INVOKE", target = "Lnet/minecraft/nbt/CompoundTag;getDouble(Ljava/lang/String;)D", remap = true), remap = false)
    private static double abyss$ownerGate(CompoundTag tag, String key,
                                          LevelAccessor world, double x, double y, double z, Entity entity) {
        if ("skill205".equals(key) && world instanceof ServerLevel && !MahoragaAdaptation.canUseWorldSlash(entity)) return 0D;
        return tag.getDouble(key);
    }

    @Mixin(targets = "net.mcreator.jujutsucraft.procedures.MahoragaCutTheWorldProcedure", priority = 20000, remap = false)
    public static abstract class Execute {
        @Inject(method = "execute", at = @At("HEAD"), cancellable = true, remap = false)
        private static void abyss$validate(LevelAccessor world, double x, double y, double z, Entity entity, CallbackInfo ci) {
            if (!(world instanceof ServerLevel) || entity == null || MahoragaAdaptation.canUseWorldSlash(entity)) return;
            if (entity.getPersistentData().getDouble("skill") == 1619D) {
                entity.getPersistentData().putDouble("skill", 0D);
                if (entity instanceof LivingEntity living) living.removeEffect(JujutsucraftModMobEffects.CURSED_TECHNIQUE.get());
            }
            ci.cancel();
        }
    }
}
