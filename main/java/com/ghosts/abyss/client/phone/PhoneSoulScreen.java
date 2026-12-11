package com.ghosts.abyss.client.phone;

import com.ghosts.abyss.client.ClientEvents;
import com.ghosts.abyss.network.ModNetwork;
import com.ghosts.abyss.network.PacketSpendSoulAwarenessPoint;
import com.ghosts.abyss.network.PacketToggleMinimap;
import com.ghosts.abyss.soul.SoulAwareness;
import com.ghosts.abyss.soul.SoulAwarenessPoints;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.player.Player;

public class PhoneSoulScreen extends Screen {
    private static final ResourceLocation PHONE_BG = new ResourceLocation("abyss", "textures/gui/phone/phone_bg.png");
    private static final ResourceLocation ICON_MESSAGES = new ResourceLocation("abyss", "textures/gui/phone/icon_messages.png");
    private static final ResourceLocation ICON_MAP = new ResourceLocation("abyss", "textures/gui/phone/icon_map.png");
    private static final ResourceLocation ICON_TELEPORT = new ResourceLocation("abyss", "textures/gui/phone/icon_teleport.png");
    private static final int PHONE_W = 140, PHONE_H = 240;
    private static final int DOCK_ICON_SIZE = 24, DOCK_GAP = 8;
    private static final int COL_TITLE = 0xFFE6EDF3;
    private static final int COL_PURPLE = 0xFFAA00FF;
    private static final int COL_PURPLE_HOVER = 0xFFCC66FF;
    private static final int COL_DARK_PURPLE = 0xFF39005C;
    private static final int COL_CARD_BG = 0xFF030003;
    private static final int COL_DISABLED = 0xFF30363D;
    private static final int COL_DISABLED_TEXT = 0xFFAAAAAA;
    private static final int COL_INNATE = 0xFFD3A2FF;
    private int left, top, buttonX, buttonY, buttonW, buttonH;
    private boolean canUpgrade;

    public PhoneSoulScreen() { super(Component.literal("Soul Awareness")); }

    @Override protected void init() {
        left = (width - PHONE_W) / 2;
        top = (height - PHONE_H) / 2;
        canUpgrade = false;
    }

    @Override public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        renderBackground(g);
        g.blit(PHONE_BG, left, top, 0, 0, PHONE_W, PHONE_H, PHONE_W, PHONE_H);
        PhoneMessageUi.signal(g, left, top);
        g.drawString(font, getInGameTimeString(), left + 8, top + 10, COL_TITLE, false);
        int cx = left + PHONE_W / 2;
        g.drawCenteredString(font, "Soul Awareness", cx, top + 28, COL_TITLE);
        Player player = Minecraft.getInstance().player;
        int earned = player == null ? 0 : SoulAwareness.getEarned(player);
        int innate = player == null ? 0 : SoulAwareness.getInnateBonus(player);
        int effective = Math.min(SoulAwareness.MAX, earned + innate);
        int points = player == null ? 0 : Math.max(0, player.getPersistentData().getInt(SoulAwarenessPoints.KEY_AVAILABLE));
        g.drawCenteredString(font, "Soul Points: " + points, cx, top + 48, COL_PURPLE);

        int cardX = left + 6, cardY = top + 62, cardW = PHONE_W - 12, cardH = 133;
        g.fill(cardX, cardY, cardX + cardW, cardY + cardH, COL_CARD_BG);
        g.fill(cardX, cardY, cardX + cardW, cardY + 1, COL_PURPLE);
        g.fill(cardX, cardY + cardH - 1, cardX + cardW, cardY + cardH, COL_PURPLE);
        g.fill(cardX, cardY, cardX + 1, cardY + cardH, COL_PURPLE);
        g.fill(cardX + cardW - 1, cardY, cardX + cardW, cardY + cardH, COL_PURPLE);
        g.drawCenteredString(font, "Soul Awareness", cx, cardY + 8, COL_PURPLE);

        float scale = 0.67f;
        var pose = g.pose();
        pose.pushPose();
        pose.scale(scale, scale, 1f);
        int descY = (int) ((cardY + 23) / scale);
        for (FormattedCharSequence line : font.split(Component.literal(
                "Understanding the soul strengthens your soul attacks and defense."), (int) ((cardW - 14) / scale))) {
            g.drawCenteredString(font, line, (int) (cx / scale), descY, COL_TITLE);
            descY += 12;
        }
        pose.popPose();

        g.drawCenteredString(font, "Earned: " + earned + "/50", cx, cardY + 52, COL_TITLE);
        int barX = cardX + 13, barY = cardY + 64, barW = cardW - 26;
        g.fill(barX, barY, barX + barW, barY + 8, COL_DARK_PURPLE);
        int earnedWidth = barW * earned / SoulAwareness.MAX;
        int effectiveWidth = barW * effective / SoulAwareness.MAX;
        if (earnedWidth > 0) g.fill(barX, barY, barX + earnedWidth, barY + 8, COL_PURPLE);
        if (effectiveWidth > earnedWidth) g.fill(barX + earnedWidth, barY, barX + effectiveWidth, barY + 8, COL_INNATE);
        g.drawCenteredString(font, "Innate: +" + innate, cx, cardY + 77, COL_INNATE);
        g.drawCenteredString(font, "Effective: " + effective + "/50", cx, cardY + 90, COL_TITLE);

        buttonW = 96; buttonH = 14; buttonX = cx - buttonW / 2; buttonY = cardY + 111;
        canUpgrade = player != null && points > 0 && earned < SoulAwareness.MAX;
        boolean hovered = isInside(mouseX, mouseY, buttonX, buttonY, buttonW, buttonH);
        g.fill(buttonX, buttonY, buttonX + buttonW, buttonY + buttonH,
                !canUpgrade ? COL_DISABLED : (hovered ? COL_PURPLE_HOVER : COL_PURPLE));
        g.drawCenteredString(font, earned >= SoulAwareness.MAX ? "Maxed" : "Upgrade", cx, buttonY + 3,
                canUpgrade ? COL_TITLE : COL_DISABLED_TEXT);
        renderDock(g, mouseX, mouseY);
    }

    private void renderDock(GuiGraphics g, int mouseX, int mouseY) {
        int dockY = top + PHONE_H - 31;
        int x = left + (PHONE_W - (3 * DOCK_ICON_SIZE + 2 * DOCK_GAP)) / 2;
        drawDockIcon(g, ICON_MESSAGES, x, dockY, mouseX, mouseY);
        drawDockIcon(g, ICON_MAP, x + DOCK_ICON_SIZE + DOCK_GAP, dockY, mouseX, mouseY);
        drawDockIcon(g, ICON_TELEPORT, x + 2 * (DOCK_ICON_SIZE + DOCK_GAP), dockY, mouseX, mouseY);
    }

    private void drawDockIcon(GuiGraphics g, ResourceLocation texture, int x, int y, int mouseX, int mouseY) {
        if (isInside(mouseX, mouseY, x, y, DOCK_ICON_SIZE, DOCK_ICON_SIZE)) {
            g.fill(x - 2, y - 2, x + DOCK_ICON_SIZE + 2, y + DOCK_ICON_SIZE + 2, 0x44FFFFFF);
        }
        g.blit(texture, x, y, 0, 0, DOCK_ICON_SIZE, DOCK_ICON_SIZE, DOCK_ICON_SIZE, DOCK_ICON_SIZE);
    }

    @Override public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button != 0) return super.mouseClicked(mouseX, mouseY, button);
        if (canUpgrade && isInside(mouseX, mouseY, buttonX, buttonY, buttonW, buttonH)) {
            ModNetwork.CHANNEL.sendToServer(new PacketSpendSoulAwarenessPoint());
            return true;
        }
        int dockY = top + PHONE_H - 31;
        int x = left + (PHONE_W - (3 * DOCK_ICON_SIZE + 2 * DOCK_GAP)) / 2;
        if (isInside(mouseX, mouseY, x, dockY, DOCK_ICON_SIZE, DOCK_ICON_SIZE)) {
            Minecraft.getInstance().setScreen(new PhoneMessagesScreen());
            return true;
        }
        if (isInside(mouseX, mouseY, x + DOCK_ICON_SIZE + DOCK_GAP, dockY, DOCK_ICON_SIZE, DOCK_ICON_SIZE)) {
            var player = Minecraft.getInstance().player;
            if (player == null || !player.getPersistentData().getBoolean("minimap_unlocked")) {
                Minecraft.getInstance().setScreen(new PhoneMapScreen());
            } else ModNetwork.CHANNEL.sendToServer(new PacketToggleMinimap());
            return true;
        }
        if (isInside(mouseX, mouseY, x + 2 * (DOCK_ICON_SIZE + DOCK_GAP), dockY, DOCK_ICON_SIZE, DOCK_ICON_SIZE)) {
            Minecraft.getInstance().setScreen(new PhoneTeleportScreen());
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == 256 || keyCode == 69 || ClientEvents.OPEN_PHONE.matches(keyCode, scanCode)) {
            Minecraft.getInstance().setScreen(new PhoneScreen());
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }
    private boolean isInside(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }
    private String getInGameTimeString() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return "00:00";
        long dayTime = mc.level.getDayTime() % 24000L;
        int totalMinutes = (int) (dayTime * 1440L / 24000L);
        return String.format("%02d:%02d", (totalMinutes / 60 + 6) % 24, totalMinutes % 60);
    }
    @Override public boolean isPauseScreen() { return false; }
}
