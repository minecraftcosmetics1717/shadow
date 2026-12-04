package com.ghosts.abyss.mixin;

import com.ghosts.abyss.vessel.MegumiTransfer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Run before both JC's native update and JJSK's priority-9999 replacement. */
@Mixin(targets = "net.mcreator.jujutsucraft.procedures.PlayerTickSecondTechniqueProcedure", priority = 20000, remap = false)
public abstract class MegumiTransferredShrineMixin {
    @Inject(method = "execute", at = @At("HEAD"), cancellable = true, remap = false)
    private static void abyss$keepShrine(LevelAccessor world, double x, double y, double z, Entity entity, CallbackInfo ci) {
        if (entity instanceof ServerPlayer player && MegumiTransfer.maintainSecondary(player)) ci.cancel();
    }
}
