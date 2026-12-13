package com.ghosts.abyss.combat;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.nbt.CompoundTag;
import java.util.Objects;
import net.minecraft.world.item.ItemStack;
import software.bernie.geckolib.animatable.GeoItem;

/** Reuse JC's existing per-stack GeckoLib controller and synced model animations. */
public final class CombatGeoWeapons {
    public static final String CONTROLLER = "popup_controller";
    public static final double NATIVE_SWING_TICKS = 10D;
    private CombatGeoWeapons() {}

    static void prepare(ServerPlayer player) {
        ItemStack stack = player.getMainHandItem();
        if (!CombatProfiles.geoSpecial(CombatProfiles.type(stack))
                || !(stack.getItem() instanceof GeoItem)) return;
        if (GeoItem.getId(stack) == Long.MAX_VALUE) {
            GeoItem.getOrAssignId(stack, player.serverLevel());
            // Ensure the owner gets the allocated item id before animation playback.
            player.containerMenu.broadcastChanges();
        }
    }

    /** JV updates only these transient animation tags during inventoryTick.
     * Keep real equipment/NBT changes meaningful for combat cancellation. */
    static boolean sameLoadout(ItemStack before, ItemStack now) {
        if (ItemStack.isSameItemSameTags(before, now)) return true;
        if (!before.is(now.getItem()) || CombatProfiles.type(now) != CombatProfiles.SHARPENED_PLAYFUL_CLOUD)
            return false;
        return Objects.equals(combatTag(before), combatTag(now));
    }
    private static CompoundTag combatTag(ItemStack stack) {
        CompoundTag tag = stack.getTag();
        if (tag == null) return null;
        tag = tag.copy();
        tag.remove("geckoBaseAnim");
        tag.remove("geckoSwingEnd");
        return tag.isEmpty() ? null : tag;
    }

    /** JV's main controller stops idle/sprint for this exact per-stack window.
     * Set it before sending the visual/Gecko trigger, not via a native random swing. */
    static void beginWindow(ServerPlayer player, int type, int ticks) {
        if (type != CombatProfiles.SHARPENED_PLAYFUL_CLOUD) return;
        ItemStack stack = player.getMainHandItem();
        if (CombatProfiles.type(stack) != type) return;
        stack.getOrCreateTag().putLong("geckoSwingEnd", player.level().getGameTime() + ticks);
        player.containerMenu.broadcastChanges();
    }
    static void endWindow(ServerPlayer player, int type) {
        if (type != CombatProfiles.SHARPENED_PLAYFUL_CLOUD) return;
        ItemStack stack = player.getMainHandItem();
        if (CombatProfiles.type(stack) != type || stack.getTag() == null) return;
        stack.getTag().remove("geckoSwingEnd");
        player.containerMenu.broadcastChanges();
    }

    static void trigger(ServerPlayer player, int type, int index) {
        if (!CombatProfiles.geoSpecial(type)) return;
        ItemStack stack = player.getMainHandItem();
        if (!(stack.getItem() instanceof GeoItem item)) return;
        long id = GeoItem.getOrAssignId(stack, player.serverLevel());
        String name = (type == CombatProfiles.PLAYFUL_CLOUD
                || type == CombatProfiles.SHARPENED_PLAYFUL_CLOUD) && index == 1 ? "swing2" : "swing";
        item.triggerAnim(player, id, CONTROLLER, name);
    }
}
