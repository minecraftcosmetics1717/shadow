package com.ghosts.abyss.mixin;

import com.ghosts.abyss.tenshadows.ToadBehavior;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "net.mcreator.jujutsucraft.procedures.AIToadProcedure", remap = false)
public abstract class ToadAIMixin {
    @Inject(method = "execute", at = @At("HEAD"), cancellable = true, remap = false)
    private static void abyss$pull(LevelAccessor world, double x, double y, double z, Entity entity, CallbackInfo ci) {
        if (ToadBehavior.tick(entity)) ci.cancel();
    }

    @Pseudo
    @Mixin(targets = "net.mcreator.jujutsucrafts.procedures.TheWellAIProcedure", remap = false)
    public static abstract class Wells {
        @Inject(method = "execute", at = @At("HEAD"), cancellable = true, remap = false)
        private static void abyss$pull(LevelAccessor world, double x, double y, double z, Entity entity, CallbackInfo ci) {
            if (ToadBehavior.tick(entity)) ci.cancel();
        }
    }

    @Mixin(targets = "net.mcreator.jujutsucraft.procedures.CalculateAttackProcedure", remap = false)
    public static abstract class GenericAttack {
        @Inject(method = "execute", at = @At("HEAD"), cancellable = true, remap = false)
        private static void abyss$skipGenericToadAttack(LevelAccessor world, Entity entity, CallbackInfo ci) {
            if (ToadBehavior.suppressGenericAttack(entity)) ci.cancel();
        }
    }
}
