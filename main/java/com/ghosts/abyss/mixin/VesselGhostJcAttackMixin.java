package com.ghosts.abyss.mixin;

import com.ghosts.abyss.vessel.VesselGhostState;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Treat the hidden controller as neither a valid attacker nor a victim in JC's own combat checks. */
@Pseudo
@Mixin(targets = "net.mcreator.jujutsucraft.procedures.LogicAttackProcedure", remap = false, priority = 20000)
public abstract class VesselGhostJcAttackMixin {
    @Inject(method = "execute(Lnet/minecraft/world/level/LevelAccessor;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/entity/Entity;)Z",
            at = @At("HEAD"), cancellable = true, remap = false)
    private static void abyss$excludeController(LevelAccessor world, Entity source, Entity target,
                                                CallbackInfoReturnable<Boolean> cir) {
        if (VesselGhostState.hidden(source) || VesselGhostState.hidden(target)) cir.setReturnValue(false);
    }
}
