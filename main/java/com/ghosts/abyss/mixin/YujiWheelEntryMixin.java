package com.ghosts.abyss.mixin;

import com.ghosts.abyss.vessel.YujiProgression;
import net.mcreator.jujutsucraft.network.JujutsucraftModVariables;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Prefer a single selection at the common entry point, before any native scan. */
@Mixin(targets = "net.mcreator.jujutsucraft.procedures.KeyChangeTechniqueOnKeyPressedProcedure",
        priority = 20000, remap = false)
public abstract class YujiWheelEntryMixin {
    @Inject(method = "execute", at = @At("HEAD"), cancellable = true, remap = false)
    private static void abyss$orderedWheel(LevelAccessor world, double x, double y, double z,
                                           Entity entity, CallbackInfo ci) {
        if (!(entity instanceof ServerPlayer player)) return;
        var vars = player.getCapability(JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY).orElse(null);
        if (vars == null || (vars.SecondTechnique ? vars.PlayerCurseTechnique2 : vars.PlayerCurseTechnique) != 21D) return;
        // The scanner requests an exact ID, not a direction. The progression helper handles this.
        YujiProgression.selectOrdered(player, (int) vars.PlayerSelectCurseTechnique);
        ci.cancel();
    }
}
