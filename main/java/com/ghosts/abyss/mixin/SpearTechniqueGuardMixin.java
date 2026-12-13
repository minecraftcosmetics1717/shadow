package com.ghosts.abyss.mixin;

import com.ghosts.abyss.combat.TechniqueGuard;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "net.mcreator.jujutsucraft.procedures.RangeAttackProcedure", priority = 20000, remap = false)
public abstract class SpearTechniqueGuardMixin {
    @Inject(method = "execute", at = @At("HEAD"), cancellable = true, remap = false)
    private static void abyss$guardTechnique(LevelAccessor world, double x, double y, double z, Entity source, CallbackInfo ci) {
        if (world instanceof ServerLevel level && TechniqueGuard.interceptNativeRange(level, source, new Vec3(x, y, z))) ci.cancel();
    }
}
