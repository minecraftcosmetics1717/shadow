package com.ghosts.abyss.tenshadows;

import com.ghosts.abyss.ability.AbilityScanHandler;
import net.mcreator.jujutsucraft.init.JujutsucraftModItems;
import net.mcreator.jujutsucraft.init.JujutsucraftModMobEffects;
import net.mcreator.jujutsucraft.network.JujutsucraftModVariables;
import net.mcreator.jujutsucraft.procedures.ChangeTechniqueTestProcedure;
import net.mcreator.jujutsucraft.procedures.TechniqueDecideProcedure;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.LevelAccessor;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.registries.ForgeRegistries;

/** Restores the JJSK Ten Shadows wheel without enabling its global selector. */
public final class TenShadowsAddonSkills {
    public static final int SAVAGE_JAW = 603;
    public static final int CANCEL_SAVAGE_JAW = 622;
    public static final int SAVAGE_JAW_END_COOLDOWN = 300;
    private static final int SLOT_COUNT = 23;
    private static final ResourceLocation SAVAGE_EFFECT =
            new ResourceLocation("jujutsucrafts", "savage_jaw_strike");

    private TenShadowsAddonSkills() {}

    public static boolean isLoaded() {
        return ModList.get().isLoaded("jujutsucrafts");
    }

    public static MobEffect savageEffect() {
        return ForgeRegistries.MOB_EFFECTS.getValue(SAVAGE_EFFECT);
    }

    public static boolean savageActive(LivingEntity entity) {
        MobEffect effect = savageEffect();
        return effect != null && entity.hasEffect(effect);
    }

    public static boolean activeTenShadows(ServerPlayer player) {
        var vars = player.getCapability(JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY).orElse(null);
        return vars != null && (vars.SecondTechnique ? vars.PlayerCurseTechnique2 : vars.PlayerCurseTechnique) == 6D;
    }

    private static boolean hasAdvancement(ServerPlayer player, String path) {
        var advancement = player.server.getAdvancements().getAdvancement(new ResourceLocation("jujutsucraft", path));
        return advancement != null && player.getAdvancements().getOrStartProgress(advancement).isDone();
    }

    private static double shadowState(ServerPlayer player, int index) {
        return player.getPersistentData().getDouble("TenShadowsTechnique" + index);
    }

    private static boolean canUseSavage(ServerPlayer player) {
        return savageEffect() != null && (savageActive(player)
                || shadowState(player, 1) >= 0D || shadowState(player, 2) >= 0D
                || shadowState(player, 3) >= 0D);
    }

    private static String translated(String key) {
        return Component.translatable(key).getString();
    }

    private static String shikigami(String name) {
        return translated("entity.jujutsucraft." + name);
    }

    private record Selection(String name, double cost, boolean passive, boolean physical) {
        Selection(String name, double cost) { this(name, cost, false, false); }
    }

    private static Selection describeSlot(ServerPlayer player, int slot, boolean scan) {
        boolean shift = player.isShiftKeyDown();
        boolean creative = player.isCreative();
        boolean transformed = savageActive(player);
        return switch (slot) {
            case 0, 1, 2 -> new Selection(translated("jujutsu.technique.attack" + (slot + 1)), 0D, false, true);
            case 3 -> {
                if (savageEffect() == null || (!scan && !canUseSavage(player))) yield null;
                yield transformed ? new Selection("Biting Twist", 150D, false, true)
                        : new Selection("Savage Jaw Strike", 100D, true, false);
            }
            case 4 -> new Selection(translated("jujutsu.technique.cancel"), 0D, true, true);
            case 5 -> new Selection(shikigami("divine_dog_white"), 100D);
            case 6 -> new Selection(shikigami("divine_dog_black"), 100D);
            case 7 -> shift && (hasAdvancement(player, "sorcerer_grade_special")
                    || player.hasEffect(JujutsucraftModMobEffects.SUKUNA_EFFECT.get()))
                    ? new Selection("Divine Dog: Shadow", 500D)
                    : new Selection(shikigami("divine_dog_totality"), 400D);
            case 8 -> shift && (creative || hasAdvancement(player, "skill_nue_titan"))
                    ? new Selection(shikigami("nue_totality"), 500D)
                    : new Selection(shikigami("nue"), 250D);
            case 9 -> new Selection(shikigami("great_serpent"), 300D);
            case 10 -> shift && shadowState(player, 6) >= 0D && shadowState(player, 4) >= 0D
                    ? new Selection("The Well's Unknown Abyss", 200D)
                    : new Selection(shikigami("toad"), 150D);
            case 11 -> {
                boolean elephant = (hasAdvancement(player, "skill_max_elephant") && shadowState(player, 7) >= 0D)
                        || shadowState(player, 7) > 0D;
                boolean piercing = shift && (creative || (elephant && hasAdvancement(player, "skill_max_elephant_piercing_blood")));
                yield piercing ? new Selection(translated("jujutsu.technique.choso3"), 200D)
                        : new Selection(shikigami("max_elephant"), 750D);
            }
            case 12 -> new Selection(shikigami("rabbit_escape"), 125D);
            case 13 -> new Selection(shikigami("round_deer"), 600D);
            case 14 -> new Selection(shikigami("piercing_ox"), 400D);
            case 15 -> new Selection(shikigami("tiger_funeral"), 400D);
            case 17 -> new Selection(shikigami("merged_beast_agito"), 600D);
            case 18 -> {
                String mahoraga = shikigami("eight_handled_sword_divergent_sila_divine_general_mahoraga");
                if (player.getItemBySlot(EquipmentSlot.HEAD).is(JujutsucraftModItems.MAHORAGA_WHEEL_HELMET.get())) {
                    yield new Selection(mahoraga, 0D, true, false);
                }
                boolean tamed = (hasAdvancement(player, "skill_mahoraga") && shadowState(player, 14) >= 0D)
                        || shadowState(player, 14) > 0D;
                boolean wheel = shift && (creative || (tamed && hasAdvancement(player, "skill_mahoraga_wheel")));
                yield wheel ? new Selection(translated("item.jujutsucraft.mahoraga_wheel_helmet"), 1000D, true, false)
                        : new Selection(mahoraga, 1000D);
            }
            case 19 -> new Selection("Shadow Dive", 50D);
            case 20 -> new Selection("Chimera Shadow Garden", 1250D);
            case 21 -> new Selection(translated("jujutsu.technique.cancel_domain"), 0D, true, true);
            case 22 -> transformed ? new Selection("Cancel Savage Jaw Strike", 0D, true, true) : null;
            default -> null;
        };
    }

    private static void apply(ServerPlayer player, int slot, Selection selection) {
        TechniqueDecideProcedure.execute(player, selection.passive(), selection.physical(),
                selection.cost(), 6D, slot, selection.name());
    }

    public static void select(ServerPlayer player, LevelAccessor world, double x, double y, double z) {
        var vars = player.getCapability(JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY).orElse(null);
        if (vars == null) return;
        int initial = (int) Math.round(vars.PlayerSelectCurseTechnique);
        if (AbilityScanHandler.isPermissive()) {
            Selection selection = describeSlot(player, initial, true);
            if (selection != null) apply(player, initial, selection);
            return;
        }
        int step = player.isShiftKeyDown() ? -1 : 1;
        int slot = Math.floorMod(initial + (vars.noChangeTechnique ? 0 : step), SLOT_COUNT);
        for (int i = 0; i < SLOT_COUNT; i++, slot = Math.floorMod(slot + step, SLOT_COUNT)) {
            Selection selection = describeSlot(player, slot, false);
            if (selection == null) continue;
            // Shadow Dive already bypasses native shikigami progression in Abyss.
            if (slot != 19 && ChangeTechniqueTestProcedure.execute(world, x, y, z, player, 6D, slot)) continue;
            apply(player, slot, selection);
            return;
        }
        apply(player, 0, describeSlot(player, 0, false));
    }

    /** Update the contextual entry without stepping the wheel after form changes. */
    public static void refreshSavageSelection(ServerPlayer player) {
        if (!activeTenShadows(player) || AbilityScanHandler.isPermissive()) return;
        var vars = player.getCapability(JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY).orElse(null);
        if (vars == null) return;
        int slot = (int) Math.round(vars.PlayerSelectCurseTechnique);
        if (slot != 3 && slot != 22) return;
        if (slot == 22 && !savageActive(player)) slot = 3;
        Selection selection = describeSlot(player, slot, false);
        if (selection == null) {
            slot = 0;
            selection = describeSlot(player, slot, false);
        }
        if (vars.PlayerSelectCurseTechnique != slot || !selection.name().equals(vars.PlayerSelectCurseTechniqueName)) {
            apply(player, slot, selection);
        }
    }
}
