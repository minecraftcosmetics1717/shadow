package com.ghosts.abyss.client.phone;

import com.ghosts.abyss.network.MahoragaAdaptationPackets;
import com.ghosts.abyss.network.ModNetwork;
import com.ghosts.abyss.util.TenShadowsHelper;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

import java.util.Map;

/** The phone uses server snapshots rather than reading unsynchronized mob persistent data. */
public final class PhoneAdaptationScreen extends Screen {
    private static final int W = 140, H = 240;
    private static final int GOLD = 0xFFC8A66B, GREEN = 0xFF88C79B, WHITE = 0xFFE6EDF3, MUTED = 0xFF9CA0AA;
    private static final Map<String,String> NAMES = Map.ofEntries(
            Map.entry("skill205", "Infinity"), Map.entry("skill3705", "Domain barrier"),
            Map.entry("skill1007", "Piercing Blood"), Map.entry("skill2113", "Yuji Piercing Blood"),
            Map.entry("skill611", "Max Elephant Piercing Blood"),
            Map.entry("domain1", "Malevolent Shrine"), Map.entry("domain2", "Unlimited Void"),
            Map.entry("domain6", "Chimera Shadow Garden"), Map.entry("domain8", "Dagon's domain"));
    private CompoundTag snapshot;
    private int left, top, ticks, scroll;
    private boolean mahoraga;

    public PhoneAdaptationScreen() { super(Component.literal("Adaptation")); }
    public static boolean available() {
        var player = Minecraft.getInstance().player;
        return player != null && TenShadowsHelper.isTenShadows(player);
    }
    public static void accept(CompoundTag data) {
        if (Minecraft.getInstance().screen instanceof PhoneAdaptationScreen screen) screen.snapshot = data.copy();
    }
    @Override protected void init() {
        left = (width-W)/2; top = (height-H)/2;
        request();
    }
    private void request() { if (available()) ModNetwork.CHANNEL.sendToServer(new MahoragaAdaptationPackets.Request()); }
    @Override public void tick() { super.tick(); if (++ticks % 20 == 0) request(); }
    private String displayName(String key) {
        String name = NAMES.get(key);
        if (name != null) return name;
        if (key.startsWith("skill")) return "Technique " + key.substring(5);
        if (key.startsWith("domain")) return "Domain " + key.substring(6);
        if (key.startsWith("DamageSource")) {
            String source = key.replace("DamageSource", "").replace("(", "").replace(")", "").trim();
            return switch (source) {
                case "drown" -> "Drowning";
                case "fall" -> "Fall Damage";
                default -> source;
            };
        }
        return key;
    }
    private void centered(GuiGraphics g, String text, int y, int color, float scale) {
        var pose = g.pose(); pose.pushPose(); pose.scale(scale,scale,1F);
        g.drawCenteredString(font, text, Math.round((left+W/2F)/scale), Math.round(y/scale), color);
        pose.popPose();
    }
    private void text(GuiGraphics g, String text, int x, int y, int color, float scale) {
        var pose=g.pose(); pose.pushPose(); pose.scale(scale,scale,1F);
        g.drawString(font,text,Math.round(x/scale),Math.round(y/scale),color,false); pose.popPose();
    }
    @Override public void render(GuiGraphics g, int mx, int my, float partialTick) {
        renderBackground(g);
        PhoneMessageUi.base(g,left,top,"Adaptation");
        g.fill(left+9,top+40,left+69,top+54,!mahoraga?0xFF5B4931:0xFF292929);
        g.fill(left+71,top+40,left+131,top+54,mahoraga?0xFF5B4931:0xFF292929);
        g.drawCenteredString(font,"Wheel",left+39,top+43,WHITE);
        text(g,"Mahoraga",left+80,top+44,WHITE,.8F);
        int begin=top+75,end=top+177;
        if (!available()) centered(g,"Ten Shadows required",top+63,MUTED,.8F);
        else if (snapshot == null) centered(g,"Loading...",top+63,MUTED,.8F);
        else {
            CompoundTag state=snapshot.getCompound(mahoraga?"mahoraga":"wheel");
            boolean equipped=state.getBoolean("equipped");
            String status=mahoraga?(snapshot.getBoolean("summoned")?(snapshot.getBoolean("domainCopy")?"Nearest domain copy":"Summoned Mahoraga"):"No nearby Mahoraga"):(equipped?"Wheel equipped":"Wheel not equipped");
            centered(g,status,top+60,MUTED,.78F);
            var entries=state.getList("entries",Tag.TAG_COMPOUND);
            scroll=Mth.clamp(scroll,0,Math.max(0,entries.size()*34-(end-begin)));
            g.enableScissor(left+7,begin,left+133,end);
            int y=begin-scroll;
            if (entries.isEmpty()) centered(g,"No recorded adaptations",begin+8,MUTED,.78F);
            for (int i=0;i<entries.size();i++,y+=34) {
                if (y+32<begin || y>end) continue;
                CompoundTag entry=entries.getCompound(i);
                String key=entry.getString("key"); boolean generic=key.startsWith("DamageSource");
                double max=generic?10D:1000D, threshold=generic?10D:100D;
                double value=Mth.clamp(entry.getDouble("value"),0D,max);
                g.fill(left+9,y,left+131,y+32,0xFF242424);
                text(g,font.plainSubstrByWidth(displayName(key),146),left+13,y+4,WHITE,.75F);
                g.fill(left+13,y+15,left+127,y+19,0xFF454545);
                int fill=(int)Math.round(114*value/max);
                if (fill>0) g.fill(left+13,y+15,left+13+fill,y+19,value>=threshold?GREEN:GOLD);
                String stage=value>=max?"Complete":value>=threshold?"Adapted":"Adapting";
                text(g,stage+"  "+(int)value+"/"+(int)max,left+13,y+23,value>=threshold?GREEN:MUTED,.72F);
            }
            g.disableScissor();
            String wcs=!snapshot.getBoolean("hasShrine")?"Requires Shrine":mahoraga?(snapshot.getBoolean("worldSlash")?"Eligible":"Infinity 1000 required"):"Summon to use WCS";
            centered(g,"World Cutting Slash",top+181,WHITE,.75F);
            centered(g,wcs,top+192,snapshot.getBoolean("worldSlash")&&mahoraga?GREEN:MUTED,.72F);
        }
        PhoneMessageUi.dock(g,left,top);
        text(g,"<",left+9,top+28,WHITE,.9F);
    }
    @Override public boolean mouseScrolled(double mx,double my,double delta) {
        if (PhoneMessageUi.inside(mx,my,left+7,top+75,126,102)) { scroll=Math.max(0,scroll-(int)(delta*20)); return true; }
        return super.mouseScrolled(mx,my,delta);
    }
    @Override public boolean mouseClicked(double mx,double my,int button) {
        if (button==0) {
            if (PhoneMessageUi.inside(mx,my,left+8,top+23,15,15)) { onClose(); return true; }
            if (PhoneMessageUi.inside(mx,my,left+9,top+40,122,14)) { mahoraga=mx>=left+70;scroll=0;return true; }
            int dockX=left+(W-88)/2,dockY=top+H-31;
            if (PhoneMessageUi.inside(mx,my,dockX,dockY,24,24)) { minecraft.setScreen(new PhoneMessagesScreen());return true; }
            if (PhoneMessageUi.inside(mx,my,dockX+32,dockY,24,24)) { var player=minecraft.player;
                if(player!=null&&player.getPersistentData().getBoolean("minimap_unlocked")) ModNetwork.CHANNEL.sendToServer(new com.ghosts.abyss.network.PacketToggleMinimap());
                else minecraft.setScreen(new PhoneMapScreen());return true; }
            if (PhoneMessageUi.inside(mx,my,dockX+64,dockY,24,24)) { minecraft.setScreen(new PhoneTeleportScreen());return true; }
        }
        return super.mouseClicked(mx,my,button);
    }
    @Override public boolean keyPressed(int keyCode,int scanCode,int modifiers) {
        if(com.ghosts.abyss.client.ClientEvents.OPEN_PHONE.matches(keyCode,scanCode)||keyCode==69) {
            minecraft.setScreen(null); return true;
        }
        return super.keyPressed(keyCode,scanCode,modifiers);
    }
    @Override public boolean isPauseScreen(){return false;}
    @Override public void onClose(){ if(minecraft!=null) minecraft.setScreen(new PhoneScreen()); }
}
