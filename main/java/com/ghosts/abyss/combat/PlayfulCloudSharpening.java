package com.ghosts.abyss.combat;

import net.mcreator.jujutsucraft.init.JujutsucraftModMobEffects;
import net.mcreator.jujutsucraft.network.JujutsucraftModVariables;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;

/** Own Playful Cloud's use interaction before either addon's Item.use hook.
 * No native item cooldown, use duration, or sharpening skill is started. */
@Mod.EventBusSubscriber(modid = "abyss", bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class PlayfulCloudSharpening {
    private static final ResourceLocation NORMAL = new ResourceLocation("jujutsucraft", "playful_cloud");
    private static final ResourceLocation SHARPENED = new ResourceLocation("jujutsucraftv", "sharpened_playful_cloud");
    private static final ResourceLocation GRIND = new ResourceLocation("jujutsucraftv", "grind_metal");
    private PlayfulCloudSharpening() {}

    public static boolean isNormal(ItemStack stack) {
        return !stack.isEmpty() && NORMAL.equals(ForgeRegistries.ITEMS.getKey(stack.getItem()));
    }

    /** Same full-HR test as CombatTraits, not current CE or a mere lack of a CT. */
    public static boolean fullyRestricted(Player player) {
        var effect = player.getEffect(JujutsucraftModMobEffects.PHYSICAL_GIFTED_EFFECT.get());
        return effect != null && effect.getAmplifier() >= 4
                && player.getCapability(JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY)
                .map(v -> v.PlayerCurseTechnique != 0D && v.PlayerCursePowerFormer == 0D)
                .orElse(false);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onUse(PlayerInteractEvent.RightClickItem event) {
        Player player = event.getEntity();
        if (player.isSpectator() || !isNormal(event.getItemStack())) return;
        event.setCanceled(true);
        // Consume the use without a vanilla hand swing or an offhand fallback.
        event.setCancellationResult(InteractionResult.CONSUME);
        if (player instanceof ServerPlayer serverPlayer && player.isShiftKeyDown()) {
            sharpen(serverPlayer, event.getHand());
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onUseBlock(PlayerInteractEvent.RightClickBlock event) {
        Player player = event.getEntity();
        if (player.isSpectator() || !isNormal(event.getItemStack())) return;
        // Normal clicks may still open doors/chests; only item use is denied.
        event.setUseItem(Event.Result.DENY);
        if (!player.isShiftKeyDown()) return;
        // A crouch click on a block must behave exactly like a crouch click in air.
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.CONSUME);
        if (player instanceof ServerPlayer serverPlayer) sharpen(serverPlayer, event.getHand());
    }

    private static void sharpen(ServerPlayer player, InteractionHand hand) {
        ItemStack original = player.getItemInHand(hand);
        if (!isNormal(original) || original.getCount() != 1 || !player.isAlive()) return;
        if (!fullyRestricted(player)) {
            player.displayClientMessage(Component.literal(""), true);
            return;
        }
        Item resultItem = ForgeRegistries.ITEMS.getValue(SHARPENED);
        if (resultItem == null || !SHARPENED.equals(ForgeRegistries.ITEMS.getKey(resultItem))) {
            player.displayClientMessage(Component.literal(""), true);
            return;
        }

        // Replace exactly the held stack, never search or remove from inventory.
        ItemStack result = new ItemStack(resultItem);
        CompoundTag originalTag = original.getTag();
        if (originalTag != null) {
            CompoundTag tag = originalTag.copy();
            // Preserve actual item data, but not old renderer identity or transient
            // animation/cooldown state from JC, JC-S, or JV.
            for (String key : new String[]{"GeckoLibID", "geckoAnim", "geckoAnimRequest",
                    "geckoBaseAnim", "geckoSwingEnd", "geckoTexture", "COOLDOWN_TICKS"}) {
                tag.remove(key);
            }
            result.setTag(tag);
        }
        if (result.isDamageableItem()) {
            result.setDamageValue(Math.min(original.getDamageValue(), Math.max(0, result.getMaxDamage() - 1)));
        }
        player.setItemInHand(hand, result);
        player.getCooldowns().removeCooldown(original.getItem());
        player.getInventory().setChanged();
        player.containerMenu.broadcastChanges();
        SoundEvent sound = ForgeRegistries.SOUND_EVENTS.getValue(GRIND);
        if (sound == null || !GRIND.equals(ForgeRegistries.SOUND_EVENTS.getKey(sound))) sound = SoundEvents.GRINDSTONE_USE;
        player.serverLevel().playSound(null, player.getX(), player.getY(), player.getZ(),
                sound, SoundSource.PLAYERS, 1F, 1.2F);
    }
}
