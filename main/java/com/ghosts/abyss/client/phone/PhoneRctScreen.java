package com.ghosts.abyss.client.phone;

import com.ghosts.abyss.AbyssGamerules;
import com.ghosts.abyss.rct.AutomaticRct;
import com.ghosts.abyss.rct.RctPoints;
import com.ghosts.abyss.network.ModNetwork;
import com.ghosts.abyss.network.PacketPurchaseRctPerk;
import com.ghosts.abyss.network.PacketPurchaseRctPerk.Perk;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;

import java.util.ArrayList;
import java.util.List;

public class PhoneRctScreen extends Screen {
    private static final ResourceLocation PHONE_BG = new ResourceLocation("abyss", "textures/gui/phone/phone_bg.png");
    private static final ResourceLocation ICON_MESSAGES = new ResourceLocation("abyss", "textures/gui/phone/icon_messages.png");
    private static final ResourceLocation ICON_MAP = new ResourceLocation("abyss", "textures/gui/phone/icon_map.png");
    private static final ResourceLocation ICON_TELEPORT = new ResourceLocation("abyss", "textures/gui/phone/icon_teleport.png");
    private static final int PHONE_W = 140, PHONE_H = 240, DOCK_ICON_SIZE = 24, DOCK_GAP = 8;
    private static final float PERK_TITLE_SCALE = 0.80f, DESC_SCALE = 0.75f;
    private static final int COL_TITLE = 0xFFE6EDF3, COL_CARD_BG = 0xFF020F05, COL_CARD_BORDER = 0xFF20AA42;
    private static final int COL_HEADER = 0xFF20AA42, COL_LABEL = 0xFFE6EDF3, COL_SUB = 0xFF8B949E;
    private static final int COL_SEG_ON = 0xFF00FF45, COL_SEG_OFF = 0xFF0A2A12;
    private static final int COL_BTN = 0xFF00FF45, COL_BTN_HOVER = 0xFF5CFF7A, COL_BTN_DISABLED = 0xFF30363D;
    private static final int COL_EXP = 0xFF39D65A;
    private int left, top, scrollOffset, contentHeight, contentTop, contentBottom, contentH;
    private final List<Btn> buttons = new ArrayList<>();

    public PhoneRctScreen() { super(Component.literal("Reverse Cursed Technique")); }
    @Override protected void init() {
        left = (width - PHONE_W) / 2;
        top = (height - PHONE_H) / 2;
        contentTop = top + 42; contentBottom = top + PHONE_H - 36;
        contentH = contentBottom - contentTop;
        scrollOffset = 0;
    }
    @Override public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        this.renderBackground(g);
        g.blit(PHONE_BG, left, top, 0, 0, PHONE_W, PHONE_H, PHONE_W, PHONE_H);
        PhoneMessageUi.signal(g, left, top);
        g.drawString(font, getInGameTimeString(), left + 8, top + 10, COL_TITLE, false);
        var pose = g.pose();
        pose.pushPose(); pose.scale(0.85f, 0.85f, 1f);
        g.drawCenteredString(font, "Reverse Cursed Technique", (int)((left + PHONE_W / 2f) / 0.85f), (int)((top + 28) / 0.85f), COL_TITLE);
        pose.popPose();
        buttons.clear();
        if (!AbyssGamerules.isClientReverseCursedTechniqueEnabled()) {
            g.drawCenteredString(font, "Disabled by server", left + PHONE_W / 2, top + 100, COL_SUB);
            renderDock(g, mouseX, mouseY); return;
        }
        scrollOffset = Math.min(scrollOffset, Math.max(0, contentHeight - contentH));
        int exp = RctPoints.getClientExp();
        int efficiency = RctPoints.getClientEfficiencyTier();
        int proficiency = RctPoints.getClientProficiencyTier();
        g.enableScissor(left + 4, contentTop, left + PHONE_W - 4, contentBottom);
        int cx = left + PHONE_W / 2, cy = contentTop + 4 - scrollOffset;
        int cardW = PHONE_W - 20, cardX = left + 10;
        g.drawCenteredString(font, "RCT Experience: " + exp, cx, cy, COL_EXP);
        cy += 14;
        cy = drawPerkCard(g, mouseX, mouseY, cardX, cy, cardW, cx,
                "RCT Efficiency", "Each tier raises the output you are healed", efficiency, 5,
                efficiency < 5 && exp >= 5, efficiency < 5 ? "Upgrade" : "Maxed", Perk.EFFICIENCY);
        cy = drawPerkCard(g, mouseX, mouseY, cardX, cy, cardW, cx,
                "RCT Proficiency", "Delays the fatigue you suffer from after using RCT", proficiency, 4,
                proficiency < 4 && exp >= 5, proficiency < 4 ? "Upgrade" : "Maxed", Perk.PROFICIENCY);
        cy = drawUnlockCard(g, mouseX, mouseY, cardX, cy, cardW, cx,
                "RCT Output", "Complete mastery over RCT, allowing the user to manipulate the flow of their cursed energy",
                exp, RctPoints.isClientOutputUnlocked(), RctPoints.COST_OUTPUT, Perk.OUTPUT, true);
        cy = drawUnlockCard(g, mouseX, mouseY, cardX, cy, cardW, cx,
                "RCT Burnout", "Hold the RCT Burnout key to rapidly recover cursed technique cooldowns at the cost of 30 cursed energy per tick.",
                exp, RctPoints.isClientBurnoutUnlocked(), RctPoints.COST_BURNOUT, Perk.BURNOUT, true);
        if (RctPoints.isClientGojo()) {
            cy = drawUnlockCard(g, mouseX, mouseY, cardX, cy, cardW, cx,
                    "Automatic RCT", "Automatically heal missing HP using cursed energy and maintain Infinity without manual upkeep. Requires RCT Level 2 and Grade 3.",
                    exp, RctPoints.isClientAutomaticRctUnlocked(), AutomaticRct.COST, Perk.AUTOMATIC,
                    RctPoints.clientAutomaticRequirements());
        }
        contentHeight = (cy + scrollOffset) - contentTop + 8;
        g.disableScissor();
        renderDock(g, mouseX, mouseY);
    }
    private int drawDescription(GuiGraphics g, int cx, int y, String title, List<FormattedCharSequence> lines) {
        var pose = g.pose();
        pose.pushPose(); pose.scale(PERK_TITLE_SCALE, PERK_TITLE_SCALE, 1f);
        g.drawCenteredString(font, title, (int)(cx / PERK_TITLE_SCALE), (int)((y + 6) / PERK_TITLE_SCALE), COL_HEADER);
        pose.popPose();
        pose.pushPose(); pose.scale(DESC_SCALE, DESC_SCALE, 1f);
        int scaledY = (int)((y + 18) / DESC_SCALE);
        for (FormattedCharSequence line : lines) {
            g.drawCenteredString(font, line, (int)(cx / DESC_SCALE), scaledY, COL_LABEL);
            scaledY += 10;
        }
        pose.popPose();
        return (int)(scaledY * DESC_SCALE);
    }
    private int drawPerkCard(GuiGraphics g, int mx, int my, int x, int y, int w, int cx,
                             String title, String desc, int tier, int maxTier, boolean canBuy, String btnLabel, Perk perk) {
        List<FormattedCharSequence> lines = font.split(Component.literal(desc), (int)((w - 16) / DESC_SCALE));
        int boxH = 64 + (int)Math.ceil(lines.size() * 10 * DESC_SCALE);
        drawCard(g, x, y, w, boxH);
        int dy = drawDescription(g, cx, y, title, lines);
        g.drawCenteredString(font, tier + "/" + maxTier, cx, dy + 2, COL_SUB);
        drawSegments(g, cx, dy + 12, tier, maxTier);
        drawPurchaseButton(g, mx, my, cx, y + boxH - 18, 80, canBuy, btnLabel, perk, false);
        return y + boxH + 6;
    }
    private int drawUnlockCard(GuiGraphics g, int mx, int my, int x, int y, int w, int cx,
                               String title, String desc, int exp, boolean unlocked, int cost, Perk perk, boolean requirements) {
        List<FormattedCharSequence> lines = font.split(Component.literal(desc), (int)((w - 16) / DESC_SCALE));
        int boxH = 58 + (int)Math.ceil(lines.size() * 10 * DESC_SCALE);
        drawCard(g, x, y, w, boxH);
        drawDescription(g, cx, y, title, lines);
        boolean canUnlock = !unlocked && exp >= cost && requirements;
        String label = unlocked ? "Unlocked" : !requirements ? "Requirements" : "Unlock (" + cost + " exp)";
        drawPurchaseButton(g, mx, my, cx, y + boxH - 18, 90, canUnlock, label, perk, true);
        return y + boxH + 6;
    }
    private void drawPurchaseButton(GuiGraphics g, int mx, int my, int cx, int btnY, int btnW,
                                    boolean canBuy, String label, Perk perk, boolean unlockCard) {
        int btnH = 14, btnX = cx - btnW / 2;
        boolean hover = isInside(mx, my, btnX, btnY, btnW, btnH);
        int col = !canBuy ? COL_BTN_DISABLED : hover ? COL_BTN_HOVER : COL_BTN;
        g.fill(btnX, btnY, btnX + btnW, btnY + btnH, col);
        if (canBuy && hover) drawHoverEdge(g, btnX, btnY, btnW, btnH);
        // All one-time unlock buttons use white labels, including RCT Output and Burnout.
        int textCol = unlockCard || canBuy ? 0xFFFFFFFF : 0xFFAAAAAA;
        g.drawCenteredString(font, label, cx, btnY + 3, textCol);
        if (canBuy && btnY >= contentTop && btnY + btnH <= contentBottom) {
            buttons.add(new Btn(btnX, btnY, btnW, btnH, () ->
                    ModNetwork.CHANNEL.sendToServer(new PacketPurchaseRctPerk(perk))));
        }
    }
    private void drawSegments(GuiGraphics g, int cx, int y, int current, int max) {
        int segW = 12, gap = 3, totalW = max * segW + (max - 1) * gap, startX = cx - totalW / 2;
        for (int i = 0; i < max; i++) {
            int sx = startX + i * (segW + gap);
            g.fill(sx, y, sx + segW, y + 5, i < current ? COL_SEG_ON : COL_SEG_OFF);
        }
    }
    private void drawCard(GuiGraphics g, int x, int y, int w, int h) {
        g.fill(x, y, x + w, y + h, COL_CARD_BG);
        g.fill(x, y, x + w, y + 1, COL_CARD_BORDER);
        g.fill(x, y + h - 1, x + w, y + h, COL_CARD_BORDER);
        g.fill(x, y, x + 1, y + h, COL_CARD_BORDER);
        g.fill(x + w - 1, y, x + w, y + h, COL_CARD_BORDER);
    }
    private void drawHoverEdge(GuiGraphics g, int x, int y, int w, int h) {
        g.fill(x - 1, y - 1, x + w + 1, y, 0x66FFFFFF);
        g.fill(x - 1, y + h, x + w + 1, y + h + 1, 0x66FFFFFF);
        g.fill(x - 1, y, x, y + h, 0x66FFFFFF);
        g.fill(x + w, y, x + w + 1, y + h, 0x66FFFFFF);
    }
    private void renderDock(GuiGraphics g, int mouseX, int mouseY) {
        int dockY = top + PHONE_H - 31, dockTotalW = 3 * DOCK_ICON_SIZE + 2 * DOCK_GAP;
        int dockStartX = left + (PHONE_W - dockTotalW) / 2;
        drawDockIcon(g, ICON_MESSAGES, dockStartX, dockY, mouseX, mouseY);
        drawDockIcon(g, ICON_MAP, dockStartX + DOCK_ICON_SIZE + DOCK_GAP, dockY, mouseX, mouseY);
        drawDockIcon(g, ICON_TELEPORT, dockStartX + 2 * (DOCK_ICON_SIZE + DOCK_GAP), dockY, mouseX, mouseY);
    }
    private void drawDockIcon(GuiGraphics g, ResourceLocation tex, int x, int y, int mx, int my) {
        if (isInside(mx, my, x, y, DOCK_ICON_SIZE, DOCK_ICON_SIZE)) g.fill(x - 2, y - 2, x + DOCK_ICON_SIZE + 2, y + DOCK_ICON_SIZE + 2, 0x44FFFFFF);
        g.blit(tex, x, y, 0, 0, DOCK_ICON_SIZE, DOCK_ICON_SIZE, DOCK_ICON_SIZE, DOCK_ICON_SIZE);
    }
    @Override public boolean mouseScrolled(double mx, double my, double delta) {
        int maxScroll = Math.max(0, contentHeight - contentH);
        if (maxScroll <= 0) return false;
        scrollOffset = (int)Math.max(0, Math.min(maxScroll, scrollOffset - delta * 12));
        return true;
    }
    @Override public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button != 0) return super.mouseClicked(mouseX, mouseY, button);
        for (Btn b : buttons) if (isInside(mouseX, mouseY, b.x, b.y, b.w, b.h)) { b.action.run(); return true; }
        int dockY = top + PHONE_H - 31, dockTotalW = 3 * DOCK_ICON_SIZE + 2 * DOCK_GAP;
        int dockStartX = left + (PHONE_W - dockTotalW) / 2;
        int msgX = dockStartX, mapX = dockStartX + DOCK_ICON_SIZE + DOCK_GAP, tpX = dockStartX + 2 * (DOCK_ICON_SIZE + DOCK_GAP);
        if (isInside(mouseX, mouseY, msgX, dockY, DOCK_ICON_SIZE, DOCK_ICON_SIZE)) {
            Minecraft.getInstance().setScreen(new PhoneMessagesScreen()); return true;
        }
        if (isInside(mouseX, mouseY, mapX, dockY, DOCK_ICON_SIZE, DOCK_ICON_SIZE)) {
            Minecraft.getInstance().setScreen(new PhonePlaceholderScreen("Map", "Quest markers & structures coming soon.")); return true;
        }
        if (isInside(mouseX, mouseY, tpX, dockY, DOCK_ICON_SIZE, DOCK_ICON_SIZE)) {
            Minecraft.getInstance().setScreen(new PhoneTeleportScreen()); return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }
    @Override public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == 256 || keyCode == 69 || com.ghosts.abyss.client.ClientEvents.OPEN_PHONE.matches(keyCode, scanCode)) {
            Minecraft.getInstance().setScreen(new PhoneScreen()); return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }
    private boolean isInside(double mx, double my, int x, int y, int w, int h) { return mx >= x && mx < x + w && my >= y && my < y + h; }
    private String getInGameTimeString() {
        Minecraft mc = Minecraft.getInstance(); if (mc.level == null) return "00:00";
        long dayTime = mc.level.getDayTime() % 24000L;
        int totalMinutes = (int)((dayTime * 60 * 24) / 24000L);
        return String.format("%02d:%02d", (totalMinutes / 60 + 6) % 24, totalMinutes % 60);
    }
    @Override public boolean isPauseScreen() { return false; }
    private record Btn(int x, int y, int w, int h, Runnable action) {}
}
