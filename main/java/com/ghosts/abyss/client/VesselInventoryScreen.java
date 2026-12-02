package com.ghosts.abyss.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import org.lwjgl.glfw.GLFW;

/** The vanilla survival inventory layout, with all item interactions disabled. */
public final class VesselInventoryScreen extends InventoryScreen {
    public VesselInventoryScreen(Player player) {
        super(player);
    }

    @Override public void containerTick() {
        if (!VesselRenderContext.isViewing()) {
            onClose();
            return;
        }
        super.containerTick();
    }

    // Use the established render-only player projection so the vanilla preview
    // can draw the owner's full skin instead of a spectator head.
    @Override protected void renderBg(GuiGraphics graphics, float partialTick,
                                      int mouseX, int mouseY) {
        VesselRenderContext.beginHand();
        try {
            super.renderBg(graphics, partialTick, mouseX, mouseY);
        } finally {
            VesselRenderContext.endHand();
        }
    }

    @Override public void onClose() {
        // We only opened a local view of the existing player inventory menu.
        // Do not send a container-close packet for that view.
        if (minecraft != null) minecraft.setScreen(null);
    }

    @Override public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (minecraft != null) {
            if (keyCode == GLFW.GLFW_KEY_ESCAPE
                    || minecraft.options.keyInventory.matches(keyCode, scanCode)) {
                onClose();
                return true;
            }
            if (minecraft.options.keyTogglePerspective.matches(keyCode, scanCode)) {
                VesselCameraEvents.cyclePerspective();
                return true;
            }
        }
        // Do not call container key handling: number keys, drop, swap, etc.
        return true;
    }

    @Override protected void slotClicked(Slot slot, int slotId, int button, ClickType type) {
        // Never invoke vanilla slot operations or send inventory click packets.
    }

    // Keep vanilla rendering/hover tooltips but prevent all GUI actions,
    // including recipe-book auto-crafting, drag, shift-click and double-click.
    @Override public boolean mouseClicked(double x, double y, int button) { return true; }
    @Override public boolean mouseReleased(double x, double y, int button) { return true; }
    @Override public boolean mouseDragged(double x, double y, int button, double dx, double dy) { return true; }
    @Override public boolean mouseScrolled(double x, double y, double delta) { return true; }
    @Override public boolean charTyped(char character, int modifiers) { return true; }
    @Override public boolean keyReleased(int keyCode, int scanCode, int modifiers) { return true; }
}
