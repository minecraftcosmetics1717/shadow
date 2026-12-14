package com.ghosts.abyss.client.combat.chain;

import com.ghosts.abyss.combat.chain.ChainController;
import com.ghosts.abyss.combat.chain.ChainNetwork;
import com.ghosts.abyss.mixin.client.NpcChainRenderAccess;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.mcreator.jujutsucraft.entity.FushiguroTojiEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** The same chain geometry as the player renderer, with native GeckoLib NPC poses. */
@Mod.EventBusSubscriber(modid="abyss",bus=Mod.EventBusSubscriber.Bus.FORGE,value=Dist.CLIENT)
public final class NpcChainVisuals {
    private NpcChainVisuals(){}
    private static final ResourceLocation LINK=new ResourceLocation("jujutsucraftv","textures/item/chain_of_a_thousand_miles.png");
    private static final ResourceLocation FALLBACK=new ResourceLocation("minecraft","textures/block/iron_block.png");
    private static final Map<UUID,View> VIEWS=new HashMap<>();
    private static final List<Trail> TRAILS=new ArrayList<>();
    private static final BufferBuilder TRAIL_BUFFER=new BufferBuilder(32768);
    private static ClientLevel level;
    private static int clock;
    private record View(FushiguroTojiEntity owner,Vec3[] previous,Vec3[] current,int received){}
    private record Trail(Vec3[] previous,Vec3[] current,int received){}
    private static void checkLevel(){
        ClientLevel next=Minecraft.getInstance().level;
        if(level!=next){VIEWS.clear();TRAILS.clear();clock=0;level=next;}
    }
    public static boolean receive(ChainNetwork.Pose p){
        checkLevel();
        if(!p.active())return VIEWS.remove(p.uuid())!=null;
        if(level==null||!(level.getEntity(p.entityId()) instanceof FushiguroTojiEntity toji)||!toji.getUUID().equals(p.uuid()))return false;
        if(p.nodes().length!=ChainController.SEGMENTS+1)return true;
        View old=VIEWS.get(p.uuid());
        Vec3[] previous=p.nodes().clone();
        if(old!=null&&old.owner==toji)previous=old.current;
        else Arrays.fill(previous,p.nodes()[0]);
        if(p.sweeping()&&old!=null&&old.owner==toji&&previous[0].distanceToSqr(p.nodes()[0])<=9D)
            TRAILS.add(new Trail(previous,p.nodes(),clock));
        VIEWS.put(p.uuid(),new View(toji,previous,p.nodes(),clock));
        return true;
    }
    public static boolean isDeployed(ItemStack stack){
        checkLevel();if(stack.isEmpty())return false;
        for(View v:VIEWS.values())if(v.owner.isAlive()&&v.owner.getMainHandItem()==stack)return true;
        return false;
    }
    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent e){
        if(e.phase!=TickEvent.Phase.END)return;checkLevel();
        if(level==null||Minecraft.getInstance().isPaused())return;clock++;
        TRAILS.removeIf(t->clock-t.received>ChainVisuals.TRAIL_TICKS+1);
        VIEWS.values().removeIf(v->clock-v.received>20||!v.owner.isAlive()||level.getEntity(v.owner.getId())!=v.owner);
    }
    @SubscribeEvent public static void logout(ClientPlayerNetworkEvent.LoggingOut e){VIEWS.clear();TRAILS.clear();level=null;clock=0;}
    @SubscribeEvent public static void render(RenderLevelStageEvent e){
        if(e.getStage()!=RenderLevelStageEvent.Stage.AFTER_PARTICLES||level==null||level!=Minecraft.getInstance().level||(VIEWS.isEmpty()&&TRAILS.isEmpty()))return;
        Minecraft mc=Minecraft.getInstance();Vec3 camera=e.getCamera().getPosition();PoseStack pose=e.getPoseStack();
        RenderType links=RenderType.entityCutoutNoCull(mc.getResourceManager().getResource(LINK).isPresent()?LINK:FALLBACK);
        var buffers=NpcChainRenderAccess.abyss$buffers();
        try{
            for(View v:VIEWS.values()){
                double t=Math.max(0D,Math.min(1D,Math.max(0,clock-v.received-1)+e.getPartialTick()));
                Vec3[] nodes=new Vec3[v.current.length];double total=0D;
                for(int i=0;i<nodes.length;i++){nodes[i]=v.previous[i].lerp(v.current[i],t);if(i>0)total+=nodes[i-1].distanceTo(nodes[i]);}
                if(total<.015D)continue;
                double reserved=Math.min(ChainVisuals.SPEAR_VISUAL_LENGTH,total*.8D),chainLength=total-reserved,travelled=0D;
                var out=buffers.getBuffer(links);
                for(int i=0;i<nodes.length-1&&travelled<chainLength;i++){
                    Vec3 a=nodes[i],d=nodes[i+1].subtract(a);double len=d.length();if(len<1E-5D)continue;
                    Vec3 forward=d.scale(1D/len);
                    int first=(int)Math.ceil(travelled/ChainVisuals.LINK_SPACING);
                    for(int j=first;j*ChainVisuals.LINK_SPACING<Math.min(travelled+len,chainLength);j++){
                        Vec3 center=a.add(forward.scale(j*ChainVisuals.LINK_SPACING-travelled));
                        NpcChainRenderAccess.abyss$drawLink(out,pose.last(),camera,center,forward,(j&1)==1,LevelRenderer.getLightColor(level,BlockPos.containing(center)));
                    }
                    travelled+=len;
                }
                if(reserved>.025D){Vec3 anchor=pointAt(nodes,chainLength),end=nodes[nodes.length-1];
                    if(anchor.distanceToSqr(end)>1E-6D)NpcChainRenderAccess.abyss$drawSpear(pose,camera,anchor,end);}
            }
        }finally{buffers.endBatch();}
        drawTrails(pose,camera,e.getPartialTick());
    }
    private static Vec3 pointAt(Vec3[] nodes,double distance){
        for(int i=0;i<nodes.length-1;i++){
            double len=nodes[i].distanceTo(nodes[i+1]);if(len<1E-6D)continue;
            if(distance<=len)return nodes[i].lerp(nodes[i+1],Math.max(0D,distance)/len);distance-=len;
        }return nodes[nodes.length-1];
    }
    private static void drawTrails(PoseStack pose,Vec3 camera,float partial){
        if(TRAILS.isEmpty())return;
        RenderSystem.enableDepthTest();RenderSystem.depthMask(false);RenderSystem.enableBlend();RenderSystem.defaultBlendFunc();RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);RenderSystem.setShaderColor(1F,1F,1F,1F);
        try{
            TRAIL_BUFFER.begin(VertexFormat.Mode.QUADS,DefaultVertexFormat.POSITION_COLOR);
            for(Trail trail:TRAILS){
                float age=Math.max(0F,clock-trail.received-1+partial),progress=Math.min(1F,age);
                float alpha=ChainVisuals.TRAIL_OPACITY*(1F-Math.min(1F,age/ChainVisuals.TRAIL_TICKS));if(alpha<.001F)continue;
                for(int i=0;i<trail.current.length-1;i++){
                    Vec3 a=trail.previous[i],b=trail.previous[i+1],c=b.lerp(trail.current[i+1],progress),d=a.lerp(trail.current[i],progress);
                    Vec3 tangent=b.subtract(a).add(c.subtract(d)).normalize(),motion=d.subtract(a).add(c.subtract(b)).scale(.5D);
                    if(tangent.lengthSqr()<1E-8D||motion.subtract(tangent.scale(motion.dot(tangent))).length()<.035D)continue;
                    float opacity=alpha*(.35F+.65F*(float)Math.sin(Math.PI*(i+.5D)/(trail.current.length-1)));
                    vertex(pose,camera,a,218,232,255,0F);vertex(pose,camera,b,218,232,255,0F);
                    vertex(pose,camera,c,218,232,255,opacity);vertex(pose,camera,d,218,232,255,opacity);
                    vertex(pose,camera,a.lerp(d,.80D),245,248,255,0F);vertex(pose,camera,b.lerp(c,.80D),245,248,255,0F);
                    vertex(pose,camera,c,245,248,255,opacity);vertex(pose,camera,d,245,248,255,opacity);
                }
            }
            BufferUploader.drawWithShader(TRAIL_BUFFER.end());
        }finally{RenderSystem.depthMask(true);RenderSystem.enableCull();RenderSystem.disableBlend();RenderSystem.defaultBlendFunc();RenderSystem.setShaderColor(1F,1F,1F,1F);}
    }
    private static void vertex(PoseStack pose,Vec3 camera,Vec3 p,int r,int g,int b,float a){
        Vec3 v=p.subtract(camera);TRAIL_BUFFER.vertex(pose.last().pose(),(float)v.x,(float)v.y,(float)v.z).color(r,g,b,Math.max(0,Math.min(255,Math.round(a*255F)))).endVertex();
    }
}
