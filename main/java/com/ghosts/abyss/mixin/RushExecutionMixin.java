package com.ghosts.abyss.mixin;

import com.ghosts.abyss.grab.RushHandler;
import net.mcreator.jujutsucraft.init.JujutsucraftModMobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Rush is handled entirely by the held mouse input, like Soul Grasp. */
@Pseudo
@Mixin(targets = "net.mcreator.jujutsucraft.procedures.CursedTechniqueSukunaProcedure", remap = false)
public abstract class RushExecutionMixin {
    @Inject(method = "execute", at = @At("HEAD"), cancellable = true, remap = false)
    private static void abyss$rush(LevelAccessor world, double x, double y, double z, Entity entity, CallbackInfo ci) {
        if (entity == null || entity.getPersistentData().getDouble("skill") != RushHandler.SKILL_ID) return;
        ci.cancel();
        if (!entity.level().isClientSide() && entity instanceof LivingEntity living) {
            living.getPersistentData().putDouble("skill", 0D);
            living.getPersistentData().putBoolean("PRESS_Z", false);
            living.removeEffect(JujutsucraftModMobEffects.CURSED_TECHNIQUE.get());
        }
    }
}
