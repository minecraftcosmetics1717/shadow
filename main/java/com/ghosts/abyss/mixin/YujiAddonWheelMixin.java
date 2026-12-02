package com.ghosts.abyss.mixin;

import com.ghosts.abyss.vessel.YujiProgression;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** JJSK's MAX_VALUE-priority main selector calls this separate optional target. */
@Pseudo
@Mixin(targets = "net.mcreator.jujutsucrafts.procedures.ItadoriProcedure", remap = false)
public abstract class YujiAddonWheelMixin {
    @Inject(method = "execute", at = @At("HEAD"), cancellable = true, remap = false, require = 0)
    private static void abyss$wheel(LevelAccessor world, Player entity, int slot, CallbackInfoReturnable<Boolean> cir) {
        if (!(entity instanceof ServerPlayer player) || slot == 20 || slot == 21) return;
        cir.setReturnValue(YujiProgression.allowed(player, slot) && YujiProgression.describe(player, slot));
    }
}
