package com.ghosts.abyss.item;

import com.ghosts.abyss.blood.BloodReserveManager;
import com.ghosts.abyss.entity.ThrownBloodBagEntity;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

public final class BloodBagItem extends Item {
    public BloodBagItem() { super(new Item.Properties().stacksTo(16)); }
    @Override public Component getName(ItemStack stack) { return Component.literal("Blood Bag"); }
    @Override public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player instanceof ServerPlayer p) {
            var d = p.getPersistentData();
            if (d.hasUUID(BloodReserveManager.BAG_ID)) {
                for (var world : p.server.getAllLevels()) {
                    if (world.getEntity(d.getUUID(BloodReserveManager.BAG_ID)) instanceof ThrownBloodBagEntity b && b.isAlive()) return InteractionResultHolder.fail(stack);
                }
            }
            var bag = new ThrownBloodBagEntity(p);
            if (!p.serverLevel().addFreshEntity(bag)) return InteractionResultHolder.fail(stack);
            d.putUUID(BloodReserveManager.BAG_ID, bag.getUUID());
            if (!p.isCreative()) stack.shrink(1);
            p.getCooldowns().addCooldown(this, 5);
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
    }
}
