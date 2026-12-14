package com.ghosts.abyss.client.phone;

import com.ghosts.abyss.ClientSetup;
import com.ghosts.abyss.gui.YutaTab;
import com.ghosts.abyss.network.ModNetwork;
import com.ghosts.abyss.network.PacketToggleMinimap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

public class PhoneScreen extends Screen {
    private static ResourceLocation icon(String name) { return new ResourceLocation("abyss", "textures/gui/phone/icon_"+name+".png"); }
    private static final ResourceLocation PHONE_BG = new ResourceLocation("abyss", "textures/gui/phone/phone_bg.png");
    private static final ResourceLocation ICON_DOMAIN=icon("domain"), ICON_BLACKFLASH=icon("blackflash"), ICON_RCT=icon("rct"),
            ICON_ASCENDANT=icon("ascendant"), ICON_SOUL=icon("soul"), ICON_COPY=icon("copy"), ICON_CSM=icon("csm"),
            ICON_ADAPTATION=icon("adaptation"), ICON_MESSAGES=icon("messages"), ICON_MAP=icon("map"), ICON_TELEPORT=icon("teleport"),
            ICON_REINFORCEMENT=icon("reinforcement");
    private static final int PHONE_W=140, PHONE_H=240, ICON_SIZE=26, TOP_GAP=6, DOCK_ICON_SIZE=24, DOCK_GAP=8;
    private static final float LABEL_SCALE=.45F;
    private int left,top;
    public PhoneScreen(){super(Component.literal("Phone"));}
    @Override protected void init(){left=(width-PHONE_W)/2;top=(height-PHONE_H)/2;}
    private int startX(){return left+(PHONE_W-(4*ICON_SIZE+3*TOP_GAP))/2;}
    private int dockX(){return left+(PHONE_W-(3*DOCK_ICON_SIZE+2*DOCK_GAP))/2;}
    private boolean isYuta(){return YutaTab.isLocalPlayerYuta();}
    private boolean isCsm(){return ClientSetup.isLocalPlayerCsm(Minecraft.getInstance());}
    /** Preserve Copy/CSM; Ten Shadows uses that same slot, or the next free slot if dual-technique. */
    private int adaptationX(){return startX()+(ICON_SIZE+TOP_GAP)*(isYuta()||isCsm()?3:2);}
    @Override public void render(GuiGraphics g,int mouseX,int mouseY,float partialTick){
        renderBackground(g);
        g.blit(PHONE_BG,left,top,0,0,PHONE_W,PHONE_H,PHONE_W,PHONE_H);
        PhoneMessageUi.signal(g,left,top);
        g.drawString(font,getInGameTimeString(),left+8,top+10,0xFFE6EDF3,false);
        int y=top+46,x=startX(),step=ICON_SIZE+TOP_GAP;
        drawIcon(g,ICON_DOMAIN,x,y,mouseX,mouseY,ICON_SIZE);
        drawIcon(g,ICON_BLACKFLASH,x+step,y,mouseX,mouseY,ICON_SIZE);
        drawIcon(g,ICON_RCT,x+2*step,y,mouseX,mouseY,ICON_SIZE);
        drawIcon(g,ICON_ASCENDANT,x+3*step,y,mouseX,mouseY,ICON_SIZE);
        label(g,"Domain",x,y,0);label(g,"Refinement",x,y,8);label(g,"Blackflash",x+step,y,0);
        label(g,"RCT",x+2*step,y,0);label(g,"Ascendant",x+3*step,y,0);
        y+=ICON_SIZE+16;
        drawIcon(g,ICON_REINFORCEMENT,x,y,mouseX,mouseY,ICON_SIZE);label(g,"CE",x,y,0);label(g,"Reinforcement",x,y,8);
        drawIcon(g,ICON_SOUL,x+step,y,mouseX,mouseY,ICON_SIZE);label(g,"Soul",x+step,y,0);label(g,"Awareness",x+step,y,8);
        boolean yuta=isYuta(),csm=isCsm();
        if(yuta||csm){drawIcon(g,yuta?ICON_COPY:ICON_CSM,x+2*step,y,mouseX,mouseY,ICON_SIZE);label(g,yuta?"Copy":"CSM",x+2*step,y,0);}
        if(PhoneAdaptationScreen.available()) {int ax=adaptationX();drawIcon(g,ICON_ADAPTATION,ax,y,mouseX,mouseY,ICON_SIZE);label(g,"Adaptation",ax,y,0);}
        int dockY=top+PHONE_H-31,dx=dockX(),ds=DOCK_ICON_SIZE+DOCK_GAP;
        drawIcon(g,ICON_MESSAGES,dx,dockY,mouseX,mouseY,DOCK_ICON_SIZE);
        drawIcon(g,ICON_MAP,dx+ds,dockY,mouseX,mouseY,DOCK_ICON_SIZE);
        drawIcon(g,ICON_TELEPORT,dx+2*ds,dockY,mouseX,mouseY,DOCK_ICON_SIZE);
    }
    private void label(GuiGraphics g,String s,int x,int y,int offset){
        var pose=g.pose();pose.pushPose();pose.scale(LABEL_SCALE,LABEL_SCALE,1F);
        g.drawCenteredString(font,s,(int)((x+ICON_SIZE/2F)/LABEL_SCALE),(int)((y+ICON_SIZE+3)/LABEL_SCALE)+offset,0xFF8B949E);pose.popPose();
    }
    private void drawIcon(GuiGraphics g,ResourceLocation tex,int x,int y,int mx,int my,int size){
        if(isInside(mx,my,x,y,size))g.fill(x-2,y-2,x+size+2,y+size+2,0x44FFFFFF);
        g.blit(tex,x,y,0,0,size,size,size,size);
    }
    private String getInGameTimeString(){
        Minecraft mc=Minecraft.getInstance();if(mc.level==null)return "00:00";
        int minutes=(int)((mc.level.getDayTime()%24000L)*60*24/24000L);
        return String.format("%02d:%02d",(minutes/60+6)%24,minutes%60);
    }
    @Override public boolean mouseClicked(double mouseX,double mouseY,int button){
        if(button!=0)return super.mouseClicked(mouseX,mouseY,button);
        Minecraft mc=Minecraft.getInstance();int x=startX(),y=top+46,step=ICON_SIZE+TOP_GAP;
        if(isInside(mouseX,mouseY,x,y,ICON_SIZE)){mc.setScreen(new PhoneDomainScreen());return true;}
        if(isInside(mouseX,mouseY,x+step,y,ICON_SIZE)){mc.setScreen(new PhoneBlackFlashScreen());return true;}
        if(isInside(mouseX,mouseY,x+2*step,y,ICON_SIZE)){mc.setScreen(new PhoneRctScreen());return true;}
        if(isInside(mouseX,mouseY,x+3*step,y,ICON_SIZE)){mc.setScreen(new PhoneAscendantScreen());return true;}
        y+=ICON_SIZE+16;
        if(isInside(mouseX,mouseY,x,y,ICON_SIZE)){mc.setScreen(new PhoneReinforcementScreen());return true;}
        if(isInside(mouseX,mouseY,x+step,y,ICON_SIZE)){mc.setScreen(new PhoneSoulScreen());return true;}
        boolean yuta=isYuta(),csm=isCsm();
        if((yuta||csm)&&isInside(mouseX,mouseY,x+2*step,y,ICON_SIZE)){if(yuta)mc.setScreen(new PhoneCopyScreen());else mc.setScreen(new PhoneCsmScreen());return true;}
        if(PhoneAdaptationScreen.available()&&isInside(mouseX,mouseY,adaptationX(),y,ICON_SIZE)){mc.setScreen(new PhoneAdaptationScreen());return true;}
        int dockY=top+PHONE_H-31,dx=dockX(),ds=DOCK_ICON_SIZE+DOCK_GAP;
        if(isInside(mouseX,mouseY,dx,dockY,DOCK_ICON_SIZE)){mc.setScreen(new PhoneMessagesScreen());return true;}
        if(isInside(mouseX,mouseY,dx+ds,dockY,DOCK_ICON_SIZE)){
            var p=mc.player;boolean unlocked=p!=null&&p.getPersistentData().getBoolean("minimap_unlocked");
            if(!unlocked)mc.setScreen(new PhoneMapScreen());else ModNetwork.CHANNEL.sendToServer(new PacketToggleMinimap());return true;
        }
        if(isInside(mouseX,mouseY,dx+2*ds,dockY,DOCK_ICON_SIZE)){mc.setScreen(new PhoneTeleportScreen());return true;}
        return super.mouseClicked(mouseX,mouseY,button);
    }
    private boolean isInside(double mx,double my,int x,int y,int size){return mx>=x&&mx<x+size&&my>=y&&my<y+size;}
    @Override public boolean isPauseScreen(){return false;}
    @Override public boolean keyPressed(int keyCode,int scanCode,int modifiers){
        if(com.ghosts.abyss.client.ClientEvents.OPEN_PHONE.matches(keyCode,scanCode)||keyCode==69){onClose();return true;}
        return super.keyPressed(keyCode,scanCode,modifiers);
    }
}
