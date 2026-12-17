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
    private record View(SimpleDomainNetwork.Ring ring,int received,double previousRadius){
        double radius(float partial){
            double target=ring.radius();
            if(!Double.isFinite(target))target=4D;
            target=Mth.clamp(target,.1D,16D);
            return previousRadius+(target-previousRadius)*Mth.clamp(clock-received+partial,0F,1F);
        }
    }
    private static final Map<UUID,View> VIEWS=new HashMap<>();
    private static final BufferBuilder BUFFER=new BufferBuilder(65536);
    private static ClientLevel level; private static int clock,refinement=-1;
    
    private static final int SEGMENTS=128;
    private SimpleDomainVisuals(){}
    public static void refinement(int n){refinement=Mth.clamp(n,0,20);}
    public static int refinement(){return refinement;}
    private static void checkLevel(){ClientLevel current=Minecraft.getInstance().level;if(current!=level){VIEWS.clear();level=current;}}
    public static void receive(SimpleDomainNetwork.Ring p){checkLevel();if(!p.active()){VIEWS.remove(p.uuid());return;}if(level==null)return;
        if(!(level.getEntity(p.entityId()) instanceof LivingEntity e)||!e.getUUID().equals(p.uuid()))return;double next=Double.isFinite(p.radius())?Mth.clamp(p.radius(),.1D,16D):4D;
        View old=VIEWS.get(p.uuid());
        double previous=old!=null&&old.ring.entityId()==p.entityId()&&old.ring.style()==p.style()?old.radius(0F):next;
        VIEWS.put(p.uuid(),new View(p,clock,previous));}
    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent e){if(e.phase!=TickEvent.Phase.END)return;checkLevel();clock++;VIEWS.values().removeIf(v->clock-v.received>20||level==null||!(level.getEntity(v.ring.entityId()) instanceof LivingEntity living)||!living.isAlive()||!living.getUUID().equals(v.ring.uuid()));}
    @SubscribeEvent public static void logout(ClientPlayerNetworkEvent.LoggingOut e){VIEWS.clear();level=null;refinement=-1;}
    @SubscribeEvent public static void movement(MovementInputUpdateEvent e){
        if(e.getEntity()!=Minecraft.getInstance().player)return;
        View v=VIEWS.get(e.getEntity().getUUID());
        if(v!=null&&!v.ring.style()&&!v.ring.mobile()){var in=e.getInput();in.forwardImpulse=0;in.leftImpulse=0;in.jumping=false;in.up=false;in.down=false;in.left=false;in.right=false;}
    }
    @SubscribeEvent public static void hud(RenderGuiOverlayEvent.Post e){
        // Draw once, following the hotbar overlay, rather than on every GUI layer.
        if(!e.getOverlay().id().equals(new net.minecraft.resources.ResourceLocation("minecraft","hotbar")))return;
        Minecraft mc=Minecraft.getInstance();if(mc.player==null||mc.options.hideGui)return;View view=VIEWS.get(mc.player.getUUID());if(view==null||view.ring.style())return;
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
                Vec3 origin=v.ring.center();
                // Use the interpolated tracked entity position rather than jumping
                // between the five-tick server snapshots for a mastered ring.
                if(v.ring.mobile()&&level.getEntity(v.ring.entityId()) instanceof LivingEntity caster
                        &&caster.getUUID().equals(v.ring.uuid()))origin=caster.getPosition(e.getPartialTick());
                Vec3 center=origin.subtract(cam);float hp=Mth.clamp(v.ring.integrity(),0F,1F);
                float alpha=.58F+.42F*hp;double y=center.y+.035D;double radius=v.radius(e.getPartialTick());
                // Scale only the smallest rings' bands to avoid negative inner radii.
                double widthScale=Math.min(1D,radius/.5D);
                int segments=Math.max(SEGMENTS,(int)Math.ceil(radius*32D));
                for(int i=0;i<segments;i++){
                    // Small missing arc sections emerge as the barrier weakens.
                    int chunk=i/4;int pattern=(chunk*13+7)%32;
                    if(hp<.55F&&pattern<Math.round((.55F-hp)*18F))continue;
                    double a=i*Math.PI*2/segments,b=(i+1)*Math.PI*2/segments;
                    float pulse=(float)(.92D+.08D*Math.sin(a*4+clock*.10D));
                    band(matrix,center,y,a,b,radius-.25*widthScale,radius-.08*widthScale,48,134,255,0,(int)(95*alpha));
                    band(matrix,center,y,a,b,radius-.08*widthScale,radius+.08*widthScale,87,177,255,(int)(95*alpha),(int)(95*alpha));
                    band(matrix,center,y,a,b,radius-.027*widthScale,radius+.027*widthScale,185,235,255,(int)(240*alpha*pulse),(int)(240*alpha*pulse));
                    band(matrix,center,y,a,b,radius+.08*widthScale,radius+.28*widthScale,48,134,255,(int)(95*alpha),0);
                    band(matrix,center,y+.004,a,b,radius-.20*widthScale,radius-.17*widthScale,97,190,255,(int)(80*alpha),(int)(80*alpha));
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
