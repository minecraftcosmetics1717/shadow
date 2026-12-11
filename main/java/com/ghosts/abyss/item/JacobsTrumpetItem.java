package com.ghosts.abyss.item;

import com.ghosts.abyss.angel.JacobsTrumpet;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraftforge.client.extensions.common.IClientItemExtensions;
import java.util.function.Consumer;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;

/** Temporary, owner-bound technique item, not a craftable permanent weapon. */
public final class JacobsTrumpetItem extends Item {
    public JacobsTrumpetItem() { super(new Properties().stacksTo(1)); }
    @Override public Component getName(ItemStack stack) { return Component.literal("Jacob's Trumpet"); }
    @Override public UseAnim getUseAnimation(ItemStack stack) { return UseAnim.TOOT_HORN; }
    @Override public int getUseDuration(ItemStack stack) { return 72000; }
    @Override public void initializeClient(Consumer<IClientItemExtensions> consumer) {
        consumer.accept(new IClientItemExtensions() {
            @Override public HumanoidModel.ArmPose getArmPose(LivingEntity living, InteractionHand hand, ItemStack stack) {
                if (living.isUsingItem() && living.getUsedItemHand() == hand
                        && living.getUseItem().is(JacobsTrumpetItem.this)) {
                    return HumanoidModel.ArmPose.TOOT_HORN;
                }
                return null; // Normal held-item pose while idle.
            }

            @Override public boolean applyForgeHandTransform(PoseStack pose, LocalPlayer player,
                    HumanoidArm arm, ItemStack stack, float partialTick, float equipProcess, float swingProcess) {
                if (!player.isUsingItem() || !player.getUseItem().is(JacobsTrumpetItem.this)) return false;
                HumanoidArm usingArm = player.getUsedItemHand() == InteractionHand.MAIN_HAND
                        ? player.getMainArm() : player.getMainArm().getOpposite();
                if (arm != usingArm) return false;
                // Raise the flat handheld model inward toward the mouth in first person.
                // The normal model transform still applies after this Forge hook.
                float side = arm == HumanoidArm.RIGHT ? 1F : -1F;
                float progress = Math.min(1F, Math.max(0F, (player.getTicksUsingItem() + partialTick) / 5F));
                pose.translate(side * (.56F - .26F * progress), -.52F + .30F * progress - .6F * equipProcess, -.72F + .11F * progress);
                pose.mulPose(Axis.YP.rotationDegrees(side * (45F - 15F * progress)));
                pose.mulPose(Axis.XP.rotationDegrees(-25F * progress));
                pose.mulPose(Axis.ZP.rotationDegrees(side * -12F * progress));
                return true;
            }
        });
    }

    @Override public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player instanceof ServerPlayer p && !JacobsTrumpet.begin(p, stack)) return InteractionResultHolder.fail(stack);
        player.startUsingItem(hand);
        return InteractionResultHolder.consume(stack);
    }
    @Override public void releaseUsing(ItemStack stack, Level level, LivingEntity living, int remaining) {
        if (living instanceof ServerPlayer p) JacobsTrumpet.release(p, stack);
    }
    @Override public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity living) {
        if (living instanceof ServerPlayer p) JacobsTrumpet.release(p, stack);
        return ItemStack.EMPTY;
    }
    @Override public void inventoryTick(ItemStack stack, Level level, Entity entity, int slot, boolean selected) {
        super.inventoryTick(stack, level, entity, slot, selected);
        if (!level.isClientSide && (!(entity instanceof ServerPlayer p) || !JacobsTrumpet.valid(p, stack))) stack.setCount(0);
    }
    @Override public boolean onEntityItemUpdate(ItemStack stack, ItemEntity entity) {
        if (!entity.level().isClientSide) { entity.discard(); return true; }
        return false;
    }
}
