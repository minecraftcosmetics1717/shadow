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
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;

/** Restores the JJSK Ten Shadows wheel without enabling its global selector. */
@Mod.EventBusSubscriber(modid = "abyss", bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class TenShadowsAddonSkills {
    public static final int SAVAGE_JAW = 603;
    public static final int CANCEL_SAVAGE_JAW = 622;
    public static final int SAVAGE_JAW_END_COOLDOWN = 300;
    private static final int SLOT_COUNT = 23;
    public static final int SHADOW_DOG = 607;
    public static final int WELLS_ABYSS = 610;
    public static final int ELEPHANT_PIERCING = 611;
    private static final String CAST_SKILL = "abyss_tenshadows_cast_skill";
    private static final String CAST_VARIANT = "abyss_tenshadows_cast_variant";
    private static final String SHADOW_DOG_NAME = "Divine Dog: Shadow";
    private static final String WELLS_NAME = "The Well's Unknown Abyss";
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

    /** Zero also means an untamed shikigami is available for its ritual. */
    private static boolean tamedAndAvailable(ServerPlayer player, int index, String advancement) {
        double state = shadowState(player, index);
        return state >= 0D && (state > 0D || hasAdvancement(player, advancement));
    }

    private static boolean canUseShadowDog(ServerPlayer player) {
        return hasAdvancement(player, "sorcerer_grade_special")
                || player.hasEffect(JujutsucraftModMobEffects.SUKUNA_EFFECT.get());
    }

    /** The extension requires both shikigami to be tamed, not unsummoned.
     * JC uses -1 for an active summon and -2 for a destroyed shikigami. */
    private static boolean tamedForFusion(ServerPlayer player, int index, String advancement) {
        double state = shadowState(player, index);
        return state > -2D && (state == 1D || hasAdvancement(player, advancement));
    }

    private static boolean canUseWells(ServerPlayer player) {
        return tamedForFusion(player, 4, "skill_nue")
                && tamedForFusion(player, 6, "skill_toad");
    }

    private static boolean canUseElephantPiercing(ServerPlayer player) {
        return player.isCreative() || (tamedAndAvailable(player, 7, "skill_max_elephant")
                && hasAdvancement(player, "skill_max_elephant_piercing_blood"));
    }

    private static boolean isVariantSlot(int skill) {
        return skill == SHADOW_DOG || skill == WELLS_ABYSS || skill == ELEPHANT_PIERCING;
    }

    private static int requestedVariant(ServerPlayer player, int skill) {
        if (!isVariantSlot(skill) || !activeTenShadows(player)) return 0;
        var vars = player.getCapability(JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY).orElse(null);
        if (vars == null || (int) vars.PlayerSelectCurseTechnique != skill - 600) return 0;
        String name = vars.PlayerSelectCurseTechniqueName;
        return switch (skill) {
            case SHADOW_DOG -> isLoaded() && SHADOW_DOG_NAME.equals(name) ? skill : 0;
            case WELLS_ABYSS -> isLoaded() && WELLS_NAME.equals(name) ? skill : 0;
            case ELEPHANT_PIERCING -> translated("jujutsu.technique.choso3").equals(name) ? skill : 0;
            default -> 0;
        };
    }

    private static boolean variantAllowed(ServerPlayer player, int variant) {
        return switch (variant) {
            case SHADOW_DOG -> isLoaded() && canUseShadowDog(player);
            case WELLS_ABYSS -> isLoaded() && canUseWells(player);
            case ELEPHANT_PIERCING -> canUseElephantPiercing(player);
            default -> true;
        };
    }

    /** Reject stale unlocked variants BEFORE JC charges the player's CE. */
    public static boolean validateSelectedVariant(ServerPlayer player) {
        if (!activeTenShadows(player)) return true;
        var vars = player.getCapability(JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY).orElse(null);
        if (vars == null) return true;
        int slot = (int) vars.PlayerSelectCurseTechnique;
        int variant = requestedVariant(player, 600 + slot);
        if (variantAllowed(player, variant)) return true;
        Selection selection = describeSlot(player, slot, false);
        if (selection != null) apply(player, slot, selection);
        return false;
    }

    /** Called only after JC commits a cast and resets its counters. */
    public static void captureCast(ServerPlayer player) {
        var data = player.getPersistentData();
        data.remove(CAST_SKILL);
        data.remove(CAST_VARIANT);
        int skill = (int) data.getDouble("skill");
        if (!activeTenShadows(player) || !isVariantSlot(skill)) return;
        var vars = player.getCapability(JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY).orElse(null);
        if (vars == null || (int) vars.PlayerSelectCurseTechnique != skill - 600) return;
        int variant = requestedVariant(player, skill);
        data.putInt(CAST_SKILL, skill);
        data.putInt(CAST_VARIANT, variantAllowed(player, variant) ? variant : 0);
        // Match JC's normal shikigami initialization, using the accepted cast's cost.
        data.putDouble("cnt10", Math.max(vars.PlayerSelectCurseTechniqueCost, 1D));
    }

    private static int castVariant(ServerPlayer player, int skill) {
        var data = player.getPersistentData();
        if (data.getInt(CAST_SKILL) == skill) return data.getInt(CAST_VARIANT);
        // Support an already-running native cast with no saved snapshot.
        int variant = requestedVariant(player, skill);
        return variantAllowed(player, variant) ? variant : 0;
    }

    /** The accepted cast, not a later crouch or a changed wheel entry, owns the variant. */
    public static boolean isAddonSummonCast(ServerPlayer player, int skill) {
        return (skill == SHADOW_DOG || skill == WELLS_ABYSS)
                && isLoaded() && castVariant(player, skill) == skill;
    }

    public static boolean ownsElephantCast(ServerPlayer player) {
        return player.getPersistentData().getDouble("skill") == ELEPHANT_PIERCING
                && (player.getPersistentData().getInt(CAST_SKILL) == ELEPHANT_PIERCING
                    || activeTenShadows(player));
    }

    public static boolean isElephantPiercingCast(ServerPlayer player) {
        return ownsElephantCast(player) && castVariant(player, ELEPHANT_PIERCING) == ELEPHANT_PIERCING;
    }

    public static void initializeNativeSummonCost(ServerPlayer player) {
        if (player.getPersistentData().getDouble("cnt10") != 0D) return;
        var vars = player.getCapability(JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY).orElse(null);
        if (vars != null) player.getPersistentData().putDouble("cnt10", Math.max(vars.PlayerSelectCurseTechniqueCost, 1D));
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
            case 7 -> shift && isLoaded() && canUseShadowDog(player)
                    ? new Selection(SHADOW_DOG_NAME, 500D)
                    : new Selection(shikigami("divine_dog_totality"), 400D);
            case 8 -> shift && (creative || hasAdvancement(player, "skill_nue_titan"))
                    ? new Selection(shikigami("nue_totality"), 500D)
                    : new Selection(shikigami("nue"), 250D);
            case 9 -> new Selection(shikigami("great_serpent"), 300D);
            case 10 -> shift && isLoaded() && canUseWells(player)
                    ? new Selection(WELLS_NAME, 200D)
                    : new Selection(shikigami("toad"), 150D);
            case 11 -> {
                boolean piercing = shift && canUseElephantPiercing(player);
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
            // JC rejects ordinary Toad while its summon is active (-1).
            // The fusion has its own stricter taming/destroyed-state checks.
            boolean wells = slot == 10 && WELLS_NAME.equals(selection.name()) && canUseWells(player);
            if (slot != 19 && !wells
                    && ChangeTechniqueTestProcedure.execute(world, x, y, z, player, 6D, slot)) continue;
            apply(player, slot, selection);
            return;
        }
        apply(player, 0, describeSlot(player, 0, false));
    }

    /** Refresh only the Toad/fusion slot when crouching changes or a taming
     * advancement is earned. Do not disturb a cast or the ability catalog. */
    @SubscribeEvent
    public static void refreshWellsSelection(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)
                || player.tickCount % 2 != 0 || !player.isAlive() || !isLoaded()
                || !activeTenShadows(player) || AbilityScanHandler.isPermissive()
                || player.getPersistentData().getDouble("skill") != 0D
                || player.hasEffect(JujutsucraftModMobEffects.CURSED_TECHNIQUE.get())) return;
        var vars = player.getCapability(JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY).orElse(null);
        if (vars == null || vars.PlayerSelectCurseTechnique != 10D) return;
        Selection selection = describeSlot(player, 10, false);
        if (selection == null || (selection.name().equals(vars.PlayerSelectCurseTechniqueName)
                && selection.cost() == vars.PlayerSelectCurseTechniqueCostOrgin)) return;
        if (!WELLS_NAME.equals(selection.name()) && ChangeTechniqueTestProcedure.execute(
                player.level(), player.getX(), player.getY(), player.getZ(), player, 6D, 10D)) {
            vars.noChangeTechnique = true;
            select(player, player.level(), player.getX(), player.getY(), player.getZ());
            return;
        }
        apply(player, 10, selection);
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
