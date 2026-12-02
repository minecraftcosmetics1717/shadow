package com.ghosts.abyss.mixin;

import com.ghosts.abyss.ability.AbilityScanHandler;
import com.ghosts.abyss.vessel.YujiProgression;
import net.mcreator.jujutsucraft.network.JujutsucraftModVariables;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Like Mahito's selector: one entry point, one ordered selection, one HUD commit.
 * Yuji's unlocks are server-authoritative (including custom advancements). */
@Mixin(targets = "net.mcreator.jujutsucraft.procedures.KeyChangeTechniqueOnKeyPressedProcedure",
        priority = 20000, remap = false)
public abstract class YujiSkillSelectionMixin {
    @Inject(method = "execute", at = @At("HEAD"), cancellable = true, remap = false)
    private static void abyss$select(LevelAccessor world, double x, double y, double z,
                                    Entity entity, CallbackInfo ci) {
        if (!(entity instanceof Player player)) return;
        var vars = player.getCapability(JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY).orElse(null);
        if (vars == null || (vars.SecondTechnique ? vars.PlayerCurseTechnique2 : vars.PlayerCurseTechnique) != 21D) return;

        // JC calls this procedure locally as well as via the server key packet.
        // Never predict a different numeric slot on the client. The existing
        // server capability sync updates the HUD; no additional packet is needed.
        if (player instanceof ServerPlayer serverPlayer) {
            YujiProgression.selectOrdered(serverPlayer, (int) Math.round(vars.PlayerSelectCurseTechnique));
        }
        ci.cancel();
    }

    /** Exact-ID lookups by the ability catalog/Copy scanner only. This hook
     * never advances the wheel or intercepts ordinary subprocedure calls. */
    @Mixin(targets = "net.mcreator.jujutsucraft.procedures.KeyChangeTechniqueOnKeyPressed3Procedure",
            priority = 20000, remap = false)
    public static abstract class Scan {
        @Inject(method = "execute", at = @At("HEAD"), cancellable = true, remap = false)
        private static void abyss$describeExact(LevelAccessor world, double x, double y, double z,
                                                Entity entity, double ct, double slot, CallbackInfo ci) {
            if (ct != 21D || !(entity instanceof ServerPlayer player) || !AbilityScanHandler.isPermissive()) return;
            YujiProgression.describe(player, (int) slot);
            ci.cancel();
        }
    }
}
