package com.ghosts.abyss.mixin;

import com.ghosts.abyss.util.InventoryRestrictionHelper;
import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Gui.class)
public abstract class GuiMixin {
    @Shadow @Final private Minecraft minecraft;
    @Shadow private int screenWidth;
    @Shadow private int screenHeight;

    // Use Minecraft's hotbar item path, including the living-entity model context,
    // pickup animation and stack decorations. Forge/other slot hooks still run.
    @Shadow
    private void renderSlot(GuiGraphics graphics, int x, int y, float partialTick,
                            Player player, ItemStack stack, int seed) {
        throw new AssertionError();
    }

    @Unique private static final ResourceLocation abyss$WIDGETS =
            new ResourceLocation("minecraft", "textures/gui/widgets.png");

    @Inject(method = "renderHotbar", at = @At("HEAD"), cancellable = true)
    private void jujutsuslop$customHotbar(float partialTick, GuiGraphics graphics, CallbackInfo ci) {
        Player player = this.minecraft.player;
        if (player == null) return;
        int allowed = Math.min(9, InventoryRestrictionHelper.getAllowedHotbarSlots(player));
        ci.cancel();
        if (allowed <= 0) return;

        int slotWidth = 20;
        int barWidth = allowed * slotWidth;
        int startX = this.screenWidth / 2 - barWidth / 2 + 1;
        int y = this.screenHeight - 22;

        // Submit earlier HUD geometry before drawing the hotbar. Custom item
        // renderers may flush shared buffers during their own rendering.
        graphics.flush();
        abyss$resetItemState();
        try {
            // Keep the background behind the 3D items, like the vanilla hotbar.
            graphics.pose().pushPose();
            try {
                graphics.pose().translate(0.0F, 0.0F, -90.0F);
                graphics.blit(abyss$WIDGETS, startX - 1, y, 0, 0, 1, 22);
                for (int i = 0; i < allowed; i++) {
                    graphics.blit(abyss$WIDGETS, startX + i * slotWidth, y, 1, 0, 20, 22);
                }
                graphics.blit(abyss$WIDGETS, startX + barWidth, y, 181, 0, 1, 22);
                int selected = player.getInventory().selected;
                if (selected >= 0 && selected < allowed) {
                    graphics.blit(abyss$WIDGETS, startX + selected * slotWidth - 1,
                            y - 1, 0, 22, 24, 23);
                }
                graphics.flush();
            } finally {
                graphics.pose().popPose();
            }

            for (int i = 0; i < allowed; i++) {
                ItemStack stack = player.getInventory().getItem(i);
                if (stack.isEmpty()) continue;

                // Isolate each slot so a custom renderer cannot leave queued
                // geometry or changed blend/color/depth state for later slots.
                abyss$resetItemState();
                graphics.pose().pushPose();
                try {
                    renderSlot(graphics, startX + i * slotWidth + 3, y + 3,
                            partialTick, player, stack, i + 1);
                    graphics.flush();
                } finally {
                    graphics.pose().popPose();
                    abyss$resetItemState();
                }
            }
        } finally {
            abyss$resetItemState();
            RenderSystem.disableBlend();
        }
    }

    @Unique
    private static void abyss$resetItemState() {
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(true);
        RenderSystem.depthFunc(515); // GL_LEQUAL: standard GUI depth comparison.
        Lighting.setupFor3DItems();
    }
}
