package com.ghosts.abyss.item;

import com.ghosts.abyss.yuta.CopyLoot;
import com.ghosts.abyss.client.renderer.CopyRemnantRenderer;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraftforge.client.extensions.common.IClientItemExtensions;
import java.util.function.Consumer;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/** Two stylized, owner-bound technique tokens, never usable as ordinary loot. */
public final class CopyRemnantItem extends Item {
    private final String kind;
    public CopyRemnantItem(String kind) { super(new Properties().stacksTo(1)); this.kind=kind; }
    @Override public void initializeClient(Consumer<IClientItemExtensions> consumer) {
        consumer.accept(new IClientItemExtensions() {
            @Override public BlockEntityWithoutLevelRenderer getCustomRenderer() {
                return CopyRemnantRenderer.get();
            }
        });
    }
    @Override public Component getName(ItemStack stack) {
        String name=stack.hasTag()?stack.getTag().getString(CopyLoot.SOURCE):"";
        return Component.literal(name.isBlank()?"Cursed " + kind:name+"'s "+kind);
    }
    @Override public void inventoryTick(ItemStack stack, Level level, Entity entity, int slot, boolean selected) {
        if (!level.isClientSide && (!(entity instanceof ServerPlayer p)||!CopyLoot.owned(p,stack))) stack.setCount(0);
    }
    @Override public boolean onEntityItemUpdate(ItemStack stack, ItemEntity entity) {
        if (!entity.level().isClientSide && !entity.getPersistentData().getBoolean(CopyLoot.NATURAL_DROP)) {
            entity.discard(); return true;
        }
        return false;
    }
}
