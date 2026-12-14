package com.ghosts.abyss.client.domain;

import com.ghosts.abyss.domain.surehit.SimpleDomainNetwork;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.MovementInputUpdateEvent;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;
import java.util.*;

@Mod.EventBusSubscriber(modid="abyss",bus=Mod.EventBusSubscriber.Bus.FORGE,value=Dist.CLIENT)
public final class SimpleDomainVisuals {
    private record View(SimpleDomainNetwork.Ring ring,int received){}
    private static final Map<UUID,View> VIEWS=new HashMap<>();
    private static final BufferBuilder BUFFER=new BufferBuilder(65536);
    private static ClientLevel level; private static int clock,refinement=-1;
    private static final double RADIUS=4D;
    private static final int SEGMENTS=128;
    private SimpleDomainVisuals(){}
    public static void refinement(int n){refinement=Mth.clamp(n,0,20);}
    public static int refinement(){return refinement;}
    private static void checkLevel(){ClientLevel current=Minecraft.getInstance().level;if(current!=level){VIEWS.clear();level=current;}}
    public static void receive(SimpleDomainNetwork.Ring p){checkLevel();if(!p.active()){VIEWS.remove(p.uuid());return;}if(level==null)return;
        if(!(level.getEntity(p.entityId()) instanceof LivingEntity e)||!e.getUUID().equals(p.uuid()))return;VIEWS.put(p.uuid(),new View(p,clock));}
    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent e){if(e.phase!=TickEvent.Phase.END)return;checkLevel();clock++;VIEWS.values().removeIf(v->clock-v.received>20||level==null||!(level.getEntity(v.ring.entityId()) instanceof LivingEntity living)||!living.isAlive()||!living.getUUID().equals(v.ring.uuid()));}
    @SubscribeEvent public static void logout(ClientPlayerNetworkEvent.LoggingOut e){VIEWS.clear();level=null;refinement=-1;}
    @SubscribeEvent public static void movement(MovementInputUpdateEvent e){if(e.getEntity()==Minecraft.getInstance().player&&VIEWS.containsKey(e.getEntity().getUUID())){var in=e.getInput();in.forwardImpulse=0;in.leftImpulse=0;in.jumping=false;in.up=false;in.down=false;in.left=false;in.right=false;}}
    @SubscribeEvent public static void hud(RenderGuiOverlayEvent.Post e){
        // Draw once, following the hotbar overlay, rather than on every GUI layer.
        if(!e.getOverlay().id().equals(new net.minecraft.resources.ResourceLocation("minecraft","hotbar")))return;
        Minecraft mc=Minecraft.getInstance();if(mc.player==null||mc.options.hideGui)return;View view=VIEWS.get(mc.player.getUUID());if(view==null)return;
        var g=e.getGuiGraphics();int cx=g.guiWidth()/2,y=g.guiHeight()-64;int w=76,x=cx-w/2;
        g.drawCenteredString(mc.font,"Simple Domain",cx,y-10,0xFFBDE9FF);g.fill(x,y,x+w,y+4,0xB020354A);
        g.fill(x,y,x+Math.round(w*Mth.clamp(view.ring.integrity(),0F,1F)),y+4,0xFF74C7FF);
        g.drawCenteredString(mc.font,view.ring.remaining()+" / "+view.ring.capacity(),cx,y+7,0xFFE6F5FF);
    }
    @SubscribeEvent public static void render(RenderLevelStageEvent e){
        if(e.getStage()!=RenderLevelStageEvent.Stage.AFTER_PARTICLES||VIEWS.isEmpty()||level!=Minecraft.getInstance().level)return;
        Vec3 cam=e.getCamera().getPosition();Matrix4f matrix=e.getPoseStack().last().pose();
        RenderSystem.enableDepthTest();RenderSystem.depthMask(false);RenderSystem.enableBlend();RenderSystem.defaultBlendFunc();RenderSystem.disableCull();RenderSystem.setShader(GameRenderer::getPositionColorShader);RenderSystem.setShaderColor(1,1,1,1);
        try{BUFFER.begin(VertexFormat.Mode.QUADS,DefaultVertexFormat.POSITION_COLOR);
            for(View v:VIEWS.values()){
                Vec3 center=v.ring.center().subtract(cam);float hp=Mth.clamp(v.ring.integrity(),0F,1F);
                float alpha=.58F+.42F*hp;double y=center.y+.035D;
                for(int i=0;i<SEGMENTS;i++){
                    // Small missing arc sections emerge as the barrier weakens; the anchor never follows the camera.
                    int chunk=i/4;int pattern=(chunk*13+7)%32;
                    if(hp<.55F&&pattern<Math.round((.55F-hp)*18F))continue;
                    double a=i*Math.PI*2/SEGMENTS,b=(i+1)*Math.PI*2/SEGMENTS;
                    float pulse=(float)(.92D+.08D*Math.sin(a*4+clock*.10D));
                    band(matrix,center,y,a,b,RADIUS-.25,RADIUS-.08,48,134,255,0,(int)(95*alpha));
                    band(matrix,center,y,a,b,RADIUS-.08,RADIUS+.08,87,177,255,(int)(95*alpha),(int)(95*alpha));
                    band(matrix,center,y,a,b,RADIUS-.027,RADIUS+.027,185,235,255,(int)(240*alpha*pulse),(int)(240*alpha*pulse));
                    band(matrix,center,y,a,b,RADIUS+.08,RADIUS+.28,48,134,255,(int)(95*alpha),0);
                    band(matrix,center,y+.004,a,b,RADIUS-.20,RADIUS-.17,97,190,255,(int)(80*alpha),(int)(80*alpha));
                }
            }
            BufferUploader.drawWithShader(BUFFER.end());
        } finally {RenderSystem.depthMask(true);RenderSystem.enableCull();RenderSystem.disableBlend();RenderSystem.defaultBlendFunc();RenderSystem.setShaderColor(1,1,1,1);}
    }
    private static void band(Matrix4f m,Vec3 c,double y,double a,double b,double inner,double outer,int r,int g,int bl,int ia,int oa){
        vertex(m,c,y,a,inner,r,g,bl,ia);vertex(m,c,y,b,inner,r,g,bl,ia);vertex(m,c,y,b,outer,r,g,bl,oa);vertex(m,c,y,a,outer,r,g,bl,oa);
    }
    private static void vertex(Matrix4f m,Vec3 c,double y,double angle,double radius,int r,int g,int b,int a){BUFFER.vertex(m,(float)(c.x+Math.cos(angle)*radius),(float)y,(float)(c.z+Math.sin(angle)*radius)).color(r,g,b,a).endVertex();}
}
