package com.ghosts.abyss.mixin;

import net.mcreator.jujutsucraft.entity.EnergyBallWhiteEntity;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Prevent Granite Blast's zero-vector normalization from poisoning its position. */
@Pseudo
@Mixin(targets = "net.mcreator.jujutsucraft.procedures.AIEnergyBallWhiteProcedure", remap = false)
public abstract class AIEnergyBallWhiteMixin {
    // sqrt #0 is the desired speed; sqrt #1 is the interpolated vector's length.
    // A zero vector should stay zero. Do not change any nonzero denominator.
    @Redirect(method = "execute(Lnet/minecraft/world/level/LevelAccessor;DDDLnet/minecraft/world/entity/Entity;)V",
            at = @At(value = "INVOKE", target = "Ljava/lang/Math;sqrt(D)D", ordinal = 1, remap = false),
            remap = false, require = 1)
    private static double abyss$nonzeroGraniteDirectionLength(double squaredLength) {
        return squaredLength == 0.0D ? 1.0D : Math.sqrt(squaredLength);
    }

    @Inject(method = "execute(Lnet/minecraft/world/level/LevelAccessor;DDDLnet/minecraft/world/entity/Entity;)V",
            at = @At("HEAD"), cancellable = true, remap = false, require = 1)
    private static void abyss$rejectInvalidEnergyBall(LevelAccessor world, double x, double y, double z,
                                                      Entity entity, CallbackInfo ci) {
        if (abyss$invalidEnergyBall(entity)) {
            entity.discard();
            ci.cancel();
        }
    }

    @Inject(method = "execute(Lnet/minecraft/world/level/LevelAccessor;DDDLnet/minecraft/world/entity/Entity;)V",
            at = @At("RETURN"), remap = false, require = 1)
    private static void abyss$discardInvalidEnergyBall(LevelAccessor world, double x, double y, double z,
                                                       Entity entity, CallbackInfo ci) {
        if (abyss$invalidEnergyBall(entity)) entity.discard();
    }

    private static boolean abyss$invalidEnergyBall(Entity entity) {
        if (!(entity instanceof EnergyBallWhiteEntity) || entity.level().isClientSide || entity.isRemoved()) {
            return false;
        }
        Vec3 motion = entity.getDeltaMovement();
        return !Double.isFinite(entity.getX()) || !Double.isFinite(entity.getY()) || !Double.isFinite(entity.getZ())
                || !Double.isFinite(motion.x) || !Double.isFinite(motion.y) || !Double.isFinite(motion.z);
    }
}
