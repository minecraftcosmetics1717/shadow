package com.ghosts.abyss.client.phone;

import com.ghosts.abyss.AbyssGamerules;
import com.ghosts.abyss.blackflash.BlackFlashPoints;
import com.ghosts.abyss.network.ModNetwork;
import com.ghosts.abyss.network.PacketPurchaseBlackFlashPerk;
import com.ghosts.abyss.network.PacketPurchaseBlackFlashPerk.Perk;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import java.util.ArrayList;
import java.util.List;

public class PhoneBlackFlashScreen extends Screen {
    private static final ResourceLocation PHONE_BG = new ResourceLocation("abyss", "textures/gui/phone/phone_bg.png");
    private static final ResourceLocation ICON_MESSAGES = new ResourceLocation("abyss", "textures/gui/phone/icon_messages.png");
    private static final ResourceLocation ICON_MAP = new ResourceLocation("abyss", "textures/gui/phone/icon_map.png");
    private static final ResourceLocation ICON_TELEPORT = new ResourceLocation("abyss", "textures/gui/phone/icon_teleport.png");
    private static final int PHONE_W = 140, PHONE_H = 240, DOCK_ICON_SIZE = 24, DOCK_GAP = 8;
    private static final float PERK_TITLE_SCALE = .80F, DESC_SCALE = .75F;
    private static final int COL_TITLE = 0xFFE6EDF3, COL_CARD_BG = 0xFF0A0000, COL_CARD_BORDER = 0xFFAA2020;
    private static final int COL_HEADER = 0xFFFF4444, COL_LABEL = 0xFFE6EDF3, COL_SUB = 0xFF8B949E;
    private static final int COL_SEG_ON = 0xFFE63939, COL_SEG_OFF = 0xFF3D1515;
    private static final int COL_BTN = 0xFFAA2020, COL_BTN_HOVER = 0xFFD32F2F, COL_BTN_DISABLED = 0xFF30363D, COL_ORANGE = 0xFFE67E22;
    private int left, top, scrollOffset, contentHeight, contentTop, contentBottom, contentH;
    private final List<Btn> buttons = new ArrayList<>();
    public PhoneBlackFlashScreen() { super(Component.literal("Black Flash")); }
    @Override protected void init() {
        left = (width - PHONE_W) / 2;
        top = (height - PHONE_H) / 2;
        contentTop = top + 42;
        contentBottom = top + PHONE_H - 36;
        contentH = contentBottom - contentTop;
        scrollOffset = 0;
    }
    @Override public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        this.renderBackground(g);
        g.blit(PHONE_BG, left, top, 0, 0, PHONE_W, PHONE_H, PHONE_W, PHONE_H);
        PhoneMessageUi.signal(g, left, top);
        g.drawString(font, getInGameTimeString(), left + 8, top + 10, COL_TITLE, false);
        g.drawCenteredString(font, "Black Flash", left + PHONE_W / 2, top + 28, COL_TITLE);
        buttons.clear();
        if (!AbyssGamerules.isClientBlackFlashEnabled()) {
            g.drawCenteredString(font, "Disabled by server", left + PHONE_W / 2, top + 100, COL_SUB);
            renderDock(g, mouseX, mouseY);
            return;
        }
        int exp = BlackFlashPoints.getClientExp();
        int fatigue = BlackFlashPoints.getClientFatigueTier(), energy = BlackFlashPoints.getClientEnergyTier();
        int brain = BlackFlashPoints.getClientBrainTier(), focus = BlackFlashPoints.getClientFocusTier();
        int composure = BlackFlashPoints.getClientComposureTier();
        g.enableScissor(left + 4, contentTop, left + PHONE_W - 4, contentBottom);
        int cx = left + PHONE_W / 2, cy = contentTop + 4 - scrollOffset, cardW = PHONE_W - 20, cardX = left + 10;
        g.drawCenteredString(font, "BF Exp: " + exp, cx, cy, COL_ORANGE);
        cy += 14;
        cy = drawPerkCard(g, mouseX, mouseY, cardX, cy, cardW, cx, "Fatigue Reduction",
                "Reduce fatigue by 30s per tier on Black Flash.", fatigue, BlackFlashPoints.MAX_FATIGUE_TIER, exp, Perk.FATIGUE);
        cy = drawPerkCard(g, mouseX, mouseY, cardX, cy, cardW, cx, "Cursed Energy",
                "Recover 150 CE per tier on Black Flash.", energy, BlackFlashPoints.MAX_ENERGY_TIER, exp, Perk.ENERGY);
        cy = drawPerkCard(g, mouseX, mouseY, cardX, cy, cardW, cx, "Brain Damage Recovery",
                "Reduce brain damage duration by 15s, 30s or 60s.", brain, BlackFlashPoints.MAX_BRAIN_TIER, exp, Perk.BRAIN);
        cy = drawPerkCard(g, mouseX, mouseY, cardX, cy, cardW, cx, "Heightened Focus",
                "Earn 10% more of your normal Focus gain per tier. Current: +" + focus * 10 + "%.", focus, BlackFlashPoints.MAX_FOCUS_TIER, exp, Perk.FOCUS);
        cy = drawPerkCard(g, mouseX, mouseY, cardX, cy, cardW, cx, "Composure",
                "Lose 5 less Focus per tier on a failed initial attempt. Current loss: " + (50 - composure * 5) + ".", composure, BlackFlashPoints.MAX_COMPOSURE_TIER, exp, Perk.COMPOSURE);
        contentHeight = (cy + scrollOffset) - contentTop + 8;
        scrollOffset = Math.min(scrollOffset, Math.max(0, contentHeight - contentH));
        g.disableScissor();
        renderDock(g, mouseX, mouseY);
    }
    private int drawPerkCard(GuiGraphics g, int mx, int my, int x, int y, int w, int cx,
                             String title, String desc, int tier, int maxTier, int exp, Perk perk) {
        boolean canBuy = tier < maxTier && exp >= BlackFlashPoints.TIER_COST;
        String btnLabel = tier >= maxTier ? "Maxed" : "Upgrade (5 exp)";
        List<FormattedCharSequence> lines = font.split(Component.literal(desc), (int)((w - 16) / DESC_SCALE));
        int boxH = 64 + (int)Math.ceil(lines.size() * 10 * DESC_SCALE);
        drawCard(g, x, y, w, boxH);
        var pose = g.pose();
        pose.pushPose(); pose.scale(PERK_TITLE_SCALE, PERK_TITLE_SCALE, 1F);
        g.drawCenteredString(font, title, (int)(cx / PERK_TITLE_SCALE), (int)((y + 6) / PERK_TITLE_SCALE), COL_HEADER);
        pose.popPose();
        pose.pushPose(); pose.scale(DESC_SCALE, DESC_SCALE, 1F);
        int scaledY = (int)((y + 18) / DESC_SCALE);
        for (FormattedCharSequence line : lines) {
            g.drawCenteredString(font, line, (int)(cx / DESC_SCALE), scaledY, COL_LABEL);
            scaledY += 10;
        }
        pose.popPose();
        int dy = (int)(scaledY * DESC_SCALE);
        g.drawCenteredString(font, tier + "/" + maxTier, cx, dy + 2, COL_SUB);
        drawSegments(g, cx, dy + 12, tier, maxTier);
        int btnW = 90, btnH = 14, btnX = cx - btnW / 2, btnY = y + boxH - 18;
        boolean visible = btnY >= contentTop && btnY + btnH <= contentBottom;
        boolean hover = visible && isInside(mx, my, btnX, btnY, btnW, btnH);
        g.fill(btnX, btnY, btnX + btnW, btnY + btnH, !canBuy ? COL_BTN_DISABLED : hover ? COL_BTN_HOVER : COL_BTN);
        if (canBuy && hover) drawHoverEdge(g, btnX, btnY, btnW, btnH);
        g.drawCenteredString(font, btnLabel, cx, btnY + 3, 0xFFFFFFFF);
        if (canBuy && visible) buttons.add(new Btn(btnX, btnY, btnW, btnH,
                () -> ModNetwork.CHANNEL.sendToServer(new PacketPurchaseBlackFlashPerk(perk))));
        return y + boxH + 6;
    }
    private void drawSegments(GuiGraphics g, int cx, int y, int current, int max) {
        int segW = 12, gap = 3, startX = cx - (max * segW + (max - 1) * gap) / 2;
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
    @Override public boolean mouseClicked(double mx, double my, int button) {
        if (button != 0) return super.mouseClicked(mx, my, button);
        for (Btn b : buttons) if (isInside(mx, my, b.x, b.y, b.w, b.h)) { b.action.run(); return true; }
        int dockY = top + PHONE_H - 31, dockTotalW = 3 * DOCK_ICON_SIZE + 2 * DOCK_GAP;
        int dockStartX = left + (PHONE_W - dockTotalW) / 2;
        if (isInside(mx, my, dockStartX, dockY, DOCK_ICON_SIZE, DOCK_ICON_SIZE)) { Minecraft.getInstance().setScreen(new PhoneMessagesScreen()); return true; }
        if (isInside(mx, my, dockStartX + DOCK_ICON_SIZE + DOCK_GAP, dockY, DOCK_ICON_SIZE, DOCK_ICON_SIZE)) { Minecraft.getInstance().setScreen(new PhonePlaceholderScreen("Map", "Quest markers & structures coming soon.")); return true; }
        if (isInside(mx, my, dockStartX + 2 * (DOCK_ICON_SIZE + DOCK_GAP), dockY, DOCK_ICON_SIZE, DOCK_ICON_SIZE)) { Minecraft.getInstance().setScreen(new PhoneTeleportScreen()); return true; }
        return super.mouseClicked(mx, my, button);
    }
    @Override public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == 256 || keyCode == 69 || com.ghosts.abyss.client.ClientEvents.OPEN_PHONE.matches(keyCode, scanCode)) {
            Minecraft.getInstance().setScreen(new PhoneScreen()); return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }
    private boolean isInside(double mx, double my, int x, int y, int w, int h) { return mx >= x && mx < x + w && my >= y && my < y + h; }
    private String getInGameTimeString() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return "00:00";
        long dayTime = mc.level.getDayTime() % 24000L;
        int totalMinutes = (int)((dayTime * 60 * 24) / 24000L);
        return String.format("%02d:%02d", (totalMinutes / 60 + 6) % 24, totalMinutes % 60);
    }
    @Override public boolean isPauseScreen() { return false; }
    private record Btn(int x, int y, int w, int h, Runnable action) {}
}
