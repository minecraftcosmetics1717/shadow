package com.ghosts.abyss.mixin.client;

import com.ghosts.abyss.client.AbyssCooldownNumbersOverlay;
import com.ghosts.abyss.ishigori.RyuBurnout;
import com.ghosts.abyss.technique.TechniqueCooldownManager;
import net.mcreator.jujutsucraft.network.JujutsucraftModVariables;
import net.mcreator.jujutsucraft.procedures.LogicCooldownMagicOnlyProcedure;
import net.mcreator.jujutsucraft.procedures.LogicStartProcedure;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = LogicCooldownMagicOnlyProcedure.class, remap = false)
public class LogicCooldownMagicOnlyMixin {
    @Inject(method = "execute", at = @At("HEAD"), cancellable = true, remap = false)
    private static void abyss$showMagicCooldown(Entity entity,
                                                CallbackInfoReturnable<Boolean> cir) {
        if (!(entity instanceof Player player) || !player.level().isClientSide()) return;
        var vars = player.getCapability(
                JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY).orElse(null);
        if (vars == null || vars.PhysicalAttack) return;

        if (AbyssCooldownNumbersOverlay.hasSelectedYutaCooldown(player)) {
            cir.setReturnValue(true);
            return;
        }

        double ct = vars.SecondTechnique
                ? vars.PlayerCurseTechnique2 : vars.PlayerCurseTechnique;
        int skillId = (int) Math.round(
                ct * 100.0D + vars.PlayerSelectCurseTechnique);
        if (RyuBurnout.isDischargeSelected(player)) {
            // JC's magic HUD independently checks Unstable, even for Ryu.
            // Use the actual start predicate and the individual timer instead.
            cir.setReturnValue(player.getPersistentData().getInt("abyss_ui_cd_" + skillId) > 0
                    || !LogicStartProcedure.execute(player));
            return;
        }
        if (RyuBurnout.isDomainSelected(player) && RyuBurnout.isDomainBurnoutLocked(player)) {
            cir.setReturnValue(true);
            return;
        }
        if (!TechniqueCooldownManager.isManaged(skillId)) return;
        if (player.getPersistentData().getInt("abyss_ui_cd_" + skillId) > 0) {
            cir.setReturnValue(true);
        }
    }
}
