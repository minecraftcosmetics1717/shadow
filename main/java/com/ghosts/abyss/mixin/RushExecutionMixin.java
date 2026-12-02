package com.ghosts.abyss.mixin;

import com.ghosts.abyss.grab.RushHandler;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = "net.mcreator.jujutsucraft.procedures.CursedTechniqueSukunaProcedure", remap = false)
public abstract class RushExecutionMixin {
    @Inject(method = "execute", at = @At("HEAD"), cancellable = true, remap = false)
    private static void abyss$rush(LevelAccessor world, double x, double y, double z, Entity entity, CallbackInfo ci) {
        if (entity == null || entity.getPersistentData().getDouble("skill") != RushHandler.SKILL_ID) return;
        if (entity instanceof ServerPlayer player) {
            RushHandler.tickCast(player);
            ci.cancel();
        }
        // Ordinary Sukuna NPCs retain their original AI and dispatcher.
    }
}
