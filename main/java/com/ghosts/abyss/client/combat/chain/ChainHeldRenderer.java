package com.ghosts.abyss.client.combat.chain;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.registries.ForgeRegistries;

/** Render the actual installed JV item visually, without giving it to the player
 * or running its item abilities. The display transforms come from JV's model. */
public final class ChainHeldRenderer extends BlockEntityWithoutLevelRenderer {
    private static final ResourceLocation CHAIN = new ResourceLocation("jujutsucraftv", "chain_of_a_thousand_miles");
    private static final ResourceLocation COMBINED = new ResourceLocation("jujutsucraftv", "combined_chain_of_a_thousand_miles_and_inverted_spear_of_heaven");
    private static final ResourceLocation SPEAR = new ResourceLocation("jujutsucraft", "inverted_spear_of_heaven");
    private final boolean combined;
    private ItemStack chainVisual = ItemStack.EMPTY;
    private ItemStack combinedVisual = ItemStack.EMPTY;

    public ChainHeldRenderer(boolean combined) {
        super(Minecraft.getInstance().getBlockEntityRenderDispatcher(), Minecraft.getInstance().getEntityModels());
        this.combined = combined;
    }

    private ItemStack visual(boolean useCombined) {
        ItemStack current = useCombined ? combinedVisual : chainVisual;
        if (!current.isEmpty()) return current;
        Item item = ForgeRegistries.ITEMS.getValue(useCombined ? COMBINED : CHAIN);
        if (item == null || item == Items.AIR) {
            item = useCombined ? ForgeRegistries.ITEMS.getValue(SPEAR) : Items.CHAIN;
            if (item == null || item == Items.AIR) item = useCombined ? Items.IRON_SWORD : Items.CHAIN;
        }
        current = new ItemStack(item);
        if (useCombined) combinedVisual = current; else chainVisual = current;
        return current;
    }

    @Override
    public void renderByItem(ItemStack stack, ItemDisplayContext context, PoseStack pose,
                             MultiBufferSource buffers, int light, int overlay) {
        boolean inHand = switch (context) {
            case FIRST_PERSON_LEFT_HAND, FIRST_PERSON_RIGHT_HAND, THIRD_PERSON_LEFT_HAND, THIRD_PERSON_RIGHT_HAND -> true;
            default -> false;
        };
        // The spear is at the world-chain tip during deployment, not also in the hand.
        boolean showCombined = combined && !(inHand && ChainVisuals.isDeployed(stack));
        Minecraft mc = Minecraft.getInstance();
        pose.pushPose();
        try {
            // Undo ItemRenderer's centering for our identity builtin/entity model.
            // The delegated render applies the native item's own transforms/centering.
            pose.translate(.5D, .5D, .5D);
            mc.getItemRenderer().renderStatic(visual(showCombined), context, light, overlay,
                    pose, buffers, mc.level, 0);
        } finally {
            pose.popPose();
        }
    }
}
