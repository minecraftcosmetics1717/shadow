package com.ghosts.abyss.item;

import com.ghosts.abyss.client.combat.chain.ChainHeldRenderer;
import com.ghosts.abyss.combat.chain.ChainController;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.minecraftforge.client.extensions.common.IClientItemExtensions;
import java.util.function.Consumer;

/** Abyss owns the item and gameplay; JV supplies the optional held appearance. */
public final class ChainVisualItem extends Item {
    private final boolean combined;

    public ChainVisualItem(boolean combined) {
        super(new Item.Properties().stacksTo(1).rarity(Rarity.EPIC));
        this.combined = combined;
    }

    private static final String PARTS = "abyss_chain_parts";
    private static final ResourceLocation SPEAR = new ResourceLocation("jujutsucraft", "inverted_spear_of_heaven");
    private static final ResourceLocation CHAIN = new ResourceLocation("abyss", ChainController.CHAIN_ID);
    private static final ResourceLocation COMBINED = new ResourceLocation("abyss", ChainController.COMBINED_ID);

    private static boolean is(ItemStack stack, ResourceLocation id) {
        return !stack.isEmpty() && id.equals(ForgeRegistries.ITEMS.getKey(stack.getItem()));
    }
    private static ItemStack create(ResourceLocation id) {
        Item item = ForgeRegistries.ITEMS.getValue(id);
        return item == null ? ItemStack.EMPTY : new ItemStack(item);
    }

    /** Both original stacks (including damage, enchantments, names and custom NBT)
     * are stored in the combined stack. The transaction never creates spare copies. */
    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack held = player.getItemInHand(hand);
        if (!player.isShiftKeyDown()) return InteractionResultHolder.pass(held);
        InteractionHand otherHand = hand == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
        ItemStack other = player.getItemInHand(otherHand);
        if (held.getCount() != 1) return InteractionResultHolder.pass(held);
        if (combined) {
            if (!other.isEmpty()) return InteractionResultHolder.pass(held);
            if (!level.isClientSide) {
                CompoundTag tag = held.getTag();
                ItemStack chain, spear;
                if (tag != null && tag.contains(PARTS, Tag.TAG_COMPOUND)) {
                    CompoundTag parts = tag.getCompound(PARTS);
                    chain = ItemStack.of(parts.getCompound("chain"));
                    spear = ItemStack.of(parts.getCompound("spear"));
                } else {
                    // A directly spawned combined item represents one of each component.
                    chain = create(CHAIN);
                    spear = create(SPEAR);
                }
                if (!is(chain, CHAIN) || !is(spear, SPEAR) || chain.getCount() != 1 || spear.getCount() != 1)
                    return InteractionResultHolder.fail(held);
                if (player instanceof ServerPlayer serverPlayer) ChainController.cancel(serverPlayer);
                player.setItemInHand(InteractionHand.MAIN_HAND, chain);
                player.setItemInHand(InteractionHand.OFF_HAND, spear);
                finishChange(level, player);
            }
            return InteractionResultHolder.sidedSuccess(player.getItemInHand(hand), level.isClientSide);
        }
        if (!is(other, SPEAR) || other.getCount() != 1) return InteractionResultHolder.pass(held);
        if (!level.isClientSide) {
            ItemStack result = create(COMBINED);
            if (result.isEmpty()) return InteractionResultHolder.fail(held);
            CompoundTag parts = new CompoundTag();
            parts.put("chain", held.save(new CompoundTag()));
            parts.put("spear", other.save(new CompoundTag()));
            result.getOrCreateTag().put(PARTS, parts);
            if (player instanceof ServerPlayer serverPlayer) ChainController.cancel(serverPlayer);
            player.setItemInHand(InteractionHand.MAIN_HAND, result);
            player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
            finishChange(level, player);
        }
        return InteractionResultHolder.sidedSuccess(player.getItemInHand(hand), level.isClientSide);
    }

    private static void finishChange(Level level, Player player) {
        player.getInventory().setChanged();
        player.getCooldowns().addCooldown(ForgeRegistries.ITEMS.getValue(CHAIN), 10);
        player.getCooldowns().addCooldown(ForgeRegistries.ITEMS.getValue(COMBINED), 10);
        level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.CHAIN_PLACE,
                SoundSource.PLAYERS, .9F, 1.1F);
    }

    @Override
    public void initializeClient(Consumer<IClientItemExtensions> consumer) {
        consumer.accept(new IClientItemExtensions() {
            private ChainHeldRenderer renderer;
            @Override public BlockEntityWithoutLevelRenderer getCustomRenderer() {
                if (renderer == null) renderer = new ChainHeldRenderer(combined);
                return renderer;
            }
        });
    }
}
