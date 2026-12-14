package com.ghosts.abyss.client.phone;

import com.ghosts.abyss.AbyssGamerules;
import com.ghosts.abyss.client.ClientEvents;
import com.ghosts.abyss.client.domain.SimpleDomainVisuals;
import com.ghosts.abyss.domain.clash.RefinementPoints;
import com.ghosts.abyss.domain.surehit.SimpleDomainNetwork;
import com.ghosts.abyss.domain.surehit.FallingBlossomNetwork;
import com.ghosts.abyss.domain.surehit.FallingBlossomRefinement;
import com.ghosts.abyss.domain.surehit.SimpleDomainRefinement;
import com.ghosts.abyss.progression.AdvTechPoints;
import com.ghosts.abyss.network.ModNetwork;
import com.ghosts.abyss.network.PacketRequestUnlockHWB;
import com.ghosts.abyss.network.PacketSpendRefinementPoint;
import com.ghosts.abyss.network.PacketToggleMinimap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import java.util.ArrayList;
import java.util.List;

/** Existing Domain app, now scrollable like the RCT and Black Flash apps. */
public final class PhoneDomainScreen extends Screen {
    private static ResourceLocation texture(String name){return new ResourceLocation("abyss","textures/gui/phone/"+name+".png");}
    private static final ResourceLocation PHONE_BG=texture("phone_bg"),ICON_MESSAGES=texture("icon_messages"),ICON_MAP=texture("icon_map"),ICON_TELEPORT=texture("icon_teleport"),ICON_GLOBE=texture("globe");
    private static final int PHONE_W=140,PHONE_H=240,DOCK_ICON_SIZE=24,DOCK_GAP=8;
    private static final int COL_TITLE=0xFFE6EDF3,COL_SUB=0xFF8B949E,COL_CARD_BG=0xFF020B0F,COL_BORDER=0xFF207EAA,COL_HEADER=0xFF58A6FF,COL_SEG_ON=0xFF1F6FEB,COL_SEG_OFF=0xFF173042,COL_BTN=0xFF1F6FEB,COL_HOVER=0xFF2A9FD4,COL_DISABLED=0xFF30363D;
    private static final int CARD_H=78,GAP=8;
    private int left,top,contentTop,contentBottom,offset,ticks;
    private final List<Btn> buttons=new ArrayList<>();
    private record Btn(int id,int x,int y,int w,int h,boolean active){}
    public PhoneDomainScreen(){super(Component.literal("Domain"));}
    @Override protected void init(){left=(width-PHONE_W)/2;top=(height-PHONE_H)/2;contentTop=top+42;contentBottom=top+PHONE_H-36;offset=0;ticks=0;buttons.clear();FallingBlossomNetwork.resetClient();SimpleDomainNetwork.request(false);FallingBlossomNetwork.request(false);}
    @Override public void tick(){if(++ticks%40==0){SimpleDomainNetwork.request(false);FallingBlossomNetwork.request(false);}}
    private static boolean inside(double mx,double my,int x,int y,int w,int h){return mx>=x&&mx<x+w&&my>=y&&my<y+h;}
    private boolean inContent(double mx,double my){return inside(mx,my,left+4,contentTop,PHONE_W-8,contentBottom-contentTop);}
    private int maxScroll(){return Math.max(0,24+4*(CARD_H+GAP)-(contentBottom-contentTop));}
    private void centered(GuiGraphics g,String s,int x,int y,float scale,int color){var p=g.pose();p.pushPose();p.translate(x,y,0);p.scale(scale,scale,1F);g.drawCenteredString(font,s,0,0,color);p.popPose();}
    @Override public void render(GuiGraphics g,int mx,int my,float partialTick){
        renderBackground(g);g.blit(PHONE_BG,left,top,0,0,PHONE_W,PHONE_H,PHONE_W,PHONE_H);PhoneMessageUi.signal(g,left,top);
        g.drawString(font,time(),left+8,top+10,COL_TITLE,false);int cx=left+PHONE_W/2;
        g.drawCenteredString(font,"Domain",cx,top+28,COL_TITLE);buttons.clear();offset=Math.max(0,Math.min(maxScroll(),offset));
        var p=Minecraft.getInstance().player;int points=p==null?0:Math.max(0,RefinementPoints.getAvailable(p));int domain=p==null?0:RefinementPoints.getRefinement(p);int sd=SimpleDomainVisuals.refinement();int fbe=FallingBlossomNetwork.clientLevel();
        boolean refinementEnabled=AbyssGamerules.isClientDomainRefinementEnabled();
        boolean hwbEnabled=AbyssGamerules.isClientHollowWickerBasketEnabled();
        boolean unlocked=p!=null&&p.getPersistentData().getBoolean("unlocked_hwb"),witnessed=p!=null&&p.getPersistentData().getBoolean("witnessed_hwb");
        int adv=p==null?0:AdvTechPoints.getAvailable(p);
        g.enableScissor(left+4,contentTop,left+PHONE_W-4,contentBottom);
        try{
            int y=contentTop+4-offset;g.drawCenteredString(font,"Refinement Points: "+points,cx,y,COL_HEADER);y+=16;
            if(!refinementEnabled)centered(g,"Disabled by server",cx,y-7,.65F,COL_SUB);
            card(g,mx,my,0,y,"Domain Refinement","Strengthens your domain","Refinement: "+domain+"/50",domain,50,refinementEnabled&&points>0&&domain<50,domain>=50?"Maxed":"Spend point");y+=CARD_H+GAP;
            card(g,mx,my,1,y,"Simple Domain Refinement","+5 integrity per level",sd<0?"Loading...":"Integrity: "+(100+5*sd),Math.max(0,sd),SimpleDomainRefinement.MAX,refinementEnabled&&points>0&&sd>=0&&sd<SimpleDomainRefinement.MAX,sd>=SimpleDomainRefinement.MAX?"Maxed":"Spend point");y+=CARD_H+GAP;
            card(g,mx,my,3,y,"Falling Blossom Emotion","Counter stronger sure-hits",fbe<0?"Loading...":"Proficiency: "+fbe,Math.max(0,fbe),FallingBlossomRefinement.MAX,refinementEnabled&&points>0&&fbe>=0&&fbe<FallingBlossomRefinement.MAX,fbe>=FallingBlossomRefinement.MAX?"Maxed":"Spend point");y+=CARD_H+GAP;
            int x=left+10,w=PHONE_W-20;drawCard(g,x,y,w);g.blit(ICON_GLOBE,x+7,y+7,0,0,10,10,10,10);
            centered(g,"Hollow Wicker Basket",cx+5,y+8,.75F,COL_TITLE);
            centered(g,!hwbEnabled?"Disabled by server":unlocked||witnessed?"Witnessed":"Not yet witnessed",cx,y+25,.80F,COL_HEADER);
            centered(g,"Advanced Technique Points",cx,y+37,.65F,COL_SUB);
            button(g,mx,my,2,cx,y+60,hwbEnabled&&!unlocked&&witnessed&&adv>0,unlocked?"Unlocked":Math.min(adv,99)+"/5");
        }finally{g.disableScissor();}renderDock(g,mx,my);
    }
    private void drawCard(GuiGraphics g,int x,int y,int w){g.fill(x,y,x+w,y+CARD_H,COL_CARD_BG);g.fill(x,y,x+w,y+1,COL_BORDER);g.fill(x,y+CARD_H-1,x+w,y+CARD_H,COL_BORDER);g.fill(x,y,x+1,y+CARD_H,COL_BORDER);g.fill(x+w-1,y,x+w,y+CARD_H,COL_BORDER);}
    private void card(GuiGraphics g,int mx,int my,int id,int y,String title,String desc,String status,int value,int cap,boolean active,String label){
        int cx=left+PHONE_W/2,x=left+10,w=PHONE_W-20;drawCard(g,x,y,w);
        centered(g,title,cx,y+6,.80F,COL_HEADER);centered(g,desc,cx,y+17,.75F,COL_TITLE);
        centered(g,status,cx,y+28,.75F,COL_SUB);g.drawCenteredString(font,Math.max(0,value)+"/"+cap,cx,y+39,COL_TITLE);
        int segments=20,filled=Math.round(segments*Math.max(0,Math.min(cap,value))/(float)cap),barX=cx-49;
        for(int i=0;i<segments;i++)g.fill(barX+i*5,y+49,barX+i*5+4,y+56,i<filled?COL_SEG_ON:COL_SEG_OFF);
        button(g,mx,my,id,cx,y+60,active,label);
    }
    private void button(GuiGraphics g,int mx,int my,int id,int cx,int y,boolean active,String label){int w=96,h=14,x=cx-w/2;boolean hover=inContent(mx,my)&&inside(mx,my,x,y,w,h);g.fill(x,y,x+w,y+h,active?(hover?COL_HOVER:COL_BTN):COL_DISABLED);g.drawCenteredString(font,label,cx,y+3,active?COL_TITLE:COL_SUB);buttons.add(new Btn(id,x,y,w,h,active));}
    private int dockX(){return left+(PHONE_W-(3*DOCK_ICON_SIZE+2*DOCK_GAP))/2;}
    private int dockY(){return top+PHONE_H-31;}
    private void renderDock(GuiGraphics g,int mx,int my){int x=dockX(),y=dockY(),step=DOCK_ICON_SIZE+DOCK_GAP;drawDockIcon(g,ICON_MESSAGES,x,y,mx,my);drawDockIcon(g,ICON_MAP,x+step,y,mx,my);drawDockIcon(g,ICON_TELEPORT,x+2*step,y,mx,my);}
    private void drawDockIcon(GuiGraphics g,ResourceLocation tex,int x,int y,int mx,int my){if(inside(mx,my,x,y,DOCK_ICON_SIZE,DOCK_ICON_SIZE))g.fill(x-2,y-2,x+DOCK_ICON_SIZE+2,y+DOCK_ICON_SIZE+2,0x44FFFFFF);g.blit(tex,x,y,0,0,DOCK_ICON_SIZE,DOCK_ICON_SIZE,DOCK_ICON_SIZE,DOCK_ICON_SIZE);}
    @Override public boolean mouseScrolled(double mx,double my,double delta){if(inContent(mx,my)){offset=Math.max(0,Math.min(maxScroll(),offset-(int)Math.round(delta*18)));buttons.clear();return true;}return super.mouseScrolled(mx,my,delta);}
    @Override public boolean mouseClicked(double mx,double my,int button){if(button!=0)return super.mouseClicked(mx,my,button);if(inContent(mx,my))for(Btn b:buttons)if(inside(mx,my,b.x,b.y,b.w,b.h)){if(b.active){if(b.id==0)ModNetwork.CHANNEL.sendToServer(new PacketSpendRefinementPoint());else if(b.id==1)SimpleDomainNetwork.request(true);else if(b.id==3)FallingBlossomNetwork.request(true);else ModNetwork.CHANNEL.sendToServer(new PacketRequestUnlockHWB());buttons.clear();}return true;}
        Minecraft mc=Minecraft.getInstance();int x=dockX(),y=dockY(),step=DOCK_ICON_SIZE+DOCK_GAP;if(inside(mx,my,x,y,DOCK_ICON_SIZE,DOCK_ICON_SIZE)){mc.setScreen(new PhoneMessagesScreen());return true;}
        if(inside(mx,my,x+step,y,DOCK_ICON_SIZE,DOCK_ICON_SIZE)){if(mc.player==null||!mc.player.getPersistentData().getBoolean("minimap_unlocked"))mc.setScreen(new PhoneMapScreen());else ModNetwork.CHANNEL.sendToServer(new PacketToggleMinimap());return true;}
        if(inside(mx,my,x+2*step,y,DOCK_ICON_SIZE,DOCK_ICON_SIZE)){mc.setScreen(new PhoneTeleportScreen());return true;}return super.mouseClicked(mx,my,button);}
    private String time(){var mc=Minecraft.getInstance();if(mc.level==null)return "00:00";int minutes=(int)((mc.level.getDayTime()%24000L)*1440L/24000L);return String.format("%02d:%02d",(minutes/60+6)%24,minutes%60);}
    @Override public boolean isPauseScreen(){return false;}
    @Override public void onClose(){Minecraft.getInstance().setScreen(new PhoneScreen());}
    @Override public boolean keyPressed(int key,int scan,int mods){if(key==256||key==69||ClientEvents.OPEN_PHONE.matches(key,scan)){onClose();return true;}return super.keyPressed(key,scan,mods);}
}
