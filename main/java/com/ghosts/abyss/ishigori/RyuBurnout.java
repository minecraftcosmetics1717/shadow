package com.ghosts.abyss.ishigori;

import com.ghosts.abyss.technique.TechniqueCooldownManager;
import net.mcreator.jujutsucraft.network.JujutsucraftModVariables;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

/** Burnout is retained; only Ryu's actual selected discharge skills ignore it. */
public final class RyuBurnout {
    public static final int DOMAIN_SKILL = 1220;
    private RyuBurnout() {}

    public static boolean isDischargeSelected(Player player) {
        return player.getCapability(JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY)
                .map(v -> (v.SecondTechnique ? v.PlayerCurseTechnique2 : v.PlayerCurseTechnique) == 12D
                        && (v.PlayerSelectCurseTechnique == 5D
                            || v.PlayerSelectCurseTechnique == 6D
                            || v.PlayerSelectCurseTechnique == 7D))
                .orElse(false);
    }

    public static boolean isDomainSelected(Player player) {
        return player.getCapability(JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY)
                .map(v -> (v.SecondTechnique ? v.PlayerCurseTechnique2 : v.PlayerCurseTechnique) == 12D
                        && v.PlayerSelectCurseTechnique == 20D)
                .orElse(false);
    }

    /** JC's primary-CT=12 test otherwise exempts unrelated secondary techniques. */
    public static boolean isUnrelatedSecondaryMagic(Player player) {
        return player.getCapability(JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY)
                .map(v -> v.PlayerCurseTechnique == 12D && v.SecondTechnique
                        && v.PlayerCurseTechnique2 != 12D && !v.PhysicalAttack
                        && v.PlayerSelectCurseTechnique != 21D)
                .orElse(false);
    }

    public static boolean isDomainBurnoutLocked(Player player) {
        if (player instanceof ServerPlayer server) {
            return TechniqueCooldownManager.getPostDomainRemainingTicks(server) > 0;
        }
        return player.level().isClientSide()
                && player.getPersistentData().getInt("abyss_ui_cd_" + DOMAIN_SKILL) > 0;
    }

    public static boolean blocksStart(ServerPlayer player) {
        if (TechniqueCooldownManager.getPostDomainRemainingTicks(player) <= 0) return false;
        var tag = player.getMainHandItem().getTag();
        boolean itemCast = tag != null && tag.getBoolean("used_item");
        // Do not let an unrelated item cast borrow the selected discharge exemption.
        if (itemCast && isDischargeSelected(player)) return true;
        if (isDomainSelected(player)) return true;
        return !TechniqueCooldownManager.isSelectedPhysicalSkill(player)
                && !isDischargeSelected(player);
    }
}
