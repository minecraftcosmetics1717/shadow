package com.ghosts.abyss.mixin;

import com.ghosts.abyss.tenshadows.NueMountBehavior;
import net.mcreator.jujutsucraft.entity.NueEntity;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(NueEntity.class)
public abstract class NueRidingMixin {
    @Inject(method = "travel(Lnet/minecraft/world/phys/Vec3;)V", at = @At("HEAD"), cancellable = true)
    private void abyss$mountedFlight(Vec3 input, CallbackInfo ci) {
        NueEntity nue = (NueEntity) (Object) this;
        if (NueMountBehavior.hasPlayerRider(nue)) {
            NueMountBehavior.travel(nue);
            ci.cancel();
        }
    }

    @Mixin(targets = "net.mcreator.jujutsucraft.procedures.AINueProcedure", priority = 21000, remap = false)
    public static abstract class PauseMountedAi {
        @Inject(method = "execute(Lnet/minecraft/world/level/LevelAccessor;DDDLnet/minecraft/world/entity/Entity;)V",
                at = @At("HEAD"), cancellable = true, remap = false)
        private static void abyss$mountedAi(LevelAccessor world, double x, double y, double z,
                                            Entity entity, CallbackInfo ci) {
            if (!(entity instanceof NueEntity nue) || !NueMountBehavior.hasPlayerRider(nue)) return;
            NueMountBehavior.tickMountedAi(nue);
            ci.cancel();
        }
    }
}
