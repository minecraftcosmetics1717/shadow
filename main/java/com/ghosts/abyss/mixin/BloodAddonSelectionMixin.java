package com.ghosts.abyss.mixin;

import com.ghosts.abyss.ability.AbilityScanHandler;
import com.ghosts.abyss.blood.BloodAddonSkills;
import net.mcreator.jujutsucraft.network.JujutsucraftModVariables;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Abyss's plugin already bypasses JJSK's global player wheel callback.
 * Add the two missing Choso slots without changing any other technique. */
@Mixin(targets = "net.mcreator.jujutsucraft.procedures.KeyChangeTechniqueOnKeyPressedProcedure",
        priority = 20000, remap = false)
public abstract class BloodAddonSelectionMixin {
    @Inject(method = "execute", at = @At("HEAD"), cancellable = true, remap = false)
    private static void abyss$bloodWheel(LevelAccessor world, double x, double y, double z,
                                         Entity entity, CallbackInfo ci) {
        if (!BloodAddonSkills.isLoaded() || !(entity instanceof Player player)) return;
        var vars = player.getCapability(JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY).orElse(null);
        if (vars == null || (vars.SecondTechnique ? vars.PlayerCurseTechnique2 : vars.PlayerCurseTechnique) != 10D) return;
        if (player instanceof ServerPlayer serverPlayer) {
            BloodAddonSkills.select(serverPlayer, world, x, y, z);
        }
        ci.cancel();
    }

    /** Ability catalog and Yuta cost lookup both probe exact subprocedure slots. */
    @Mixin(targets = "net.mcreator.jujutsucraft.procedures.KeyChangeTechniqueOnKeyPressed2Procedure",
            priority = 20000, remap = false)
    public static abstract class Scan {
        @Inject(method = "execute", at = @At("HEAD"), cancellable = true, remap = false)
        private static void abyss$describeAddonSkill(LevelAccessor world, double x, double y, double z,
                                                     Entity entity, double ct, double slot, CallbackInfo ci) {
            if (ct != 10D || !(entity instanceof ServerPlayer player)
                    || !AbilityScanHandler.isPermissive() || !BloodAddonSkills.isLoaded()
                    || !BloodAddonSkills.isAddonSkill(1000 + (int)slot)) return;
            BloodAddonSkills.describe(player, (int)slot);
            ci.cancel();
        }
    }
}
