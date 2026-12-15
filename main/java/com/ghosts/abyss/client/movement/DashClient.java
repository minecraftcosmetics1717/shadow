package com.ghosts.abyss.client.movement;

import com.ghosts.abyss.client.VesselRenderContext;
import com.ghosts.abyss.movement.dash.DashNetwork;
import com.ghosts.abyss.movement.dash.DashLandingGuard;
import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import net.mcreator.jujutsucraft.init.JujutsucraftModKeyMappings;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.settings.KeyConflictContext;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;
import org.lwjgl.glfw.GLFW;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** White, tapered, world-space wind ribbons; no particle textures or camera rotation changes. */
@Mod.EventBusSubscriber(modid="abyss",bus=Mod.EventBusSubscriber.Bus.FORGE,value=Dist.CLIENT)
public final class DashClient {
    public static final KeyMapping DASH=new KeyMapping("Dash",KeyConflictContext.IN_GAME,InputConstants.Type.KEYSYM,GLFW.GLFW_KEY_LEFT_ALT,"key.categories.abyss");
    private static final BufferBuilder BUFFER=new BufferBuilder(65536);
    private static final Map<UUID,Trail> TRAILS=new HashMap<>();
    private static final int FADE_TICKS=5, SEGMENTS=24;
    private static ClientLevel level;
    private static int clock,cooldownEnd,cooldownLength=100;
    private static boolean down,nativeUnbound;
    private DashClient(){}
    private static final class Trail {
        final int entityId,started,expectedEnd;
        final Vec3 direction,side;
        int end=-1;
        Vec3 last;
        Trail(DashNetwork.Pose p,Vec3 center){entityId=p.entityId();started=clock;expectedEnd=clock+Math.max(1,p.ticks())+2;direction=p.direction().normalize();side=new Vec3(direction.z,0,-direction.x);last=center;}
        boolean active(){return end<0&&clock<expectedEnd;}
    }
    @Mod.EventBusSubscriber(modid="abyss",bus=Mod.EventBusSubscriber.Bus.MOD,value=Dist.CLIENT)
    public static final class Registration {
        @SubscribeEvent public static void register(RegisterKeyMappingsEvent e){e.register(DASH);}
    }
    private static void syncLevel(){ClientLevel current=Minecraft.getInstance().level;if(current!=level){TRAILS.clear();level=current;}}
    public static void receive(DashNetwork.Pose p){
        syncLevel();if(level==null)return;
        if(!p.active()){Trail old=TRAILS.get(p.uuid());if(old!=null&&old.entityId==p.entityId()&&old.end<0)old.end=clock;return;}
        Entity entity=level.getEntity(p.entityId());if(entity==null||!entity.getUUID().equals(p.uuid()))return;
        if(p.direction().horizontalDistanceSqr()<.5D)return;
        TRAILS.put(p.uuid(),new Trail(p,entity.position()));
        if(entity==Minecraft.getInstance().player)DashLandingGuard.begin(entity);
    }
    public static void velocity(DashNetwork.HorizontalMotion packet){
        Minecraft mc=Minecraft.getInstance();
        if(mc.player==null||mc.level==null||!mc.player.isAlive()||mc.player.isSpectator()
                ||mc.player.getId()!=packet.entityId()||!mc.player.getUUID().equals(packet.uuid())
                ||!Double.isFinite(packet.x())||!Double.isFinite(packet.z()))return;
        Vec3 current=mc.player.getDeltaMovement();
        mc.player.setDeltaMovement(packet.x(),current.y,packet.z());
    }
    public static void cooldown(DashNetwork.Cooldown p){cooldownEnd=clock+Math.max(0,p.remaining());cooldownLength=Math.max(1,p.total());}
    /** JC's existing backstep icon and nearby guard/double jump/flight overlays remain intact. */
    public static String cooldownText(){int ready=Mth.clamp((int)Math.floor(5D*(1D-Math.max(0,cooldownEnd-clock)/(double)cooldownLength)),0,5);return "§l§f"+"■".repeat(ready)+"§7"+"□".repeat(5-ready);}
    private static boolean localActive(Minecraft mc){if(mc.player==null)return false;Trail t=TRAILS.get(mc.player.getUUID());return t!=null&&t.active();}
    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent e){
        if(e.phase!=TickEvent.Phase.END)return;
        Minecraft mc=Minecraft.getInstance();syncLevel();
        // The native key defaults to S (the same key as walking backward). Retire that binding
        // after options have loaded so it cannot conflict with the new directional input.
        if(!nativeUnbound&&mc.options!=null){JujutsucraftModKeyMappings.KEY_BACKSTEP.setKey(InputConstants.UNKNOWN);KeyMapping.resetMapping();nativeUnbound=true;}
        if(mc.level==null||mc.player==null||mc.getConnection()==null){down=false;return;}
        if(!mc.isPaused())clock++;
        DashLandingGuard.observe(mc.player);
        TRAILS.entrySet().removeIf(entry->{Trail t=entry.getValue();Entity entity=level.getEntity(t.entityId);if(entity==null||!entity.getUUID().equals(entry.getKey())||!entity.isAlive())return true;
            if(t.end<0){t.last=entity.position();if(clock>=t.expectedEnd)t.end=clock;}
            return t.end>=0&&clock-t.end>=FADE_TICKS;});
        boolean pressed=DASH.isDown();
        if(pressed&&!down&&mc.screen==null&&!mc.player.isSpectator()&&mc.player.isAlive()&&!VesselRenderContext.isViewing()&&!localActive(mc)&&clock>=cooldownEnd){
            int f=(mc.options.keyUp.isDown()?1:0)-(mc.options.keyDown.isDown()?1:0);
            int l=(mc.options.keyLeft.isDown()?1:0)-(mc.options.keyRight.isDown()?1:0);
            DashNetwork.request(f,l);
        }
        down=pressed;
    }
    // Leave vanilla movement input untouched. Clearing forwardImpulse during a dash
    // made LocalPlayer drop sprint even when the sprint/forward keys were still held.
    @SubscribeEvent public static void logout(ClientPlayerNetworkEvent.LoggingOut e){TRAILS.clear();level=null;clock=0;cooldownEnd=0;cooldownLength=100;down=false;}
    @SubscribeEvent public static void render(RenderLevelStageEvent e){
        if(e.getStage()!=RenderLevelStageEvent.Stage.AFTER_PARTICLES||TRAILS.isEmpty()||level==null||level!=Minecraft.getInstance().level)return;
        Vec3 camera=e.getCamera().getPosition();Matrix4f matrix=e.getPoseStack().last().pose();float partial=e.getPartialTick();
        RenderSystem.enableDepthTest();RenderSystem.depthMask(false);RenderSystem.enableBlend();RenderSystem.defaultBlendFunc();RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);RenderSystem.setShaderColor(1,1,1,1);
        try{
            BUFFER.begin(VertexFormat.Mode.QUADS,DefaultVertexFormat.POSITION_COLOR);
            for(var entry:TRAILS.entrySet()){
                Trail t=entry.getValue();Entity entity=level.getEntity(t.entityId);if(entity==null||!entity.getUUID().equals(entry.getKey()))continue;
                float fade=t.end<0?1F:Mth.clamp(1F-(clock-t.end+partial)/FADE_TICKS,0F,1F);
                if(fade<=0)continue;
                // Follow actual entity motion while active; after stopping the wind fades in world space.
                Vec3 center=t.end<0?entity.getPosition(partial):t.last;
                double age=Math.max(0,clock-t.started+partial);
                double length=Math.min(2.75D,.72D+age*.96D)*(1D+.15D*(1D-fade));
                Vec3 origin=center.subtract(camera);
                // Broad low and mid-body swept crescents, layered with short narrow white streamlines.
                for(int sign:new int[]{-1,1}){
                    ribbon(matrix,origin,t,length,sign,.47D,.45D,.25D,.90F*fade,0D);
                    ribbon(matrix,origin,t,length*.86D,sign,.85D,.56D,.16D,.70F*fade,.18D);
                    ribbon(matrix,origin,t,length*.68D,sign,1.14D,.34D,.065D,.75F*fade,.35D);
                    ribbon(matrix,origin,t,length*1.12D,sign,.22D,.78D,.075D,.48F*fade,.46D);
                }
            }
            BufferUploader.drawWithShader(BUFFER.end());
        }finally{RenderSystem.depthMask(true);RenderSystem.enableCull();RenderSystem.disableBlend();RenderSystem.defaultBlendFunc();RenderSystem.setShaderColor(1,1,1,1);}
    }
    private static Vec3 point(Vec3 origin,Trail t,double u,double length,int sign,double height,double spread,double lag){
        // Tail widens away from the caster. The curved head wraps toward the forward direction.
        double side=sign*(spread+.38D*Math.sin(u*Math.PI*.82D));
        return origin.add(t.direction.scale(.25D-lag-u*length)).add(t.side.scale(side)).add(0,height+.16D*Math.sin(u*Math.PI),0);
    }
    private static double width(double u,double max){return max*Math.pow(Math.sin(Math.PI*u),.72D)*(1D-.35D*u);}
    private static int alpha(double u,float opacity){return (int)(240D*opacity*Math.pow(Math.sin(Math.PI*u),.55D)*(1D-.60D*u));}
    private static void ribbon(Matrix4f m,Vec3 o,Trail t,double length,int sign,double height,double spread,double w,float opacity,double lag){
        // Slanted cross-section catches both eye-level and top-down views, like the melee trail mesh.
        Vec3 cross=t.side.scale(sign*.82D).add(0,.57D,0).normalize();
        for(int i=0;i<SEGMENTS;i++){
            double a=i/(double)SEGMENTS,b=(i+1D)/SEGMENTS;
            Vec3 p=point(o,t,a,length,sign,height,spread,lag),q=point(o,t,b,length,sign,height,spread,lag);
            double wa=width(a,w),wb=width(b,w);int aa=alpha(a,opacity),ab=alpha(b,opacity);
            band(m,p,q,cross,wa,wb,-1D,-.27D,0,0,aa,ab,238,245,255);
            band(m,p,q,cross,wa,wb,-.27D,.27D,aa,ab,aa,ab,255,255,255);
            band(m,p,q,cross,wa,wb,.27D,1D,aa,ab,0,0,238,245,255);
        }
    }
    private static void band(Matrix4f m,Vec3 p,Vec3 q,Vec3 cross,double wa,double wb,double from,double to,int pa,int qa,int pb,int qb,int r,int g,int b){
        vertex(m,p.add(cross.scale(wa*from)),r,g,b,pa);vertex(m,q.add(cross.scale(wb*from)),r,g,b,qa);
        vertex(m,q.add(cross.scale(wb*to)),r,g,b,qb);vertex(m,p.add(cross.scale(wa*to)),r,g,b,pb);
    }
    private static void vertex(Matrix4f m,Vec3 p,int r,int g,int b,int a){BUFFER.vertex(m,(float)p.x,(float)p.y,(float)p.z).color(r,g,b,a).endVertex();}
}
