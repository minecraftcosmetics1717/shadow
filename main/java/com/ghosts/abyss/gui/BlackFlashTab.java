package com.ghosts.abyss.gui;

import com.ghosts.abyss.AbyssGamerules;
import com.ghosts.abyss.blackflash.BlackFlashPoints;
import com.ghosts.abyss.network.ModNetwork;
import com.ghosts.abyss.network.PacketPurchaseBlackFlashPerk;
import com.ghosts.abyss.network.PacketPurchaseBlackFlashPerk.Perk;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

/** Legacy progression tab: expose the same five active perks as the phone. */
public class BlackFlashTab implements IMenuTab {
    private static final int COL_PANEL = -15987700, COL_BORDER = -5627872, COL_TAB_ACTIVE = -9564401, COL_TAB_HOVER = -14022648;
    private static final int COL_HEADER = -2276284, COL_LABEL = -1, COL_SUBTEXT = -7829368, COL_EXP = -30652;
    private static final int COL_BG = -451936256, COL_INNER = 1152000032;
    private static final Perk[] PERKS = {Perk.FATIGUE, Perk.ENERGY, Perk.BRAIN, Perk.FOCUS, Perk.COMPOSURE};
    private final List<JslopButton> buttons = new ArrayList<>();
    private int scrollOffset, contentHeight, storedPh = 230;
    @Override public int panelColor() { return COL_PANEL; }
    @Override public int borderColor() { return COL_BORDER; }
    @Override public int tabActiveColor() { return COL_TAB_ACTIVE; }
    @Override public int tabHoverColor() { return COL_TAB_HOVER; }
    @Override public int titleColor() { return COL_EXP; }
    @Override public int getScrollOffset() { return scrollOffset; }
    @Override public int getContentHeight() { return contentHeight; }
    @Override public Component getTitle() { return Component.translatable("tab.abyss.black_flash"); }
    @Override public List<AbstractWidget> buildWidgets(int px, int py, int pw, int ph) {
        storedPh = ph; scrollOffset = 0; buttons.clear();
        List<AbstractWidget> widgets = new ArrayList<>();
        int cx = px + pw / 2;
        for (Perk perk : PERKS) {
            JslopButton btn = JslopButton.jslopBuilder(Component.literal("Upgrade"), b ->
                    ModNetwork.CHANNEL.sendToServer(new PacketPurchaseBlackFlashPerk(perk)))
                    .bounds(cx - 80, py, 160, 14).colors(-7659488, -3390396, -871366656, -870318080, 713760800).build();
            buttons.add(btn); widgets.add(btn);
        }
        return widgets;
    }
    @Override public void tick() { for (JslopButton b : buttons) b.tick(); }
    @Override public boolean onMouseScrolled(double mx, double my, double delta) {
        int maxScroll = Math.max(0, contentHeight - storedPh);
        if (maxScroll == 0) return false;
        scrollOffset = Math.max(0, Math.min(maxScroll, scrollOffset - (int)(delta * 10F)));
        return true;
    }
    @Override public void render(GuiGraphics g, int px, int py, int pw, int ph, int mx, int my, float pt) {
        storedPh = ph;
        Font font = Minecraft.getInstance().font;
        int cx = px + pw / 2;
        if (!AbyssGamerules.isClientBlackFlashEnabled()) {
            g.drawCenteredString(font, "Black Flash is disabled by the server.", cx, py + ph / 2 - 5, COL_SUBTEXT);
            for (JslopButton b : buttons) { b.visible = false; b.active = false; }
            contentHeight = 0;
            return;
        }
        int exp = BlackFlashPoints.getClientExp();
        int[] tiers = {BlackFlashPoints.getClientFatigueTier(), BlackFlashPoints.getClientEnergyTier(), BlackFlashPoints.getClientBrainTier(), BlackFlashPoints.getClientFocusTier(), BlackFlashPoints.getClientComposureTier()};
        int[] max = {BlackFlashPoints.MAX_FATIGUE_TIER, BlackFlashPoints.MAX_ENERGY_TIER, BlackFlashPoints.MAX_BRAIN_TIER, BlackFlashPoints.MAX_FOCUS_TIER, BlackFlashPoints.MAX_COMPOSURE_TIER};
        String[] names = {"Fatigue Reduction", "Cursed Energy", "Brain Damage Recovery", "Heightened Focus", "Composure"};
        String[] descriptions = {"Reduce fatigue duration by 30 seconds per tier.", "Recover 150 cursed energy per tier.", "Reduce brain damage duration by 15, 30 or 60 seconds.", "Earn 10% more of your usual Focus gain per tier (currently +" + tiers[3] * 10 + "%).", "Lose 5 less Focus per tier on failed initial attempts (currently " + (50 - 5 * tiers[4]) + ")."};
        int cy = py + 8 - scrollOffset;
        g.drawCenteredString(font, "Black Flash Experience: " + exp, cx, cy, COL_EXP);
        cy += 20;
        for (int i = 0; i < PERKS.length; i++) {
            List<FormattedCharSequence> lines = font.split(Component.literal(descriptions[i]), Math.max(1, pw - 36));
            int boxH = 65 + lines.size() * 9;
            int x = px + 8, w = pw - 16;
            g.fill(x, cy, x + w, cy + boxH, COL_BG);
            g.fill(x, cy, x + w, cy + 1, COL_BORDER);
            g.fill(x, cy + boxH - 1, x + w, cy + boxH, COL_BORDER);
            g.fill(x, cy, x + 1, cy + boxH, COL_BORDER);
            g.fill(x + w - 1, cy, x + w, cy + boxH, COL_BORDER);
            g.drawCenteredString(font, names[i], cx, cy + 4, COL_HEADER);
            int y = cy + 19;
            for (FormattedCharSequence line : lines) { g.drawCenteredString(font, line, cx, y, COL_LABEL); y += 9; }
            g.drawCenteredString(font, "Tier " + tiers[i] + " / " + max[i], cx, y + 8, COL_SUBTEXT);
            int start = cx - (max[i] * 15 - 3) / 2;
            for (int j = 0; j < max[i]; j++) g.fill(start + j * 15, y + 20, start + j * 15 + 12, y + 25, j < tiers[i] ? 0xFFE63939 : COL_INNER);
            if (i < buttons.size()) {
                JslopButton b = buttons.get(i);
                int by = cy + boxH - 18;
                b.setY(by); b.visible = by >= py && by + 14 <= py + ph;
                b.active = b.visible && tiers[i] < max[i] && exp >= BlackFlashPoints.TIER_COST;
                b.setMessage(Component.literal(tiers[i] < max[i] ? "Upgrade  (5 exp)" : "Maxed"));
            }
            cy += boxH + 6;
        }
        contentHeight = cy + scrollOffset - py + 4;
        scrollOffset = Math.min(scrollOffset, Math.max(0, contentHeight - ph));
    }
}
