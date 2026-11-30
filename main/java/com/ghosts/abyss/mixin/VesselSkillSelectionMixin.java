package com.ghosts.abyss.mixin;

import com.ghosts.abyss.vessel.VesselAwakening;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** JC and JJSK both use this test to skip unavailable slots. True means skip. */
@Pseudo
@Mixin(targets = "net.mcreator.jujutsucraft.procedures.ChangeTechniqueTestProcedure", priority = 20000, remap = false)
public abstract class VesselSkillSelectionMixin {
    @Inject(method = "execute", at = @At("HEAD"), cancellable = true, remap = false)
    private static void abyss$hideSlots(LevelAccessor world, double x, double y, double z, Entity entity,
                                        double ct, double slot, CallbackInfoReturnable<Boolean> cir) {
        if (entity instanceof Player && ct == 21 && (slot == 7 || slot == 18 || (slot == 19
                && entity instanceof ServerPlayer player && !VesselAwakening.isVessel(player)))) {
            cir.setReturnValue(true);
        }
    }
}
