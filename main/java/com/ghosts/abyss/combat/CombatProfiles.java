package com.ghosts.abyss.combat;

import com.ghosts.abyss.adrenaline.Adrenaline;
import com.ghosts.abyss.combat.chain.ChainController;
import com.ghosts.abyss.vessel.VesselAwakening;
import com.ghosts.abyss.vessel.VesselPossession;
import net.bettercombat.BetterCombat;
import net.bettercombat.logic.PlayerAttackHelper;
import net.bettercombat.logic.WeaponRegistry;
import net.mcreator.jujutsucraft.init.JujutsucraftModMobEffects;
import net.mcreator.jujutsucraft.network.JujutsucraftModVariables;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.network.chat.Component;
import net.mcreator.jujutsucraft.procedures.TechniqueDecideProcedure;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SwordItem;
import net.minecraftforge.registries.ForgeRegistries;

/** Shared input eligibility and server-owned combat animation timing. */
public final class CombatProfiles {
    private CombatProfiles() {}
    // Existing IDs are preserved for visual packets and compatibility.
    public static final int FIST = 0, DAGGER = 1, SWORD = 2, CUTLASS = 3,
            SCYTHE = 4, STAFF = 5, SPEAR = 6, MACE = 7, HAMMER = 8,
            GLAIVE = 9, BATTLESTAFF = 10, HALBERD = 11, RAPIER = 12, CLAW = 13, BLACK_ROPE = 14, PLAYFUL_CLOUD = 15, SHARPENED_PLAYFUL_CLOUD = 16;
    public static final double FIST_TICKS = 8D, DAGGER_TICKS = 9D;
    public static final float SWORD_SPEED = 1.5F;
    public static final double CUTLASS_TICKS = 11D, SCYTHE_TICKS = 16D,
            STAFF_TICKS = 14D, SPEAR_TICKS = 13D, MACE_TICKS = 12D, HAMMER_TICKS = 18D;
    public static final double GLAIVE_TICKS = 13D, BATTLESTAFF_TICKS = 14D,
            HALBERD_TICKS = 15D, RAPIER_TICKS = 10D, CLAW_TICKS = 8D;
    public static final double BLACK_ROPE_TICKS = 11D, PLAYFUL_CLOUD_TICKS = 14D, SHARPENED_PLAYFUL_CLOUD_TICKS = 14D;

    public static boolean removedSlot(double slot) { return slot == 1D || slot == 2D; }
    public static boolean attackSelected(Player p) {
        return p != null && p.getCapability(JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY)
                .map(v -> v.PlayerSelectCurseTechnique == 0D).orElse(false);
    }
    /** Migrate old selected basic slots without changing the active technique. */
    public static void normalizeRemovedSelection(ServerPlayer p) {
        var v = p.getCapability(JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY).orElse(null);
        if (v == null || !removedSlot(v.PlayerSelectCurseTechnique)
                || p.getPersistentData().getDouble("skill") != 0D
                || p.hasEffect(JujutsucraftModMobEffects.CURSED_TECHNIQUE.get())) return;
        double ct = v.SecondTechnique ? v.PlayerCurseTechnique2 : v.PlayerCurseTechnique;
        TechniqueDecideProcedure.execute(p, false, true, 0D, ct, 0D,
                Component.translatable("jujutsu.technique.attack1").getString());
    }
    public static boolean nativeItemCast(Player p) {
        if (p == null) return false;
        var tag = p.getMainHandItem().getTag();
        return tag != null && tag.getBoolean("used_item");
    }
    public static boolean canGuard(Player p) {
        if (p == null || !p.isAlive() || p.isSpectator() || p.isUsingItem() || p.isPassenger()
                || p.hasEffect(JujutsucraftModMobEffects.CURSED_TECHNIQUE.get())) return false;
        if (p instanceof ServerPlayer sp && (VesselAwakening.isAwakening(sp)
                || VesselPossession.isActive(sp) || Adrenaline.isAccelerating(sp)
                || (VesselAwakening.isItadori(sp) && sp.hasEffect(JujutsucraftModMobEffects.SUKUNA_EFFECT.get())))) return false;
        // Ordinary held items use fists; both animated cursed tools have explicit profiles.
        return true;
    }
    public static boolean eligible(Player p) {
        return canGuard(p) && attackSelected(p) && !nativeItemCast(p);
    }
    /** Explicit JC families take precedence over Better Combat fallback detection. */
    private static int explicitType(ItemStack stack) {
        if (stack.isEmpty()) return FIST;
        ResourceLocation id = ForgeRegistries.ITEMS.getKey(stack.getItem());
        if (id == null) return -1;
        if (id.getNamespace().equals("jujutsucraftv") && id.getPath().equals("sharpened_playful_cloud"))
            return SHARPENED_PLAYFUL_CLOUD;
        if (!"jujutsucraft".equals(id.getNamespace())) return -1;
        return switch (id.getPath()) {
            case "inverted_spear_of_heaven", "supreme_martial_solution", "fester_life_blade",
                    "slaughter_demon", "weapon_nanami", "hammer" -> DAGGER;
            case "itadori_arm", "hanami_hand", "pistol" -> FIST;
            case "split_soul_katana" -> SWORD;
            case "sword_black" -> CUTLASS;
            case "mei_mei_axe" -> SCYTHE;
            case "nyoi_staff" -> BATTLESTAFF;
            case "naginata" -> GLAIVE;
            case "g_staff" -> HALBERD;
            case "executioners_sword" -> RAPIER;
            case "garuda_item_ball" -> CLAW;
            case "black_rope" -> BLACK_ROPE;
            case "playful_cloud" -> PLAYFUL_CLOUD;
            case "gavel" -> MACE;
            case "gavel_long", "gavel_big" -> HAMMER;
            default -> -1;
        };
    }
    public static boolean isWeapon(ItemStack stack) {
        return explicitType(stack) >= 0 || stack.getItem() instanceof SwordItem
                || WeaponRegistry.getAttributes(stack) != null;
    }
    public static boolean geoSpecial(int type) {
        return type == BLACK_ROPE || type == PLAYFUL_CLOUD || type == SHARPENED_PLAYFUL_CLOUD;
    }
    private static boolean geoSpecial(ItemStack stack) {
        return geoSpecial(explicitType(stack));
    }
    public static int type(ItemStack stack) {
        int explicit = explicitType(stack);
        if (explicit >= 0) return explicit;
        var attributes = WeaponRegistry.getAttributes(stack);
        String category = attributes == null ? null : attributes.category();
        if (category == null) {
            return attributes != null || stack.getItem() instanceof SwordItem ? SWORD : FIST;
        }
        return switch (category) {
            case "fist" -> FIST;
            case "claw" -> CLAW;
            case "dagger" -> DAGGER;
            case "cutlass" -> CUTLASS;
            case "scythe" -> SCYTHE;
            case "staff" -> STAFF;
            case "battlestaff" -> BATTLESTAFF;
            case "glaive" -> GLAIVE;
            case "halberd" -> HALBERD;
            case "rapier" -> RAPIER;
            case "spear" -> SPEAR;
            case "mace" -> MACE;
            case "hammer" -> HAMMER;
            default -> SWORD;
        };
    }
    public static boolean twoHanded(int type) {
        return type == SCYTHE || type == STAFF || type == SPEAR || type == HAMMER
                || type == GLAIVE || type == BATTLESTAFF || type == HALBERD;
    }
    public static boolean twoHanded(ItemStack stack) {
        if (explicitType(stack) >= 0) return twoHanded(type(stack));
        var attributes = WeaponRegistry.getAttributes(stack);
        return twoHanded(type(stack)) || (attributes != null && attributes.isTwoHanded());
    }
    public static boolean alternatingHands(Player p) {
        ItemStack main = p.getMainHandItem(), off = p.getOffhandItem();
        if (ChainController.isChain(main) || ChainController.isChain(off)
                || geoSpecial(main) || geoSpecial(off) || twoHanded(main)) return false;
        if (off.isEmpty()) return type(main) == FIST;
        // Fallback items are not weapons for dual-wield eligibility.
        if (main.isEmpty() || !isWeapon(main) || !isWeapon(off) || twoHanded(off)) return false;
        var tag = off.getTag();
        return tag == null || !tag.getBoolean("used_item");
    }
    public static int comboSize(int type) {
        return switch (type) {
            case SWORD, STAFF, MACE, GLAIVE -> 3;
            case BATTLESTAFF -> 6;
            case SPEAR, HAMMER -> 1;
            default -> 2;
        };
    }
    public static String animation(int type, int index) {
        String name = switch (type) {
            case FIST -> "one_handed_punch";
            // Keep the grip in the main hand: the Geo models supply the moving segments.
            case BLACK_ROPE -> index == 1 ? "one_handed_slash_horizontal_left" : "one_handed_swipe_horizontal_right";
            case PLAYFUL_CLOUD, SHARPENED_PLAYFUL_CLOUD -> index == 1 ? "one_handed_slash_horizontal_left" : "one_handed_slash_horizontal_right";
            case SCYTHE -> index == 1 ? "two_handed_slash_horizontal_left" : "two_handed_slash_horizontal_right";
            case STAFF -> index == 2 ? "two_handed_slam" : index == 1
                    ? "two_handed_slash_horizontal_left" : "two_handed_slash_horizontal_right";
            case SPEAR -> "two_handed_stab_right";
            case GLAIVE -> switch (index) {
                case 0 -> "two_handed_slash_vertical_right";
                case 1 -> "two_handed_slash_vertical_left";
                default -> "two_handed_slash_horizontal_right";
            };
            case BATTLESTAFF -> switch (index) {
                case 0 -> "two_handed_slash_horizontal_right";
                case 1 -> "two_handed_slash_horizontal_left";
                case 2 -> "two_handed_spin";
                case 3 -> "two_handed_slam";
                case 4 -> "two_handed_stab_left";
                default -> "two_handed_stab_right";
            };
            case HALBERD -> index == 0 ? "two_handed_slash_vertical_left" : "two_handed_stab_right";
            case RAPIER -> index == 0 ? "one_handed_slash_horizontal_left" : "one_handed_stab";
            case CLAW -> index == 0 ? "one_handed_punch" : "one_handed_swipe_horizontal_right";
            case HAMMER -> "two_handed_slam";
            case MACE -> index == 2 ? "one_handed_slam" : index == 1
                    ? "one_handed_slash_horizontal_left" : "one_handed_slash_horizontal_right";
            default -> index == 2 ? "one_handed_stab" : index == 1
                    ? "one_handed_slash_horizontal_left" : "one_handed_slash_horizontal_right";
        };
        return "bettercombat:" + name;
    }
    public static boolean bladeEffect(int type) {
        return type == SWORD || type == DAGGER || type == CUTLASS || type == SCYTHE
                || type == SPEAR || type == GLAIVE || type == HALBERD || type == RAPIER || type == CLAW
                || type == SHARPENED_PLAYFUL_CLOUD;
    }
    public static boolean bladeEffect(int type, int index) {
        return bladeEffect(type) && !(type == CLAW && index == 0);
    }
    public static boolean thrustEffect(int type, int index) {
        return type == SPEAR || (type == SWORD && index == 2)
                || ((type == HALBERD || type == RAPIER) && index == 1);
    }
    public static boolean directHit(int type, int index) {
        return type == FIST || type == SPEAR || (type == CLAW && index == 0)
                || ((type == HALBERD || type == RAPIER) && index == 1)
                || (type == BATTLESTAFF && index >= 4);
    }
    public static boolean verticalSweep(int type, int index) {
        return type == HAMMER || ((type == STAFF || type == MACE) && index == 2)
                || (type == GLAIVE && index < 2) || (type == HALBERD && index == 0)
                || (type == BATTLESTAFF && index == 3);
    }
    public static boolean reverseSweep(int type, int index) {
        if (type == HALBERD || type == RAPIER) return index == 0;
        if (type == CLAW) return false;
        return index == 1;
    }
    public static String sound(int type, int index) {
        return switch (type) {
            case FIST -> "fist_punch";
            case DAGGER -> "sword_slash";
            case BLACK_ROPE -> "sword_slash";
            case PLAYFUL_CLOUD -> "staff_slash";
            case SHARPENED_PLAYFUL_CLOUD -> "sword_slash";
            case SCYTHE -> "scythe_slash";
            case STAFF -> index == 2 ? "staff_slam" : "staff_slash";
            case SPEAR -> "spear_stab";
            case GLAIVE -> index == 2 ? "glaive_slash_slow" : "glaive_slash_quick";
            case HALBERD -> index == 0 ? "glaive_slash_slow" : "spear_stab";
            case RAPIER -> index == 0 ? "rapier_slash" : "rapier_stab";
            case CLAW -> index == 0 ? "fist_punch" : "sword_slash";
            case BATTLESTAFF -> switch (index) {
                case 2 -> "staff_spin";
                case 3 -> "staff_slam";
                case 4, 5 -> "staff_stab";
                default -> "staff_slash";
            };
            case MACE -> index == 2 ? "mace_slam" : "mace_slash";
            case HAMMER -> "hammer_slam";
            default -> "sword_slash";
        };
    }
    public static String sound(int type) { return sound(type, 0); }
    public static float pitch(int type, int index) { return type == SWORD && index == 2 ? 1.2F : 1F; }
    public static int duration(Player p, int type) { return duration(p, type, false); }
    public static int duration(Player p, int type, boolean offHand) {
        // Use fixed base intervals for the fast classes so the ordinary vanilla
        // empty-hand/item attack attribute cannot make them slower than swords.
        double ticks = switch (type) {
            case FIST -> FIST_TICKS;
            case DAGGER -> DAGGER_TICKS;
            case CUTLASS -> CUTLASS_TICKS;
            case SCYTHE -> SCYTHE_TICKS;
            case STAFF -> STAFF_TICKS;
            case SPEAR -> SPEAR_TICKS;
            case MACE -> MACE_TICKS;
            case HAMMER -> HAMMER_TICKS;
            case GLAIVE -> GLAIVE_TICKS;
            case BATTLESTAFF -> BATTLESTAFF_TICKS;
            case HALBERD -> HALBERD_TICKS;
            case RAPIER -> RAPIER_TICKS;
            case CLAW -> CLAW_TICKS;
            case BLACK_ROPE -> BLACK_ROPE_TICKS;
            case PLAYFUL_CLOUD -> PLAYFUL_CLOUD_TICKS;
            case SHARPENED_PLAYFUL_CLOUD -> SHARPENED_PLAYFUL_CLOUD_TICKS;
            default -> {
                // Retain the existing main-hand sword timing. Off-hand swords
                // use the same base profile, not the other weapon's attribute.
                float minimum = 16F;
                float duration = offHand || BetterCombat.config == null
                        ? minimum : PlayerAttackHelper.getAttackCooldownTicksCapped(p);
                if (!Float.isFinite(duration)) duration = minimum;
                yield Math.max(minimum, duration) / SWORD_SPEED;
            }
        };
        return CombatTraits.scaleDuration(p, ticks);
    }
    public static float upswing() {
        return BetterCombat.config == null ? 0.25F : 0.5F * BetterCombat.config.getUpswingMultiplier();
    }
}
