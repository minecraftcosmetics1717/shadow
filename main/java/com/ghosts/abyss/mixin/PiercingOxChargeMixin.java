package com.ghosts.abyss.mixin;

import com.ghosts.abyss.tenshadows.PiercingOxBehavior;
import net.mcreator.jujutsucraft.entity.PiercingOxEntity;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The native charge procedure is shared with other entities, including Trucks.
 * Only real Piercing Ox entities use the Abyss charge. */
@Mixin(targets = "net.mcreator.jujutsucraft.procedures.AttackPiecingOxProcedure", priority = 20000, remap = false)
public abstract class PiercingOxChargeMixin {
    @Inject(method = "execute", at = @At("HEAD"), cancellable = true, remap = false)
    private static void abyss$replaceOxCharge(LevelAccessor world, double x, double y, double z,
                                               Entity entity, CallbackInfo ci) {
        if (!(entity instanceof PiercingOxEntity ox)) return;
        if (world instanceof ServerLevel level) PiercingOxBehavior.tickCharge(level, ox);
        ci.cancel();
    }

    @Mixin(targets = "net.mcreator.jujutsucraft.procedures.LogicAttackProcedure", priority = 20000, remap = false)
    public static abstract class SingleImpact {
        @Inject(method = "execute", at = @At("HEAD"), cancellable = true, remap = false)
        private static void abyss$onlyImpactTarget(LevelAccessor world, Entity attacker, Entity target,
                                                    CallbackInfoReturnable<Boolean> cir) {
            if (PiercingOxBehavior.blocksOtherTargets(attacker, target)) cir.setReturnValue(false);
        }
    }

    @Mixin(targets = "net.mcreator.jujutsucraft.procedures.LogicBetrayalProcedure", priority = 20000, remap = false)
    public static abstract class NoBetrayal {
        @Inject(method = "execute", at = @At("HEAD"), cancellable = true, remap = false)
        private static void abyss$noImpactBetrayal(LevelAccessor world, Entity attacker, Entity target,
                                                    CallbackInfoReturnable<Boolean> cir) {
            if (PiercingOxBehavior.isImpact(attacker)) cir.setReturnValue(false);
        }
    }
}
