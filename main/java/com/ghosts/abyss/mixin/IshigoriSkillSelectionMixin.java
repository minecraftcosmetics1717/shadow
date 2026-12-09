package com.ghosts.abyss.mixin;

import com.ghosts.abyss.ability.AbilityScanHandler;
import com.ghosts.abyss.ishigori.IshigoriSkills;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "net.mcreator.jujutsucraft.procedures.KeyChangeTechniqueOnKeyPressedProcedure", priority = 20000, remap = false)
public abstract class IshigoriSkillSelectionMixin {
    @Inject(method = "execute", at = @At("HEAD"), cancellable = true, remap = false)
    private static void abyss$ishigoriWheel(LevelAccessor world, double x, double y, double z, Entity entity, CallbackInfo ci) {
        if (!(entity instanceof Player player) || !IshigoriSkills.isActive(player)) return;
        if (player instanceof ServerPlayer serverPlayer) IshigoriSkills.select(serverPlayer, world, x, y, z);
        ci.cancel();
    }

    /** The ability catalog and copied-skill CE lookup probe JC's subprocedures directly. */
    @Mixin(targets = "net.mcreator.jujutsucraft.procedures.KeyChangeTechniqueOnKeyPressed2Procedure", priority = 20000, remap = false)
    public static abstract class Scan {
        @Inject(method = "execute", at = @At("HEAD"), cancellable = true, remap = false)
        private static void abyss$describeExact(LevelAccessor world, double x, double y, double z, Entity entity, double ct, double slot, CallbackInfo ci) {
            if (ct != IshigoriSkills.TECHNIQUE || !(entity instanceof ServerPlayer player)
                    || !AbilityScanHandler.isPermissive()) return;
            // Do not let the native scan substitute the next slot for an unknown slot.
            IshigoriSkills.describe(player, (int) slot);
            ci.cancel();
        }
    }
}
