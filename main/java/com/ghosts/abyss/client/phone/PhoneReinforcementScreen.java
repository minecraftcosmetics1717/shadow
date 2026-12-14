package com.ghosts.abyss.client.phone;

import com.ghosts.abyss.client.ClientEvents;
import com.ghosts.abyss.network.ModNetwork;
import com.ghosts.abyss.network.PacketToggleMinimap;
import com.ghosts.abyss.reinforcement.ReinforcementNetwork;
import com.ghosts.abyss.reinforcement.ReinforcementStat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import java.util.ArrayList;
import java.util.List;

/** Same phone frame, scrollable upgrade cards and dock as RCT and Black Flash. */
public final class PhoneReinforcementScreen extends Screen {
    private static ResourceLocation texture(String name) {
        return new ResourceLocation("abyss", "textures/gui/phone/" + name + ".png");
    }
    private static final ResourceLocation PHONE_BG=texture("phone_bg"), ICON_MESSAGES=texture("icon_messages"),
            ICON_MAP=texture("icon_map"), ICON_TELEPORT=texture("icon_teleport");
    private static final int PHONE_W=140, PHONE_H=240, DOCK_ICON_SIZE=24, DOCK_GAP=8;
    private static final int COL_TITLE=0xFFE6EDF3, COL_SUB=0xFF8B949E, COL_CARD_BG=0xFF040B15,
            COL_CARD_BORDER=0xFF407CB9, COL_HEADER=0xFF83B8FF, COL_SEG_ON=0xFF58A6FF,
            COL_SEG_OFF=0xFF152B42, COL_LOCKED=0xFF30363D, COL_BTN=0xFF2869B8,
            COL_BTN_HOVER=0xFF3C8BE0, COL_DISABLED=0xFF30363D;
    private static final int CARD_HEIGHT=78, CARD_GAP=8;
    private int left, top, contentTop, contentBottom, scrollOffset, ticks;
    private ReinforcementNetwork.Snapshot pending;
    private final List<Btn> buttons=new ArrayList<>();
    private record Btn(ReinforcementStat stat, int x, int y, int w, int h) {}

    public PhoneReinforcementScreen() { super(Component.literal("CE Reinforcement")); }
    @Override protected void init() {
        left=(width-PHONE_W)/2; top=(height-PHONE_H)/2;
        contentTop=top+42; contentBottom=top+PHONE_H-36;
        scrollOffset=0; ticks=0; pending=null; buttons.clear();
        ReinforcementClientData.clear(); ReinforcementNetwork.request();
    }
    @Override public void tick() { if (++ticks%40==0) ReinforcementNetwork.request(); }
    private static boolean inside(double mx,double my,int x,int y,int w,int h) {
        return mx>=x&&mx<x+w&&my>=y&&my<y+h;
    }
    private boolean inContent(double mx,double my) {
        return inside(mx,my,left+4,contentTop,PHONE_W-8,contentBottom-contentTop);
    }
    private boolean canBuy(ReinforcementNetwork.Snapshot s,ReinforcementStat stat) {
        return s!=null&&s!=pending&&stat.implemented&&s.points()>0
                &&!(s.physical()&&stat==ReinforcementStat.CE_EFFICIENCY)
                &&s.levels()[stat.ordinal()]<s.cap()&&s.levels()[stat.ordinal()]<ReinforcementStat.MAX_LEVEL;
    }
    private static int visibleCount(ReinforcementNetwork.Snapshot s) {
        return ReinforcementStat.values().length-(s.physical()?1:0);
    }
    private int maxScroll(ReinforcementNetwork.Snapshot s) {
        return s==null?0:Math.max(0,32+visibleCount(s)*(CARD_HEIGHT+CARD_GAP)-(contentBottom-contentTop));
    }
    private void centered(GuiGraphics g,String s,int x,int y,float scale,int color) {
        var pose=g.pose(); pose.pushPose(); pose.translate(x,y,0); pose.scale(scale,scale,1F);
        g.drawCenteredString(font,s,0,0,color); pose.popPose();
    }
    @Override public void render(GuiGraphics g,int mx,int my,float partialTick) {
        renderBackground(g);
        g.blit(PHONE_BG,left,top,0,0,PHONE_W,PHONE_H,PHONE_W,PHONE_H);
        PhoneMessageUi.signal(g,left,top);
        g.drawString(font,getInGameTimeString(),left+8,top+10,COL_TITLE,false);
        var s=ReinforcementClientData.get(); int cx=left+PHONE_W/2;
        centered(g,s!=null&&s.physical()?"Physical Conditioning":"CE Reinforcement",cx,top+28,.85F,COL_TITLE);
        buttons.clear();
        if(s==null) {
            g.drawCenteredString(font,"Loading...",cx,top+100,COL_SUB);
            renderDock(g,mx,my); return;
        }
        scrollOffset=Math.max(0,Math.min(scrollOffset,maxScroll(s)));
        g.enableScissor(left+4,contentTop,left+PHONE_W-4,contentBottom);
        try {
            int y=contentTop+4-scrollOffset;
            g.drawCenteredString(font,"Points: "+s.points(),cx,y,COL_HEADER);
            centered(g,"Grade limit: "+s.cap()+"/20",cx,y+12,.80F,COL_SUB);
            y+=28;
            for(var stat:ReinforcementStat.values()) {
                if(s.physical()&&stat==ReinforcementStat.CE_EFFICIENCY) continue;
                drawCard(g,s,stat,left+10,y,PHONE_W-20,mx,my);
                y+=CARD_HEIGHT+CARD_GAP;
            }
        } finally { g.disableScissor(); }
        renderDock(g,mx,my);
    }
    private static String description(ReinforcementStat stat) {
        return switch(stat) {
            case HEALTH -> "+2 max HP per level";
            case SPEED -> "+5% max speed per level";
            case ATTACK_SPEED -> "+2% swing speed per level";
            case AGILITY -> "-2% dash cooldown per level";
            case CE_EFFICIENCY -> "-1% CE cost per level";
        };
    }
    private void drawCard(GuiGraphics g,ReinforcementNetwork.Snapshot s,ReinforcementStat stat,
                          int x,int y,int w,int mx,int my) {
        int cx=x+w/2, level=s.levels()[stat.ordinal()];
        g.fill(x,y,x+w,y+CARD_HEIGHT,COL_CARD_BG);
        g.fill(x,y,x+w,y+1,COL_CARD_BORDER);
        g.fill(x,y+CARD_HEIGHT-1,x+w,y+CARD_HEIGHT,COL_CARD_BORDER);
        g.fill(x,y,x+1,y+CARD_HEIGHT,COL_CARD_BORDER);
        g.fill(x+w-1,y,x+w,y+CARD_HEIGHT,COL_CARD_BORDER);
        centered(g,stat.label,cx,y+6,.80F,COL_HEADER);
        centered(g,description(stat),cx,y+17,.75F,COL_TITLE);
        centered(g,stat.implemented?stat.bonus(level):"Not implemented yet",cx,y+27,.75F,COL_SUB);
        g.drawCenteredString(font,level+"/"+ReinforcementStat.MAX_LEVEL,cx,y+37,COL_TITLE);
        int barX=cx-49,barY=y+48;
        for(int i=0;i<ReinforcementStat.MAX_LEVEL;i++) {
            int color=i<level?COL_SEG_ON:i<s.cap()?COL_SEG_OFF:COL_LOCKED;
            g.fill(barX+i*5,barY,barX+i*5+4,barY+7,color);
        }
        int bw=96,bh=14,bx=cx-bw/2,by=y+60;
        boolean active=canBuy(s,stat);
        boolean hover=inContent(mx,my)&&inside(mx,my,bx,by,bw,bh);
        g.fill(bx,by,bx+bw,by+bh,active?(hover?COL_BTN_HOVER:COL_BTN):COL_DISABLED);
        String label=!stat.implemented?"Coming soon":level>=20?"Maxed":level>=s.cap()?"Grade limit":"Upgrade (1 pt)";
        g.drawCenteredString(font,label,cx,by+3,active?COL_TITLE:COL_SUB);
        buttons.add(new Btn(stat,bx,by,bw,bh));
    }
    private int dockX(){return left+(PHONE_W-(3*DOCK_ICON_SIZE+2*DOCK_GAP))/2;}
    private int dockY(){return top+PHONE_H-31;}
    private void renderDock(GuiGraphics g,int mx,int my) {
        int x=dockX(),y=dockY(),step=DOCK_ICON_SIZE+DOCK_GAP;
        drawDockIcon(g,ICON_MESSAGES,x,y,mx,my);
        drawDockIcon(g,ICON_MAP,x+step,y,mx,my);
        drawDockIcon(g,ICON_TELEPORT,x+2*step,y,mx,my);
    }
    private void drawDockIcon(GuiGraphics g,ResourceLocation tex,int x,int y,int mx,int my) {
        if(inside(mx,my,x,y,DOCK_ICON_SIZE,DOCK_ICON_SIZE))
            g.fill(x-2,y-2,x+DOCK_ICON_SIZE+2,y+DOCK_ICON_SIZE+2,0x44FFFFFF);
        g.blit(tex,x,y,0,0,DOCK_ICON_SIZE,DOCK_ICON_SIZE,DOCK_ICON_SIZE,DOCK_ICON_SIZE);
    }
    @Override public boolean mouseScrolled(double mx,double my,double delta) {
        if(inContent(mx,my)) {
            scrollOffset=Math.max(0,Math.min(maxScroll(ReinforcementClientData.get()),scrollOffset-(int)Math.round(delta*18)));
            buttons.clear(); return true;
        }
        return super.mouseScrolled(mx,my,delta);
    }
    @Override public boolean mouseClicked(double mx,double my,int button) {
        if(button!=0)return super.mouseClicked(mx,my,button);
        var s=ReinforcementClientData.get();
        if(inContent(mx,my)) {
            for(var b:buttons) {
                if(inside(mx,my,b.x(),b.y(),b.w(),b.h())) {
                    if(canBuy(s,b.stat())) {pending=s;ReinforcementNetwork.buy(b.stat());}
                    return true;
                }
            }
        }
        Minecraft mc=Minecraft.getInstance();int x=dockX(),y=dockY(),step=DOCK_ICON_SIZE+DOCK_GAP;
        if(inside(mx,my,x,y,DOCK_ICON_SIZE,DOCK_ICON_SIZE)){mc.setScreen(new PhoneMessagesScreen());return true;}
        if(inside(mx,my,x+step,y,DOCK_ICON_SIZE,DOCK_ICON_SIZE)) {
            if(mc.player==null||!mc.player.getPersistentData().getBoolean("minimap_unlocked")) mc.setScreen(new PhoneMapScreen());
            else ModNetwork.CHANNEL.sendToServer(new PacketToggleMinimap());
            return true;
        }
        if(inside(mx,my,x+2*step,y,DOCK_ICON_SIZE,DOCK_ICON_SIZE)){mc.setScreen(new PhoneTeleportScreen());return true;}
        return super.mouseClicked(mx,my,button);
    }
    private String getInGameTimeString() {
        Minecraft mc=Minecraft.getInstance();if(mc.level==null)return "00:00";
        int minutes=(int)((mc.level.getDayTime()%24000L)*1440L/24000L);
        return String.format("%02d:%02d",(minutes/60+6)%24,minutes%60);
    }
    @Override public boolean isPauseScreen(){return false;}
    @Override public void onClose(){Minecraft.getInstance().setScreen(new PhoneScreen());}
    @Override public boolean keyPressed(int key,int scan,int mods) {
        if(key==256||key==69||ClientEvents.OPEN_PHONE.matches(key,scan)){onClose();return true;}
        return super.keyPressed(key,scan,mods);
    }
}
