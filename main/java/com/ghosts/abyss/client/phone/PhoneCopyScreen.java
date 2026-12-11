package com.ghosts.abyss.client.phone;

import com.ghosts.abyss.client.ClientEvents;
import com.ghosts.abyss.gui.YutaTab;
import com.ghosts.abyss.network.*;
import com.ghosts.abyss.technique.TechniqueImprintCatalog;
import com.ghosts.abyss.yuta.ClientYutaTechniqueCache;
import net.mcreator.jujutsucraft.init.JujutsucraftModMobEffects;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import java.util.*;

/** One permanent library, grouped by technique. Display grouping never changes the stored index. */
public class PhoneCopyScreen extends Screen {
    private static final ResourceLocation PHONE_BG = new ResourceLocation("abyss", "textures/gui/phone/phone_bg.png");
    private static final ResourceLocation ICON_MESSAGES = new ResourceLocation("abyss", "textures/gui/phone/icon_messages.png");
    private static final ResourceLocation ICON_MAP = new ResourceLocation("abyss", "textures/gui/phone/icon_map.png");
    private static final ResourceLocation ICON_TELEPORT = new ResourceLocation("abyss", "textures/gui/phone/icon_teleport.png");
    private static final int PHONE_W=140,PHONE_H=240,DOCK_SIZE=24,DOCK_GAP=8;
    private static final int PINK=0xFFFF00B2,HOVER=0xFFFF66D4,CARD=0xFF110511,TEXT=0xFFE6EDF3,MUTED=0xFF8B949E,DISABLED=0xFF30363D,ON=0xFF216E4E;
    private int left,top,contentTop,contentBottom,scrollOffset,contentHeight;
    private int renameIndex=-1;
    private EditBox renameField;
    private final Set<Integer> collapsed=new HashSet<>();
    private final List<Hitbox> buttons=new ArrayList<>();
    public PhoneCopyScreen(){super(Component.literal("Copy"));}
    @Override protected void init(){
        left=(width-PHONE_W)/2;top=(height-PHONE_H)/2;contentTop=top+42;contentBottom=top+PHONE_H-36;
        renameIndex=-1;
        renameField=new EditBox(font,left+14,contentTop,PHONE_W-42,12,Component.literal("Rename ability"));
        renameField.setMaxLength(50);renameField.setTextColor(TEXT);renameField.visible=false;addRenderableWidget(renameField);
    }
    private static String groupName(int ct){
        var entry=TechniqueImprintCatalog.find(ct);
        if(ct==2)return "Limitless";
        if(ct==6)return "Ten Shadows";
        if(ct==15)return "Idle Transfiguration";
        if(entry==null)return "Technique "+ct;
        return entry.displayName().replaceFirst("^Imprint of ","");
    }
    private boolean locked(){
        var p=Minecraft.getInstance().player;
        // Domain effect is synced; the server performs the definitive ownership/charge check.
        return p!=null && (p.getPersistentData().getDouble("skill")==520D
                || (p.hasEffect(JujutsucraftModMobEffects.DOMAIN_EXPANSION.get()) && YutaTab.isLocalPlayerYuta()));
    }
    @Override public void render(GuiGraphics g,int mx,int my,float partialTick){
        renderBackground(g);g.blit(PHONE_BG,left,top,0,0,PHONE_W,PHONE_H,PHONE_W,PHONE_H);
        PhoneMessageUi.signal(g,left,top);g.drawString(font,getTime(),left+8,top+10,TEXT,false);
        g.drawCenteredString(font,"Copy",left+PHONE_W/2,top+28,TEXT);
        buttons.clear();renameField.visible=false;
        var entries=ClientYutaTechniqueCache.getAll();
        if(renameIndex>=entries.size())cancelRename();
        int x=left+10,w=PHONE_W-20,cx=left+PHONE_W/2,y=contentTop+4-scrollOffset;
        g.enableScissor(left+4,contentTop,left+PHONE_W-4,contentBottom);
        if(!YutaTab.isLocalPlayerYuta()){
            card(g,x,y,w,38);g.drawCenteredString(font,"Copy CT required",cx,y+8,PINK);small(g,"Obtain Copy (CT 5)",cx,y+22,MUTED,.8f);y+=44;
        }else{
            var p=Minecraft.getInstance().player;
            boolean acquisition=p!=null&&!p.getPersistentData().getBoolean("jslop_disable_copy");
            boolean lock=locked();int selected=ClientYutaTechniqueCache.getDomainIdx();
            long enabled=entries.stream().filter(ClientYutaTechniqueCache.Entry::enabled).count();
            card(g,x,y,w,43);small(g,"Copy Acquisition",cx,y+5,PINK,.85f);
            small(g,"Feed technique loot to Rika",cx,y+16,MUTED,.72f);
            button(g,mx,my,x+6,y+27,w-12,12,acquisition?"Drops: ON":"Drops: OFF",true,acquisition?ON:PINK,()->ModNetwork.CHANNEL.sendToServer(new PacketToggleCopyOnHit()));y+=49;
            card(g,x,y,w,lock?38:29);small(g,"Abilities: "+enabled+" / "+entries.size()+" enabled",cx,y+5,TEXT,.8f);
            small(g,selected>=0&&selected<entries.size()?"Sure-hit: "+shorten(entries.get(selected).name(),108):"Sure-hit: None",cx,y+16,PINK,.75f);
            if(lock)small(g,"Locked during domain",cx,y+26,MUTED,.73f);y+=lock?44:35;
            if(entries.isEmpty()){card(g,x,y,w,25);small(g,"No copied abilities yet",cx,y+9,MUTED,.8f);y+=31;}
            Map<Integer,List<Integer>> groups=new TreeMap<>();
            for(int i=0;i<entries.size();i++)groups.computeIfAbsent((int)entries.get(i).skill()/100,k->new ArrayList<>()).add(i);
            for(var group:groups.entrySet()){
                int ct=group.getKey();var indices=group.getValue();boolean closed=collapsed.contains(ct);
                int n=0;for(int i:indices)if(entries.get(i).enabled())n++;
                int groupHeight=25+(closed?0:32*indices.size()+3);
                card(g,x,y,w,groupHeight);
                small(g,shorten(groupName(ct),145),cx,y+4,PINK,.82f);
                small(g,(closed?"+  ":"-  ")+n+" / "+indices.size()+" enabled",cx,y+15,MUTED,.73f);
                if(y>=contentTop&&y+25<=contentBottom)buttons.add(new Hitbox(x,y,w,25,()->{if(!collapsed.add(ct))collapsed.remove(ct);cancelRename();}));
                y+=25;
                if(closed){y+=6;continue;}
                for(int i:indices){
                    final int index=i;var e=entries.get(i);boolean on=e.enabled(),sure=selected==i;
                    g.fill(x+5,y,x+w-5,y+1,0xFF590037);
                    small(g,shorten(e.name(),140),cx,y+4,sure?PINK:on?TEXT:MUTED,.82f);
                    if(renameIndex==i&&!lock){
                        if(y+17>=contentTop&&y+29<=contentBottom){renameField.setX(x+5);renameField.setY(y+17);renameField.setWidth(w-37);renameField.visible=true;}
                        button(g,mx,my,x+w-30,y+17,25,12,"Save",true,PINK,this::saveRename);
                    }else{
                        button(g,mx,my,x+5,y+17,32,12,on?"ON":"OFF",!lock,on?ON:DISABLED,()->ModNetwork.CHANNEL.sendToServer(new PacketSetYutaAbilityEnabled(index,!on)));
                        button(g,mx,my,x+39,y+17,53,12,sure?"Sure-hit":"Set sure-hit",!lock&&on&&!sure,PINK,()->ModNetwork.CHANNEL.sendToServer(new PacketYutaDomainSelect(index)));
                        button(g,mx,my,x+94,y+17,21,12,"Edit",!lock,PINK,()->startRename(index,e.name()));
                    }
                    y+=32;
                }
                y+=9;
            }
        }
        contentHeight=y+scrollOffset-contentTop+8;
        scrollOffset=Math.min(scrollOffset,Math.max(0,contentHeight-(contentBottom-contentTop)));
        g.disableScissor();drawDock(g,mx,my);
        if(renameField.visible){g.enableScissor(left+4,contentTop,left+PHONE_W-4,contentBottom);renameField.render(g,mx,my,partialTick);g.disableScissor();}
    }
    private void card(GuiGraphics g,int x,int y,int w,int h){g.fill(x,y,x+w,y+h,CARD);g.fill(x,y,x+w,y+1,PINK);g.fill(x,y+h-1,x+w,y+h,PINK);g.fill(x,y,x+1,y+h,PINK);g.fill(x+w-1,y,x+w,y+h,PINK);}
    private void button(GuiGraphics g,int mx,int my,int x,int y,int w,int h,String label,boolean enabled,int color,Runnable action){
        g.fill(x,y,x+w,y+h,!enabled?DISABLED:inside(mx,my,x,y,w,h)?HOVER:color);small(g,label,x+w/2,y+3,TEXT,.70f);
        if(enabled&&y>=contentTop&&y+h<=contentBottom)buttons.add(new Hitbox(x,y,w,h,action));
    }
    private void small(GuiGraphics g,String text,int x,int y,int color,float scale){var pose=g.pose();pose.pushPose();pose.scale(scale,scale,1);g.drawCenteredString(font,text,(int)(x/scale),(int)(y/scale),color);pose.popPose();}
    private String shorten(String text,int max){return font.width(text)<=max?text:font.plainSubstrByWidth(text,max-font.width("..."))+"...";}
    private void startRename(int index,String name){renameIndex=index;renameField.setValue(name);renameField.setFocused(true);setFocused(renameField);}
    private void saveRename(){if(renameIndex>=0&&!locked()){String s=renameField.getValue().strip();if(!s.isEmpty())ModNetwork.CHANNEL.sendToServer(new PacketRenameYutaTechnique(renameIndex,s));}cancelRename();}
    private void cancelRename(){renameIndex=-1;if(renameField!=null){renameField.setFocused(false);renameField.visible=false;}setFocused(null);}
    @Override public boolean mouseScrolled(double mx,double my,double delta){if(!inside(mx,my,left+4,contentTop,PHONE_W-8,contentBottom-contentTop))return false;scrollOffset=Math.max(0,Math.min(Math.max(0,contentHeight-(contentBottom-contentTop)),scrollOffset-(int)(delta*15)));return true;}
    @Override public boolean mouseClicked(double mx,double my,int button){
        if(button!=0)return super.mouseClicked(mx,my,button);
        if(renameField.visible&&inside(mx,my,renameField.getX(),renameField.getY(),renameField.getWidth(),renameField.getHeight()))return super.mouseClicked(mx,my,button);
        for(Hitbox h:buttons)if(inside(mx,my,h.x(),h.y(),h.w(),h.h())){h.action().run();return true;}
        int dy=top+PHONE_H-31,dx=left+(PHONE_W-(3*DOCK_SIZE+2*DOCK_GAP))/2;
        if(inside(mx,my,dx,dy,DOCK_SIZE,DOCK_SIZE)){Minecraft.getInstance().setScreen(new PhoneMessagesScreen());return true;}
        if(inside(mx,my,dx+DOCK_SIZE+DOCK_GAP,dy,DOCK_SIZE,DOCK_SIZE)){
            var p=Minecraft.getInstance().player;if(p==null||!p.getPersistentData().getBoolean("minimap_unlocked"))Minecraft.getInstance().setScreen(new PhoneMapScreen());else ModNetwork.CHANNEL.sendToServer(new PacketToggleMinimap());return true;
        }
        if(inside(mx,my,dx+2*(DOCK_SIZE+DOCK_GAP),dy,DOCK_SIZE,DOCK_SIZE)){Minecraft.getInstance().setScreen(new PhoneTeleportScreen());return true;}
        return super.mouseClicked(mx,my,button);
    }
    private void drawDock(GuiGraphics g,int mx,int my){int y=top+PHONE_H-31,x=left+(PHONE_W-(3*DOCK_SIZE+2*DOCK_GAP))/2;dock(g,ICON_MESSAGES,x,y,mx,my);dock(g,ICON_MAP,x+DOCK_SIZE+DOCK_GAP,y,mx,my);dock(g,ICON_TELEPORT,x+2*(DOCK_SIZE+DOCK_GAP),y,mx,my);}
    private void dock(GuiGraphics g,ResourceLocation tex,int x,int y,int mx,int my){if(inside(mx,my,x,y,DOCK_SIZE,DOCK_SIZE))g.fill(x-2,y-2,x+DOCK_SIZE+2,y+DOCK_SIZE+2,0x44FFFFFF);g.blit(tex,x,y,0,0,DOCK_SIZE,DOCK_SIZE,DOCK_SIZE,DOCK_SIZE);}
    private boolean inside(double mx,double my,int x,int y,int w,int h){return mx>=x&&mx<x+w&&my>=y&&my<y+h;}
    private String getTime(){var mc=Minecraft.getInstance();if(mc.level==null)return "00:00";long m=(mc.level.getDayTime()%24000L)*1440L/24000L;return String.format("%02d:%02d",(m/60+6)%24,m%60);}
    @Override public boolean keyPressed(int key,int scanCode,int modifiers){if(renameIndex>=0){if(key==257||key==335){saveRename();return true;}if(key==256){cancelRename();return true;}return super.keyPressed(key,scanCode,modifiers);}if(key==256||key==69||ClientEvents.OPEN_PHONE.matches(key,scanCode)){Minecraft.getInstance().setScreen(new PhoneScreen());return true;}return super.keyPressed(key,scanCode,modifiers);}
    @Override public boolean isPauseScreen(){return false;}
    private record Hitbox(int x,int y,int w,int h,Runnable action){}
}
