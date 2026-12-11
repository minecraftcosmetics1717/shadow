package com.ghosts.abyss.gui;

import com.ghosts.abyss.client.phone.PhoneCopyScreen;
import com.ghosts.abyss.yuta.ClientYutaTechniqueCache;
import net.mcreator.jujutsucraft.network.JujutsucraftModVariables;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;
import java.util.List;

/** The legacy menu links to the single permanent Copy library in the phone. */
public class YutaTab implements IMenuTab {
    private Button open;
    @Override public Component getTitle(){return Component.literal("Copy");}
    @Override public List<AbstractWidget> buildWidgets(int px,int py,int pw,int ph){
        open=Button.builder(Component.literal("Open Copy app"), b->Minecraft.getInstance().setScreen(new PhoneCopyScreen()))
                .bounds(px+(pw-126)/2,py+65,126,20).build();
        open.active=isLocalPlayerYuta();return List.of(open);
    }
    @Override public void render(GuiGraphics g,int px,int py,int pw,int ph,int mx,int my,float pt){
        var font=Minecraft.getInstance().font;int cx=px+pw/2;
        long on=ClientYutaTechniqueCache.getAll().stream().filter(ClientYutaTechniqueCache.Entry::enabled).count();
        g.drawCenteredString(font,"Manage copied abilities in the phone.",cx,py+18,0xFFE6EDF3);
        g.drawCenteredString(font,on+" / "+ClientYutaTechniqueCache.getCount()+" enabled",cx,py+34,0xFFFF00B2);
        g.drawCenteredString(font,"Disabled abilities remain learned.",cx,py+48,0xFF8B949E);
        if(open!=null)open.active=isLocalPlayerYuta();
    }
    public static boolean isLocalPlayerYuta(){
        var p=Minecraft.getInstance().player;if(p==null)return false;
        var v=p.getCapability(JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY).orElse(null);
        return v!=null&&(v.PlayerCurseTechnique==5D||v.PlayerCurseTechnique2==5D);
    }
    @Override public int getContentHeight(){return 96;}
    @Override public int borderColor(){return 0xFF2A7C8A;}
    @Override public int tabActiveColor(){return borderColor();}
    @Override public int tabHoverColor(){return 0xFF1A4C56;}
    @Override public int titleColor(){return 0xFF55DFEC;}
    @Override public int panelColor(){return 0xFF0C1418;}
}
