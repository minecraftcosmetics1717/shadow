package com.ghosts.abyss.tenshadows;

import com.ghosts.abyss.Abyss;
import com.ghosts.abyss.ability.ScannedAbility;
import com.ghosts.abyss.network.PacketToggleAbsorbedTechnique;
import com.ghosts.abyss.vessel.VesselAwakening;
import com.ghosts.abyss.vessel.VesselPossession;
import net.mcreator.jujutsucraft.init.JujutsucraftModItems;
import net.mcreator.jujutsucraft.init.JujutsucraftModMobEffects;
import net.mcreator.jujutsucraft.network.JujutsucraftModVariables;
import net.mcreator.jujutsucraft.procedures.ChangeTechniqueTestProcedure;
import net.mcreator.jujutsucraft.procedures.KeyStartTechniqueOnKeyPressedProcedure;
import net.mcreator.jujutsucraft.procedures.KeyStartTechniqueOnKeyReleasedProcedure;
import net.mcreator.jujutsucraft.procedures.KeySwitchCursedTechniqueOnKeyPressedProcedure;
import net.mcreator.jujutsucraft.procedures.TechniqueDecideProcedure;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Virtual binding indices are storage/UI identities only. JC always casts the real slot. */
@Mod.EventBusSubscriber(modid = "abyss", bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class TenShadowsSlotBindings {
    public static final int CT = 6;
    public static final int VARIANT_OFFSET = 100;
    public static final int PIERCING_SLOT = 23;
    public static final int LEGACY_PIERCING_BINDING = 111;
    public static final int DROP_BINDING = 211;
    private static final int[] PAIRS = {7, 8, 10, 11, 18};
    private record Forced(ServerPlayer player, int slot, Selection selection) {}
    private record Held(int binding, int skill) {}
    private static final ThreadLocal<Forced> FORCED = new ThreadLocal<>();
    private static final Map<UUID, Held> HELD = new HashMap<>();

    public record Selection(String name, double cost, boolean passive, boolean physical) {
        Selection(String name, double cost) { this(name, cost, false, false); }
    }

    private TenShadowsSlotBindings() {}

    public static boolean paired(int slot) {
        return slot == 7 || slot == 8 || slot == 10 || slot == 11 || slot == 18;
    }
    public static boolean handles(int ct, int binding) {
        return ct == CT && (binding == PIERCING_SLOT || binding == LEGACY_PIERCING_BINDING
                || binding == DROP_BINDING || paired(binding) || paired(binding - VARIANT_OFFSET));
    }
    private static boolean variantId(int binding) {
        return binding == DROP_BINDING || (binding != LEGACY_PIERCING_BINDING && paired(binding - VARIANT_OFFSET));
    }
    private static int base(int binding) {
        if (binding == LEGACY_PIERCING_BINDING) return PIERCING_SLOT;
        if (binding == DROP_BINDING) return 11;
        return variantId(binding) ? binding - VARIANT_OFFSET : binding;
    }
    private static int variantBinding(int slot) { return slot == 11 ? DROP_BINDING : slot + VARIANT_OFFSET; }
    private static int catalogOrder(int binding) {
        if (base(binding) == PIERCING_SLOT) return 11 * 3 + 2;
        return base(binding) * 3 + (variantId(binding) ? 1 : 0);
    }
    private static String translated(String key) { return Component.translatable(key).getString(); }
    private static String shikigami(String name) { return translated("entity.jujutsucraft." + name); }
    private static boolean has(ServerPlayer p, String path) {
        var a = p.server.getAdvancements().getAdvancement(new ResourceLocation("jujutsucraft", path));
        return a != null && p.getAdvancements().getOrStartProgress(a).isDone();
    }
    private static double state(ServerPlayer p, int index) {
        return p.getPersistentData().getDouble("TenShadowsTechnique" + index);
    }
    private static boolean tamed(ServerPlayer p, int index, String advancement) {
        return state(p, index) >= 0D && (state(p, index) > 0D || has(p, advancement));
    }
    private static boolean wheelEquipped(ServerPlayer p) {
        return p.getItemBySlot(EquipmentSlot.HEAD).is(JujutsucraftModItems.MAHORAGA_WHEEL_HELMET.get());
    }
    private static boolean variantExists(int slot) {
        return (slot != 7 && slot != 10) || TenShadowsAddonSkills.isLoaded();
    }
    public static boolean unlocked(ServerPlayer p, int slot) {
        if (!variantExists(slot)) return false;
        return switch (slot) {
            case 7 -> has(p, "sorcerer_grade_special") || p.hasEffect(JujutsucraftModMobEffects.SUKUNA_EFFECT.get());
            case 8 -> p.isCreative() || has(p, "skill_nue_titan");
            case 10 -> tamed(p, 4, "skill_nue") && tamed(p, 6, "skill_toad");
            // Crushing Drop is a summon of a tamed elephant, not a remote taming ritual.
            case 11 -> p.isCreative() || tamed(p, 7, "skill_max_elephant");
            case 18 -> !wheelEquipped(p) && (p.isCreative() || (tamed(p, 14, "skill_mahoraga") && has(p, "skill_mahoraga_wheel")));
            default -> false;
        };
    }
    /** Native JC unlock: tamed Max Elephant and its Semi-Grade 1 advancement. */
    public static boolean piercingAvailable(ServerPlayer p) {
        if (state(p, 7) < 0D) return false;
        return p.isCreative() || (tamed(p, 7, "skill_max_elephant")
                && has(p, "skill_max_elephant_piercing_blood"));
    }

    public static Selection normal(ServerPlayer p, int slot) {
        return switch (slot) {
            case 7 -> new Selection(shikigami("divine_dog_totality"), 400D);
            case 8 -> new Selection(shikigami("nue"), 250D);
            case 10 -> new Selection(shikigami("toad"), 150D);
            case 11 -> new Selection(shikigami("max_elephant"), 750D);
            case PIERCING_SLOT -> new Selection(translated("jujutsu.technique.choso3"), 200D);
            case 18 -> new Selection(shikigami("eight_handled_sword_divergent_sila_divine_general_mahoraga"), wheelEquipped(p) ? 0D : 1000D, wheelEquipped(p), false);
            default -> null;
        };
    }
    public static Selection variant(int slot) {
        return switch (slot) {
            case 7 -> new Selection("Divine Dog: Shadow", 500D);
            case 8 -> new Selection(shikigami("nue_totality"), 500D);
            case 10 -> new Selection("The Well's Unknown Abyss", 200D);
            case 11 -> new Selection("Max Elephant: Crushing Drop", 750D);
            case 18 -> new Selection(translated("item.jujutsucraft.mahoraga_wheel_helmet"), 1000D, true, false);
            default -> null;
        };
    }
    /** Ordinary wheel keeps the existing contextual crouch behavior. */
    public static boolean contextualVariant(ServerPlayer p, int slot) {
        return p.isShiftKeyDown() && unlocked(p, slot);
    }
    public static Selection contextual(ServerPlayer p, int slot) {
        return contextualVariant(p, slot) ? variant(slot) : normal(p, slot);
    }
    public static boolean isVariantName(int slot, String name) {
        Selection v = variant(slot);
        return v != null && v.name().equals(name);
    }
    /** Fusion reserves the components without corrupting JC's destruction/recall NBT. */
    public static boolean reserved(ServerPlayer p, int slot) {
        return (slot == 8 || slot == 10) && WellsSummonTracker.active(p);
    }
    private static boolean temporarilyUnavailable(ServerPlayer p, int slot, boolean variant) {
        if (reserved(p, slot)) return true;
        if (state(p, slot - 4) == -1D) return true;
        return slot == 10 && variant && state(p, 4) == -1D;
    }
    public static boolean available(ServerPlayer p, int slot, boolean variant) {
        if (slot == PIERCING_SLOT) return !variant && piercingAvailable(p);
        if (!paired(slot) || reserved(p, slot) || state(p, slot - 4) < 0D) return false;
        if (variant && !unlocked(p, slot)) return false;
        // The fusion has separate taming requirements for both components.
        if (slot == 10 && variant) return state(p, 4) >= 0D;
        return !ChangeTechniqueTestProcedure.execute(p.level(), p.getX(), p.getY(), p.getZ(), p, CT, slot);
    }
    public static void apply(ServerPlayer p, int slot, Selection selection) {
        TechniqueDecideProcedure.execute(p, selection.passive(), selection.physical(), selection.cost(), CT, slot, selection.name());
    }
    public static boolean isForced(ServerPlayer p) {
        Forced f = FORCED.get();
        return f != null && f.player() == p;
    }
    /** Native StartCursedTechnique re-selects the skill: retain the requested variant for that call too. */
    public static boolean applyForced(ServerPlayer p) {
        Forced f = FORCED.get();
        if (f == null || f.player() != p) return false;
        apply(p, f.slot(), f.selection());
        return true;
    }

    public static List<ScannedAbility> catalog(ServerPlayer p, List<ScannedAbility> original) {
        List<ScannedAbility> result = new ArrayList<>();
        for (ScannedAbility a : original) if (!paired(a.select()) && a.select() != PIERCING_SLOT) result.add(a);
        for (int slot : PAIRS) {
            if (!temporarilyUnavailable(p, slot, false)) {
                Selection n = normal(p, slot);
                result.add(new ScannedAbility(CT, slot, n.name(), n.cost(), n.physical(), n.passive(), available(p, slot, false)));
            }
            if (variantExists(slot) && !temporarilyUnavailable(p, slot, true)) {
                Selection v = variant(slot);
                result.add(new ScannedAbility(CT, variantBinding(slot), v.name(), v.cost(), v.physical(), v.passive(), available(p, slot, true)));
            }
        }
        // The actual wheel entry is slot 23, not a virtual variant ID.
        if (piercingAvailable(p)) {
            Selection v = normal(p, PIERCING_SLOT);
            result.add(new ScannedAbility(CT, PIERCING_SLOT, v.name(), v.cost(), v.physical(), v.passive(), true));
        }
        result.sort(Comparator.comparingInt(a -> catalogOrder(a.select())));
        return result;
    }

    private static boolean switchToTenShadows(ServerPlayer p) {
        if (TenShadowsAddonSkills.activeTenShadows(p)) return true;
        var vars = p.getCapability(JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY).orElse(null);
        if (vars == null) return false;
        var data = p.getPersistentData();
        int inactive = (int)(vars.SecondTechnique ? vars.PlayerCurseTechnique : vars.PlayerCurseTechnique2);
        if (inactive == CT) {
            KeySwitchCursedTechniqueOnKeyPressedProcedure.execute(p.level(), p.getX(), p.getY(), p.getZ(), p);
        } else if (!data.getBoolean("jujutsuslop_absorbed_active") && data.contains("jujutsuslop_secondary_ct")
                && (int)data.getDouble("jujutsuslop_secondary_ct") == CT) {
            PacketToggleAbsorbedTechnique.toggle(p);
        } else if (data.getBoolean("jujutsuslop_absorbed_active") && data.contains("jujutsuslop_original_ct")
                && (int)data.getDouble("jujutsuslop_original_ct") == CT) {
            if (vars.SecondTechnique) KeySwitchCursedTechniqueOnKeyPressedProcedure.execute(p.level(), p.getX(), p.getY(), p.getZ(), p);
            PacketToggleAbsorbedTechnique.toggle(p);
        }
        return TenShadowsAddonSkills.activeTenShadows(p);
    }
    public static void activate(ServerPlayer p, int binding, boolean press) {
        if (p == null || !handles(CT, binding)) return;
        var data = p.getPersistentData();
        if (!press) {
            Held held = HELD.get(p.getUUID());
            if (held != null && held.binding() == binding) {
                HELD.remove(p.getUUID());
                int running = (int)data.getDouble("skill");
                if (running == held.skill() || running == 0) KeyStartTechniqueOnKeyReleasedProcedure.execute(p);
            }
            return;
        }
        if (!p.isAlive() || p.isSpectator() || VesselAwakening.isAwakening(p) || VesselPossession.isActive(p)
                || data.getDouble("skill") != 0D || p.hasEffect(JujutsucraftModMobEffects.CURSED_TECHNIQUE.get())) return;
        int slot = base(binding);
        boolean useVariant = slot != PIERCING_SLOT && (variantId(binding) || contextualVariant(p, slot));
        if (!available(p, slot, useVariant) || !switchToTenShadows(p) || !available(p, slot, useVariant)) return;
        Selection choice = useVariant ? variant(slot) : normal(p, slot);
        if (choice == null) return;
        data.putBoolean("PRESS_W", false);
        data.putBoolean("PRESS_SPACE", false);
        FORCED.set(new Forced(p, slot, choice));
        try {
            apply(p, slot, choice);
            KeyStartTechniqueOnKeyPressedProcedure.execute(p.level(), p.getX(), p.getY(), p.getZ(), p);
            if (data.getDouble("skill") == 600D + slot && p.hasEffect(JujutsucraftModMobEffects.CURSED_TECHNIQUE.get())) {
                HELD.put(p.getUUID(), new Held(binding, 600 + slot));
            } else {
                data.putBoolean("PRESS_Z", false);
            }
        } catch (RuntimeException ex) {
            Abyss.LOGGER.warn("Could not activate Ten Shadows binding {}: {}", binding, ex.getMessage());
            if (data.getDouble("skill") == 0D) data.putBoolean("PRESS_Z", false);
        } finally { FORCED.remove(); }
    }
    @SubscribeEvent
    public static void logout(PlayerEvent.PlayerLoggedOutEvent e) {
        HELD.remove(e.getEntity().getUUID());
    }
}
