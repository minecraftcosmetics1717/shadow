package com.ghosts.abyss.mixin;

import com.ghosts.abyss.grab.RushHandler;
import net.mcreator.jujutsucraft.procedures.TechniqueDecideProcedure;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Optional JJSK wheel: this version has a separate Sukuna selector. */
@Pseudo
@Mixin(targets = "net.mcreator.jujutsucrafts.procedures.SukunaProcedure", remap = false)
public abstract class RushAddonWheelMixin {
    @Inject(method = "execute", at = @At("HEAD"), cancellable = true, remap = false, require = 0)
    private static void abyss$selectRush(Player entity, int selected, CallbackInfoReturnable<Boolean> cir) {
        if (entity instanceof ServerPlayer player && selected == RushHandler.SLOT) {
            TechniqueDecideProcedure.execute(player, false, false, RushHandler.CE_COST, 1D, selected, "Rush");
            cir.setReturnValue(true);
        }
    }
}
