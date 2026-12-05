package com.ghosts.abyss.tenshadows;

import com.ghosts.abyss.ability.AbilityScanHandler;
import net.mcreator.jujutsucraft.init.JujutsucraftModMobEffects;
import net.mcreator.jujutsucraft.network.JujutsucraftModVariables;
import net.mcreator.jujutsucraft.procedures.ChangeTechniqueTestProcedure;
import net.mcreator.jujutsucraft.procedures.TechniqueDecideProcedure;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffect;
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
    // Explicit order keeps every existing JC selection ID intact. Slot 23 goes after Elephant.
    private static final int[] WHEEL = {0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11,
            TenShadowsSlotBindings.PIERCING_SLOT, 12, 13, 14, 15, 17, 18, 19, 20, 21, 22};
    public static final int SHADOW_DOG = 607;
    public static final int WELLS_ABYSS = 610;
    public static final int MAX_ELEPHANT = 611;
    public static final int ELEPHANT_PIERCING = 600 + TenShadowsSlotBindings.PIERCING_SLOT;
    private static final String CAST_SKILL = "abyss_tenshadows_cast_skill";
    private static final String CAST_VARIANT = "abyss_tenshadows_cast_variant";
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

    private static double shadowState(ServerPlayer player, int index) {
        return player.getPersistentData().getDouble("TenShadowsTechnique" + index);
    }

    private static boolean isVariantSlot(int skill) {
        return TenShadowsSlotBindings.paired(skill - 600);
    }

    private static int requestedVariant(ServerPlayer player, int skill) {
        if (!isVariantSlot(skill) || !activeTenShadows(player)) return 0;
        var vars = player.getCapability(JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY).orElse(null);
        if (vars == null || (int) vars.PlayerSelectCurseTechnique != skill - 600) return 0;
        return TenShadowsSlotBindings.isVariantName(skill - 600, vars.PlayerSelectCurseTechniqueName) ? skill : 0;
    }

    private static boolean variantAllowed(ServerPlayer player, int variant) {
        return variant == 0 || TenShadowsSlotBindings.available(player, variant - 600, true);
    }

    /** Reject stale/unavailable variants BEFORE JC charges the player's CE. */
    public static boolean validateSelectedVariant(ServerPlayer player) {
        if (!activeTenShadows(player)) return true;
        var vars = player.getCapability(JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY).orElse(null);
        if (vars == null) return true;
        int slot = (int) vars.PlayerSelectCurseTechnique;
        if (slot == TenShadowsSlotBindings.PIERCING_SLOT) return TenShadowsSlotBindings.piercingAvailable(player);
        if (!TenShadowsSlotBindings.paired(slot)) return true;
        // Crouch may have changed since the last contextual refresh. Explicit hotkeys
        // have already selected their exact variant and must not be overridden.
        if (slot == 11 && !TenShadowsSlotBindings.isForced(player)) {
            TenShadowsSlotBindings.apply(player, slot, TenShadowsSlotBindings.contextual(player, slot));
        }
        boolean variant = requestedVariant(player, 600 + slot) != 0;
        if (!TenShadowsSlotBindings.available(player, slot, variant)) return false;
        if (slot == 11 && variant) return MaxElephantDrop.prepare(player);
        // Clear any target from a rejected/previous drop; normal summons never use it.
        MaxElephantDrop.clear(player);
        return true;
    }

    /** Called only after JC commits a cast and resets its counters. */
    public static void captureCast(ServerPlayer player) {
        var data = player.getPersistentData();
        data.remove(CAST_SKILL);
        data.remove(CAST_VARIANT);
        int skill = (int) data.getDouble("skill");
        if (!activeTenShadows(player) || (!isVariantSlot(skill) && skill != ELEPHANT_PIERCING)) return;
        var vars = player.getCapability(JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY).orElse(null);
        if (vars == null || (int) vars.PlayerSelectCurseTechnique != skill - 600) return;
        int variant = requestedVariant(player, skill);
        data.putInt(CAST_SKILL, skill);
        // This is the accepted selection. Do not re-evaluate crouch or availability
        // once the cast has been charged (summon state may change during execution).
        data.putInt(CAST_VARIANT, variant);
        data.putDouble("cnt10", Math.max(vars.PlayerSelectCurseTechniqueCost, 1D));
    }

    public static boolean hasCapturedCast(ServerPlayer player, int skill) {
        return player.getPersistentData().getInt(CAST_SKILL) == skill;
    }

    private static int castVariant(ServerPlayer player, int skill) {
        var data = player.getPersistentData();
        if (data.getInt(CAST_SKILL) == skill) return data.getInt(CAST_VARIANT);
        int variant = requestedVariant(player, skill);
        return variantAllowed(player, variant) ? variant : 0;
    }

    public static boolean isCapturedVariant(ServerPlayer player, int skill) {
        return hasCapturedCast(player, skill) && castVariant(player, skill) == skill;
    }

    /** The accepted cast, not a later crouch or a changed wheel entry, owns the variant. */
    public static boolean isAddonSummonCast(ServerPlayer player, int skill) {
        return (skill == SHADOW_DOG || skill == WELLS_ABYSS)
                && isLoaded() && castVariant(player, skill) == skill;
    }

    public static boolean ownsElephantCast(ServerPlayer player) {
        return player.getPersistentData().getDouble("skill") == MAX_ELEPHANT
                && (hasCapturedCast(player, MAX_ELEPHANT) || activeTenShadows(player));
    }

    public static boolean isElephantPiercingCast(ServerPlayer player) {
        return player.getPersistentData().getDouble("skill") == ELEPHANT_PIERCING
                && (hasCapturedCast(player, ELEPHANT_PIERCING) || activeTenShadows(player))
                && TenShadowsSlotBindings.piercingAvailable(player);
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
        if (TenShadowsSlotBindings.paired(slot) || slot == TenShadowsSlotBindings.PIERCING_SLOT) {
            var selection = slot == TenShadowsSlotBindings.PIERCING_SLOT
                    ? TenShadowsSlotBindings.normal(player, slot) : TenShadowsSlotBindings.contextual(player, slot);
            return new Selection(selection.name(), selection.cost(), selection.passive(), selection.physical());
        }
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
            case 9 -> new Selection(shikigami("great_serpent"), 300D);
            case 12 -> new Selection(shikigami("rabbit_escape"), 125D);
            case 13 -> new Selection(shikigami("round_deer"), 600D);
            case 14 -> new Selection(shikigami("piercing_ox"), 400D);
            case 15 -> new Selection(shikigami("tiger_funeral"), 400D);
            case 17 -> new Selection(shikigami("merged_beast_agito"), 600D);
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

    private static boolean slotAvailable(ServerPlayer player, LevelAccessor world, double x, double y, double z,
                                         int slot, Selection selection) {
        if (slot == TenShadowsSlotBindings.PIERCING_SLOT) return TenShadowsSlotBindings.piercingAvailable(player);
        if (TenShadowsSlotBindings.paired(slot)) {
            return TenShadowsSlotBindings.available(player, slot,
                    TenShadowsSlotBindings.isVariantName(slot, selection.name()));
        }
        // Shadow Dive already bypasses native shikigami progression in Abyss.
        return slot == 19 || !ChangeTechniqueTestProcedure.execute(world, x, y, z, player, 6D, slot);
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
        int index = -1;
        for (int i = 0; i < WHEEL.length; i++) if (WHEEL[i] == initial) { index = i; break; }
        if (index < 0) index = step > 0 ? WHEEL.length - 1 : 0;
        index = Math.floorMod(index + (vars.noChangeTechnique ? 0 : step), WHEEL.length);
        for (int i = 0; i < WHEEL.length; i++, index = Math.floorMod(index + step, WHEEL.length)) {
            int slot = WHEEL[index];
            Selection selection = describeSlot(player, slot, false);
            if (selection == null || !slotAvailable(player, world, x, y, z, slot, selection)) continue;
            apply(player, slot, selection);
            return;
        }
        apply(player, 0, describeSlot(player, 0, false));
    }

    /** Keep the contextual wheel in sync with crouch and component availability. */
    @SubscribeEvent
    public static void refreshWellsSelection(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)
                || player.tickCount % 2 != 0 || !player.isAlive()
                || !activeTenShadows(player) || AbilityScanHandler.isPermissive()
                || player.getPersistentData().getDouble("skill") != 0D
                || player.hasEffect(JujutsucraftModMobEffects.CURSED_TECHNIQUE.get())) return;
        var vars = player.getCapability(JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY).orElse(null);
        if (vars == null) return;
        int slot = (int) vars.PlayerSelectCurseTechnique;
        if (!TenShadowsSlotBindings.paired(slot) && slot != TenShadowsSlotBindings.PIERCING_SLOT) return;
        Selection selection = describeSlot(player, slot, false);
        if (!slotAvailable(player, player.level(), player.getX(), player.getY(), player.getZ(), slot, selection)) {
            vars.noChangeTechnique = true;
            select(player, player.level(), player.getX(), player.getY(), player.getZ());
            return;
        }
        if (selection.name().equals(vars.PlayerSelectCurseTechniqueName)
                && selection.cost() == vars.PlayerSelectCurseTechniqueCostOrgin) return;
        apply(player, slot, selection);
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
            selection = describeSlot(player, 0, false);
        }
        if (vars.PlayerSelectCurseTechnique != slot || !selection.name().equals(vars.PlayerSelectCurseTechniqueName)) {
            apply(player, slot, selection);
        }
    }
}
