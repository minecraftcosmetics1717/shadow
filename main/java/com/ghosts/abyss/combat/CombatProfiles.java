package com.ghosts.abyss.combat;

import com.ghosts.abyss.adrenaline.Adrenaline;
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
    public static final int FIST = 0, DAGGER = 1, SWORD = 2;
    private static final ResourceLocation ISOH = new ResourceLocation("jujutsucraft", "inverted_spear_of_heaven");
    private static final ResourceLocation SSK = new ResourceLocation("jujutsucraft", "split_soul_katana");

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
        ItemStack stack = p.getMainHandItem();
        return stack.isEmpty() || stack.getItem() instanceof SwordItem
                || SSK.equals(ForgeRegistries.ITEMS.getKey(stack.getItem()))
                || ISOH.equals(ForgeRegistries.ITEMS.getKey(stack.getItem()))
                || WeaponRegistry.getAttributes(stack) != null;
    }
    public static boolean eligible(Player p) {
        return canGuard(p) && attackSelected(p) && !nativeItemCast(p);
    }
    public static int type(ItemStack stack) {
        if (stack.isEmpty()) return FIST;
        if (ISOH.equals(ForgeRegistries.ITEMS.getKey(stack.getItem()))) return DAGGER;
        var attributes = WeaponRegistry.getAttributes(stack);
        return attributes != null && "dagger".equals(attributes.category()) ? DAGGER : SWORD;
    }
    public static int comboSize(int type) { return type == SWORD ? 3 : 2; }
    public static String animation(int type, int index) {
        if (type == FIST) return "bettercombat:one_handed_punch";
        return switch (index) {
            case 1 -> "bettercombat:one_handed_slash_horizontal_left";
            case 2 -> "bettercombat:one_handed_stab";
            default -> "bettercombat:one_handed_slash_horizontal_right";
        };
    }
    public static String sound(int type) { return type == FIST ? "fist_punch" : "sword_slash"; }
    public static float pitch(int type, int index) { return type == SWORD && index == 2 ? 1.2F : 1F; }
    public static int duration(Player p, int type) {
        float minimum = type == FIST ? 12F : type == DAGGER ? 14F : 16F;
        float duration = BetterCombat.config == null
                ? minimum
                : PlayerAttackHelper.getAttackCooldownTicksCapped(p);
        if (!Float.isFinite(duration)) duration = minimum;
        float speedMultiplier = type == SWORD ? 1.5F : 1.0F;
        return CombatTraits.scaleDuration(
                p, Math.max(minimum, duration) / speedMultiplier);
    }
    public static float upswing() {
        return BetterCombat.config == null ? 0.25F : 0.5F * BetterCombat.config.getUpswingMultiplier();
    }
}
