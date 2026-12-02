package com.ghosts.abyss.mixin;

import com.ghosts.abyss.grab.RushHandler;
import com.ghosts.abyss.ability.AbilityScanHandler;
import net.mcreator.jujutsucraft.network.JujutsucraftModVariables;
import net.mcreator.jujutsucraft.procedures.ChangeTechniqueTestProcedure;
import net.mcreator.jujutsucraft.procedures.TechniqueDecideProcedure;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Add the otherwise empty slot 8 to JC's wheel without rewriting native moves. */
@Pseudo
@Mixin(targets = "net.mcreator.jujutsucraft.procedures.KeyChangeTechniqueOnKeyPressedProcedure", remap = false)
public abstract class RushNativeWheelMixin {
    @Inject(method = "execute", at = @At("HEAD"), cancellable = true, remap = false)
    private static void abyss$selectRush(LevelAccessor world, double x, double y, double z, Entity entity, CallbackInfo ci) {
        if (!(entity instanceof ServerPlayer player)) return;
        var vars = player.getCapability(JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY).orElse(null);
        if (vars == null || (vars.SecondTechnique ? vars.PlayerCurseTechnique2 : vars.PlayerCurseTechnique) != 1D) return;
        int current = (int) Math.round(vars.PlayerSelectCurseTechnique);
        if (AbilityScanHandler.isPermissive() && current != RushHandler.SLOT) return;
        int direction = player.isShiftKeyDown() ? -1 : 1;
        int slot = Math.floorMod(current + (vars.noChangeTechnique ? 0 : direction), 22);
        for (int i = 0; i < 22; i++, slot = Math.floorMod(slot + direction, 22)) {
            if (slot != 0 && slot != 1 && slot != 2 && slot != 5 && slot != 6 && slot != 7
                    && slot != 8 && slot != 11 && slot != 12 && slot != 13 && slot != 20 && slot != 21) continue;
            if (slot != RushHandler.SLOT) {
                if (!ChangeTechniqueTestProcedure.execute(world, x, y, z, player, 1D, slot)) return;
                continue;
            }
            TechniqueDecideProcedure.execute(player, false, false, RushHandler.CE_COST, 1D, slot, "Rush");
            ci.cancel();
            return;
        }
    }
}
