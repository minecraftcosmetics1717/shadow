package com.ghosts.abyss.blood;

import com.ghosts.abyss.ability.AbilityScanHandler;
import com.ghosts.abyss.technique.TechniqueCooldownManager;
import com.ghosts.abyss.vessel.VesselAwakening;
import net.mcreator.jujutsucraft.init.JujutsucraftModMobEffects;
import net.mcreator.jujutsucraft.network.JujutsucraftModVariables;
import net.mcreator.jujutsucraft.procedures.ChangeTechniqueTestProcedure;
import net.mcreator.jujutsucraft.procedures.TechniqueDecideProcedure;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.LevelAccessor;
import net.minecraftforge.fml.ModList;

/** Make JJSK's existing attacks part of the regular CT 10 selection.
 * No direct addon imports: JC-only installations keep their native wheel. */
public final class BloodAddonSkills {
    public static final int CRIMSON_BINDING = 1010;
    public static final int BLOOD_METEORITE = 1011;
    public static final int CRIMSON_BINDING_COOLDOWN = 300;
    public static final int BLOOD_METEORITE_COOLDOWN = 60 * 20;
    public static final double CRIMSON_BINDING_CE = 200D;
    public static final double BLOOD_METEORITE_CE = 250D;

    private BloodAddonSkills() {}

    public static boolean isLoaded() {
        return ModList.get().isLoaded("jujutsucrafts");
    }

    public static boolean isAddonSkill(int skill) {
        return skill == CRIMSON_BINDING || skill == BLOOD_METEORITE;
    }

    /** Preserve all JC slot IDs, names, costs, flags and normal requirement checks. */
    private static boolean isKnownSlot(int slot) {
        return switch (slot) {
            case 0, 1, 2, 5, 6, 7, 8, 9, 10, 11, 16, 18, 20, 21 -> true;
            default -> false;
        };
    }

    public static boolean describe(ServerPlayer player, int slot) {
        String name;
        double cost;
        boolean passive = false;
        boolean physical = false;
        switch (slot) {
            case 0, 1, 2 -> {
                name = Component.translatable("jujutsu.technique.attack" + (slot + 1)).getString();
                cost = 0D;
                physical = true;
            }
            case 5 -> { name = translated("jujutsu.technique.choso1"); cost = 120D; }
            case 6 -> { name = translated("jujutsu.technique.choso2"); cost = 25D; }
            case 7 -> { name = translated("jujutsu.technique.choso3"); cost = 200D; }
            case 8 -> { name = translated("jujutsu.technique.choso4"); cost = 100D; }
            case 9 -> {
                name = translated("jujutsu.technique.choso5");
                cost = player.hasEffect(JujutsucraftModMobEffects.DEATH_PAINTING_BLOOD.get()) ? 0D : 100D;
                passive = true;
            }
            case 10 -> { if (!isLoaded()) return false; name = "Crimson Binding"; cost = CRIMSON_BINDING_CE; }
            case 11 -> { if (!isLoaded()) return false; name = "Blood Meteorite"; cost = BLOOD_METEORITE_CE; }
            case 16 -> { name = translated("jujutsu.technique.choso6"); cost = 400D; }
            case 18 -> { name = translated("item.jujutsucraft.wing_king_chestplate"); cost = 150D; }
            case 20 -> { name = translated("effect.domain_expansion"); cost = 1250D; }
            case 21 -> {
                name = translated("jujutsu.technique.cancel_domain");
                cost = 0D;
                passive = true;
                physical = true;
            }
            default -> { return false; }
        }
        TechniqueDecideProcedure.execute(player, passive, physical, cost, 10D, slot, name);
        return true;
    }

    private static String translated(String key) {
        return Component.translatable(key).getString();
    }

    /** All real selections use native requirement checks, including the
     * existing Abyss blood/weather gate. The catalog asks for exact IDs. */
    public static void select(ServerPlayer player, LevelAccessor world, double x, double y, double z) {
        var vars = player.getCapability(JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY).orElse(null);
        if (vars == null) return;
        int initial = (int)Math.round(vars.PlayerSelectCurseTechnique);
        if (AbilityScanHandler.isPermissive()) {
            describe(player, initial);
            return;
        }
        int step = player.isShiftKeyDown() ? -1 : 1;
        int slot = Math.floorMod(initial + (vars.noChangeTechnique ? 0 : step), 22);
        for (int i = 0; i < 22; i++, slot = Math.floorMod(slot + step, 22)) {
            if (!isKnownSlot(slot)) continue;
            if (!BloodSkillAvailability.allowed(player, 1000 + slot)) continue;
            if (ChangeTechniqueTestProcedure.execute(world, x, y, z, player, 10D, slot)) continue;
            if (describe(player, slot)) return;
        }
        // Ordinary physical Attack is always a safe fallback, just like JC.
        describe(player, 0);
    }

    /** Called by JJSK's actual dispatch BEFORE its skill procedure executes.
     * True means the native addon attack is allowed to proceed. */
    public static boolean beforeExecution(ServerPlayer player, int skill) {
        if (!BloodSkillAvailability.allowed(player, skill)) {
            VesselAwakening.clearCast(player);
            return false;
        }
        if (player.getPersistentData().getDouble("cnt1") == 0D) {
            if (!BloodManipulationEvents.payCast(player, skill)) {
                VesselAwakening.clearCast(player);
                return false;
            }
            if (!player.isCreative()) {
                TechniqueCooldownManager.startCooldown(player, skill,
                        skill == CRIMSON_BINDING ? CRIMSON_BINDING_COOLDOWN : BLOOD_METEORITE_COOLDOWN);
            }
        }
        return true;
    }
}
