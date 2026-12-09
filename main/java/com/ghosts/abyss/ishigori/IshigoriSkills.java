package com.ghosts.abyss.ishigori;

import com.ghosts.abyss.ability.AbilityScanHandler;
import net.mcreator.jujutsucraft.network.JujutsucraftModVariables;
import net.mcreator.jujutsucraft.procedures.ChangeTechniqueTestProcedure;
import net.mcreator.jujutsucraft.procedures.TechniqueDecideProcedure;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.LevelAccessor;

/** Explicit wheel order. Slot IDs stay stable even when displayed out of numeric order. */
public final class IshigoriSkills {
    public static final int TECHNIQUE = 12;
    private static final int[] ORDER = {0, 1, 2, 5, 7, 6, 8, 20, 21};
    private IshigoriSkills() {}

    public static boolean isActive(Player player) {
        return player.getCapability(JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY)
                .map(v -> (v.SecondTechnique ? v.PlayerCurseTechnique2 : v.PlayerCurseTechnique) == TECHNIQUE)
                .orElse(false);
    }
    public static boolean describe(ServerPlayer player, int slot) {
        String name;
        double cost;
        boolean physical = false, passive = false;
        switch (slot) {
            case 0, 1, 2 -> {
                name = Component.translatable("jujutsu.technique.attack" + (slot + 1)).getString();
                cost = 0D;
                physical = true;
            }
            case 5 -> { name = "Granite Blast"; cost = 200D; }
            case 7 -> { name = "Rapid Granite Blast"; cost = RapidGraniteBlast.CE_COST; }
            case 6 -> { name = "Multiple Granite Blast"; cost = 300D; }
            case 8 -> { name = "Discharge Punch"; cost = DischargePunch.CE_COST; physical = true; }
            case 20 -> { name = "All-Satiating Flavor Festival"; cost = 1000D; }
            case 21 -> {
                name = Component.translatable("jujutsu.technique.cancel_domain").getString();
                cost = 0D;
                physical = true;
                passive = true;
            }
            default -> { return false; }
        }
        TechniqueDecideProcedure.execute(player, passive, physical, cost, TECHNIQUE, slot, name);
        return true;
    }

    public static void select(ServerPlayer player, LevelAccessor world, double x, double y, double z) {
        var vars = player.getCapability(JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY).orElse(null);
        if (vars == null) return;
        int initial = (int) Math.round(vars.PlayerSelectCurseTechnique);
        if (AbilityScanHandler.isPermissive()) {
            describe(player, initial);
            return;
        }
        int index = -1;
        for (int i = 0; i < ORDER.length; i++) if (ORDER[i] == initial) { index = i; break; }
        int direction = player.isShiftKeyDown() ? -1 : 1;
        if (index < 0) index = direction > 0 ? 0 : ORDER.length - 1;
        else if (!vars.noChangeTechnique) index = Math.floorMod(index + direction, ORDER.length);
        for (int i = 0; i < ORDER.length; i++, index = Math.floorMod(index + direction, ORDER.length)) {
            int slot = ORDER[index];
            // Keep JC's domain mastery and active-domain/cancel requirements.
            if (ChangeTechniqueTestProcedure.execute(world, x, y, z, player, TECHNIQUE, slot)) continue;
            if (describe(player, slot)) return;
        }
        describe(player, 0);
    }
}
