package com.ghosts.abyss.client.phone;
import com.ghosts.abyss.ClientSetup;
import com.ghosts.abyss.gui.YutaTab;
import com.ghosts.abyss.network.ModNetwork;
import com.ghosts.abyss.network.PacketToggleMinimap;
import com.ghosts.abyss.phone.PhoneUnlocks;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
public class PhoneScreen extends Screen {
    private static ResourceLocation icon(String name){return new ResourceLocation("abyss","textures/gui/phone/icon_"+name+".png");}
    private static final ResourceLocation PHONE_BG=new ResourceLocation("abyss","textures/gui/phone/phone_bg.png");
    private static final int PHONE_W=140,PHONE_H=240,ICON_SIZE=26,TOP_GAP=6,DOCK_ICON_SIZE=24,DOCK_GAP=8;
    private static final float LABEL_SCALE=.45F;
    private int left,top;
    private record App(String icon,String first,String second,Supplier<Screen> screen){}
    public PhoneScreen(){super(Component.literal("Phone"));}
    @Override protected void init(){left=(width-PHONE_W)/2;top=(height-PHONE_H)/2;}
    private int startX(){return left+(PHONE_W-(4*ICON_SIZE+3*TOP_GAP))/2;}
    private int dockX(){return left+(PHONE_W-(3*DOCK_ICON_SIZE+2*DOCK_GAP))/2;}
    private List<App> apps(){
        List<App> apps=new ArrayList<>();
        apps.add(new App("domain","Domain","Refinement",PhoneDomainScreen::new));
        apps.add(new App("reinforcement","CE","Reinforcement",PhoneReinforcementScreen::new));
        if(PhoneUnlockClient.has(PhoneUnlocks.BLACK_FLASH))apps.add(new App("blackflash","Blackflash","",PhoneBlackFlashScreen::new));
        if(PhoneUnlockClient.has(PhoneUnlocks.RCT))apps.add(new App("rct","RCT","",PhoneRctScreen::new));
        if(PhoneUnlockClient.has(PhoneUnlocks.ASCENDANT))apps.add(new App("ascendant","Ascendant","",PhoneAscendantScreen::new));
        if(PhoneUnlockClient.has(PhoneUnlocks.SOUL))apps.add(new App("soul","Soul","Awareness",PhoneSoulScreen::new));
        if(YutaTab.isLocalPlayerYuta())apps.add(new App("copy","Copy","",PhoneCopyScreen::new));
        else if(ClientSetup.isLocalPlayerCsm(Minecraft.getInstance()))apps.add(new App("csm","CSM","",PhoneCsmScreen::new));
        if(PhoneAdaptationScreen.available())apps.add(new App("adaptation","Adaptation","",PhoneAdaptationScreen::new));
        return apps;
    }
    @Override public void render(GuiGraphics g,int mx,int my,float partialTick){
        renderBackground(g);g.blit(PHONE_BG,left,top,0,0,PHONE_W,PHONE_H,PHONE_W,PHONE_H);PhoneMessageUi.signal(g,left,top);g.drawString(font,getInGameTimeString(),left+8,top+10,0xFFE6EDF3,false);
        var apps=apps();for(int i=0;i<apps.size();i++){var a=apps.get(i);int x=startX()+(i%4)*(ICON_SIZE+TOP_GAP),y=top+46+(i/4)*(ICON_SIZE+16);drawIcon(g,icon(a.icon),x,y,mx,my,ICON_SIZE);label(g,a.first,x,y,0);if(!a.second.isEmpty())label(g,a.second,x,y,8);}
        int y=top+PHONE_H-31,x=dockX(),step=DOCK_ICON_SIZE+DOCK_GAP;drawIcon(g,icon("messages"),x,y,mx,my,DOCK_ICON_SIZE);drawIcon(g,icon("map"),x+step,y,mx,my,DOCK_ICON_SIZE);drawIcon(g,icon("teleport"),x+2*step,y,mx,my,DOCK_ICON_SIZE);
    }
    private void label(GuiGraphics g,String s,int x,int y,int offset){var pose=g.pose();pose.pushPose();pose.scale(LABEL_SCALE,LABEL_SCALE,1F);g.drawCenteredString(font,s,(int)((x+ICON_SIZE/2F)/LABEL_SCALE),(int)((y+ICON_SIZE+3)/LABEL_SCALE)+offset,0xFF8B949E);pose.popPose();}
    private void drawIcon(GuiGraphics g,ResourceLocation tex,int x,int y,int mx,int my,int size){if(isInside(mx,my,x,y,size))g.fill(x-2,y-2,x+size+2,y+size+2,0x44FFFFFF);g.blit(tex,x,y,0,0,size,size,size,size);}
    private String getInGameTimeString(){var mc=Minecraft.getInstance();if(mc.level==null)return "00:00";int minutes=(int)((mc.level.getDayTime()%24000L)*60*24/24000L);return String.format("%02d:%02d",(minutes/60+6)%24,minutes%60);}
    @Override public boolean mouseClicked(double mx,double my,int button){if(button!=0)return super.mouseClicked(mx,my,button);var mc=Minecraft.getInstance();var apps=apps();for(int i=0;i<apps.size();i++){int x=startX()+(i%4)*(ICON_SIZE+TOP_GAP),y=top+46+(i/4)*(ICON_SIZE+16);if(isInside(mx,my,x,y,ICON_SIZE)){mc.setScreen(apps.get(i).screen.get());return true;}}
        int y=top+PHONE_H-31,x=dockX(),step=DOCK_ICON_SIZE+DOCK_GAP;if(isInside(mx,my,x,y,DOCK_ICON_SIZE)){mc.setScreen(new PhoneMessagesScreen());return true;}if(isInside(mx,my,x+step,y,DOCK_ICON_SIZE)){if(mc.player==null||!mc.player.getPersistentData().getBoolean("minimap_unlocked"))mc.setScreen(new PhoneMapScreen());else ModNetwork.CHANNEL.sendToServer(new PacketToggleMinimap());return true;}if(isInside(mx,my,x+2*step,y,DOCK_ICON_SIZE)){mc.setScreen(new PhoneTeleportScreen());return true;}return super.mouseClicked(mx,my,button);}
    private boolean isInside(double mx,double my,int x,int y,int size){return mx>=x&&mx<x+size&&my>=y&&my<y+size;}
    @Override public boolean isPauseScreen(){return false;}
    @Override public boolean keyPressed(int keyCode,int scanCode,int modifiers){if(com.ghosts.abyss.client.ClientEvents.OPEN_PHONE.matches(keyCode,scanCode)||keyCode==69){onClose();return true;}return super.keyPressed(keyCode,scanCode,modifiers);}
}
