package com.ghosts.abyss.client.combat.chain;

import com.ghosts.abyss.combat.chain.ChainNetwork;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.renderer.GameRenderer;
import java.util.ArrayList;
import java.util.List;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** World-space chain using installed JV link texture and JC spear model. Visual snapshots and short sweep wakes. */
@Mod.EventBusSubscriber(modid = "abyss", bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class ChainVisuals {
    private static final MultiBufferSource.BufferSource BUFFERS = MultiBufferSource.immediate(new BufferBuilder(65536));
    private static final ResourceLocation JV_LINK = new ResourceLocation("jujutsucraftv", "textures/item/chain_of_a_thousand_miles.png");
    private static final ResourceLocation FALLBACK_LINK = new ResourceLocation("minecraft", "textures/block/iron_block.png");
    private static final ResourceLocation JC_SPEAR = new ResourceLocation("jujutsucraft", "inverted_spear_of_heaven");
    // JV uses squared links with overlapping, alternately rotated sections.
    public static final double LINK_SPACING = .15D;
    public static final double LINK_LENGTH = .225D;
    public static final double LINK_WIDTH = .12D;
    public static final double LINK_THICKNESS = .026D;
    public static final double SPEAR_VISUAL_LENGTH = .95D;
    private static ItemStack spearVisual = ItemStack.EMPTY;
    private static final Map<UUID, View> VIEWS = new HashMap<>();
    private static final List<Trail> TRAILS = new ArrayList<>();
    private static final BufferBuilder TRAIL_BUFFER = new BufferBuilder(32768);
    public static final int TRAIL_TICKS = 5;
    public static final float TRAIL_OPACITY = .72F;
    private record Trail(Vec3[] previous, Vec3[] current, int received, boolean combined) {}
    private static ClientLevel level;
    private static int clock;
    private ChainVisuals() {}
    private record View(Player owner, Vec3[] previous, Vec3[] current, boolean combined, int received) {}

    private static void checkLevel() {
        ClientLevel current = Minecraft.getInstance().level;
        if (level != current) { ChainHoldingAnimation.clear(); VIEWS.clear(); TRAILS.clear(); level = current; }
    }
    public static void receive(ChainNetwork.Pose p) {
        checkLevel();
        if (!p.active()) { VIEWS.remove(p.uuid()); ChainHoldingAnimation.stop(p.uuid()); return; }
        if (level == null || !(level.getEntity(p.entityId()) instanceof Player owner) || !owner.getUUID().equals(p.uuid())) return;
        View old = VIEWS.get(p.uuid());
        Vec3[] previous = p.nodes().clone();
        if (old != null && old.owner == owner) previous = old.current;
        else Arrays.fill(previous, p.nodes()[0]);
        if (p.sweeping() && old != null && old.owner == owner
                && previous[0].distanceToSqr(p.nodes()[0]) <= 9D) {
            TRAILS.add(new Trail(previous, p.nodes(), clock, p.combined()));
        }
        VIEWS.put(p.uuid(), new View(owner, previous, p.nodes(), p.combined(), clock));
        ChainHoldingAnimation.update(owner);
    }
    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        checkLevel(); clock++;
        TRAILS.removeIf(trail -> clock - trail.received > TRAIL_TICKS + 1);
        if (level != null) VIEWS.values().removeIf(v -> clock-v.received > 20 || !v.owner.isAlive()
                || level.getEntity(v.owner.getId()) != v.owner
                || !com.ghosts.abyss.combat.chain.ChainController.isChain(v.owner.getMainHandItem()));
        ChainHoldingAnimation.retain(VIEWS.keySet());
        for (View view : VIEWS.values()) ChainHoldingAnimation.update(view.owner);
    }
    @SubscribeEvent public static void logout(ClientPlayerNetworkEvent.LoggingOut e) { ChainHoldingAnimation.clear(); VIEWS.clear(); TRAILS.clear(); level = null; }

    /** The custom held renderer uses the same synchronized pose, even for other players. */
    public static boolean isDeployed(ItemStack stack) {
        checkLevel();
        if (stack.isEmpty()) return false;
        for (View view : VIEWS.values()) {
            if (view.owner.isAlive() && view.owner.getMainHandItem() == stack) return true;
        }
        return false;
    }

    @SubscribeEvent public static void render(RenderLevelStageEvent e) {
        if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES || (VIEWS.isEmpty() && TRAILS.isEmpty())
                || level != Minecraft.getInstance().level) return;
        Minecraft mc = Minecraft.getInstance();
        Vec3 camera = e.getCamera().getPosition();
        PoseStack pose = e.getPoseStack();
        ResourceLocation texture = mc.getResourceManager().getResource(JV_LINK).isPresent() ? JV_LINK : FALLBACK_LINK;
        RenderType links = RenderType.entityCutoutNoCull(texture);
        try {
            for (View v : VIEWS.values()) {
                double t = Math.max(0D, Math.min(1D, Math.max(0,clock-v.received-1)+e.getPartialTick()));
                Vec3[] nodes = new Vec3[v.current.length];
                for (int i=0; i<nodes.length; i++) nodes[i] = v.previous[i].lerp(v.current[i],t);
                double total = 0D;
                for (int i=0; i<nodes.length-1; i++) total += nodes[i].distanceTo(nodes[i+1]);
                if (total < .015D) continue;
                // Reserve the end of the existing visible chain length for the model.
                // The model stays within the visual reach, rather than adding a second tip.
                double reserved = v.combined ? Math.min(SPEAR_VISUAL_LENGTH, total * .8D) : 0D;
                double chainLength = total - reserved;
                double travelled = 0D;
                VertexConsumer out = BUFFERS.getBuffer(links);
                for (int i=0; i<nodes.length-1 && travelled<chainLength; i++) {
                    Vec3 a=nodes[i], b=nodes[i+1], d=b.subtract(a);
                    double len=d.length(); if (len < 1.0E-5) continue;
                    Vec3 forward=d.scale(1D/len);
                    // Maintain phase along the complete curve rather than restarting at each node.
                    int first=(int)Math.ceil(travelled/LINK_SPACING);
                    for (int j=first; j*LINK_SPACING < Math.min(travelled+len,chainLength); j++) {
                        Vec3 center=a.add(forward.scale(j*LINK_SPACING-travelled));
                        int light=LevelRenderer.getLightColor(level,BlockPos.containing(center));
                        drawLink(out,pose.last(),camera,center,forward,(j&1)==1,light);
                    }
                    travelled+=len;
                }
                if (v.combined && reserved>.025D) {
                    Vec3 anchor=pointAt(nodes,chainLength);
                    Vec3 end=nodes[nodes.length-1];
                    if (anchor.distanceToSqr(end)>1.0E-6) drawSpear(pose,camera,anchor,end);
                }
            }
        } finally {
            BUFFERS.endBatch();
        }
        drawTrails(pose, camera, e.getPartialTick());
    }

    /** A short fading strip follows the actual curved chain, not the player's look ray. */
    private static void drawTrails(PoseStack pose, Vec3 camera, float partialTick) {
        if (TRAILS.isEmpty()) return;
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        RenderSystem.setShaderColor(1F, 1F, 1F, 1F);
        try {
            TRAIL_BUFFER.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
            for (Trail trail : TRAILS) {
                float age = Math.max(0F, clock - trail.received - 1 + partialTick);
                float progress = Math.min(1F, age);
                float alpha = TRAIL_OPACITY * (1F - Math.min(1F, age / TRAIL_TICKS));
                if (alpha < .001F) continue;
                for (int i=0; i<trail.current.length-1; i++) {
                    Vec3 a=trail.previous[i], b=trail.previous[i+1];
                    Vec3 c=b.lerp(trail.current[i+1],progress), d=a.lerp(trail.current[i],progress);
                    Vec3 tangent=b.subtract(a).add(c.subtract(d)).normalize();
                    Vec3 motion=d.subtract(a).add(c.subtract(b)).scale(.5D);
                    // Straight extension/retraction should not create a broad sheet.
                    double lateral=motion.subtract(tangent.scale(motion.dot(tangent))).length();
                    if (lateral<.035D || tangent.lengthSqr()<1E-8D) continue;
                    float taper=(float)Math.sin(Math.PI*(i+.5D)/(trail.current.length-1));
                    float opacity=alpha*(.35F+.65F*taper);
                    int red=trail.combined ? 218 : 177, green=trail.combined ? 232 : 196;
                    trailVertex(pose,camera,a,red,green,255,0F);
                    trailVertex(pose,camera,b,red,green,255,0F);
                    trailVertex(pose,camera,c,red,green,255,opacity);
                    trailVertex(pose,camera,d,red,green,255,opacity);
                    Vec3 innerA=a.lerp(d,.80D), innerB=b.lerp(c,.80D);
                    trailVertex(pose,camera,innerA,245,248,255,0F);
                    trailVertex(pose,camera,innerB,245,248,255,0F);
                    trailVertex(pose,camera,c,245,248,255,opacity);
                    trailVertex(pose,camera,d,245,248,255,opacity);
                }
            }
            BufferUploader.drawWithShader(TRAIL_BUFFER.end());
        } finally {
            RenderSystem.depthMask(true);
            RenderSystem.enableCull();
            RenderSystem.disableBlend();
            RenderSystem.defaultBlendFunc();
            RenderSystem.setShaderColor(1F,1F,1F,1F);
        }
    }
    private static void trailVertex(PoseStack pose,Vec3 camera,Vec3 point,int red,int green,int blue,float alpha) {
        Vec3 v=point.subtract(camera);
        TRAIL_BUFFER.vertex(pose.last().pose(),(float)v.x,(float)v.y,(float)v.z)
                .color(red,green,blue,Math.max(0,Math.min(255,Math.round(alpha*255F)))).endVertex();
    }

    private static Vec3 pointAt(Vec3[] nodes,double distance) {
        double remaining=Math.max(0D,distance);
        for (int i=0;i<nodes.length-1;i++) {
            double len=nodes[i].distanceTo(nodes[i+1]);
            if (len<1.0E-6) continue;
            if (remaining<=len) return nodes[i].lerp(nodes[i+1],remaining/len);
            remaining-=len;
        }
        return nodes[nodes.length-1];
    }

    private static Vec3 side(Vec3 f) {
        Vec3 axis=Math.abs(f.y)>.95D ? new Vec3(1,0,0) : new Vec3(0,1,0);
        return f.cross(axis).normalize();
    }

    /** Four shaded bars with a genuinely open center, textured using JV's link UV region.
     * The texture has a 2-pixel border around a 4-by-8-pixel transparent center. */
    private static void drawLink(VertexConsumer out,PoseStack.Pose pose,Vec3 camera,Vec3 c,Vec3 f,boolean flip,int light) {
        Vec3 s=side(f); if (flip) s=f.cross(s).normalize();
        Vec3 n=f.cross(s).normalize();
        double halfLength=LINK_LENGTH*.5D, halfWidth=LINK_WIDTH*.5D, halfDepth=LINK_THICKNESS*.5D;
        // Local normalized front-face coordinates mirror the 8x12 JV texture region.
        bar(out,pose,camera,c,f,s,n,halfLength,halfWidth,halfDepth,0,1,0,1D/6D,light);
        bar(out,pose,camera,c,f,s,n,halfLength,halfWidth,halfDepth,0,1,5D/6D,1,light);
        bar(out,pose,camera,c,f,s,n,halfLength,halfWidth,halfDepth,0,.25D,1D/6D,5D/6D,light);
        bar(out,pose,camera,c,f,s,n,halfLength,halfWidth,halfDepth,.75D,1,1D/6D,5D/6D,light);
    }

    private static Vec3 corner(Vec3 c,Vec3 f,Vec3 s,Vec3 n,double hl,double hw,double u,double v,double z) {
        return c.add(s.scale((u*2D-1D)*hw)).add(f.scale((1D-v*2D)*hl)).add(n.scale(z));
    }
    private static void bar(VertexConsumer out,PoseStack.Pose pose,Vec3 camera,Vec3 c,Vec3 f,Vec3 s,Vec3 n,
                            double hl,double hw,double hd,double u0,double u1,double v0,double v1,int light) {
        Vec3 a=corner(c,f,s,n,hl,hw,u0,v0,hd), b=corner(c,f,s,n,hl,hw,u1,v0,hd);
        Vec3 d=corner(c,f,s,n,hl,hw,u0,v1,hd), e=corner(c,f,s,n,hl,hw,u1,v1,hd);
        Vec3 dz=n.scale(-2D*hd), aa=a.add(dz), bb=b.add(dz), dd=d.add(dz), ee=e.add(dz);
        // Geometry supplies the opening even if the fallback iron texture is used.
        float U0=(float)(u0*.5D), U1=(float)(u1*.5D), V0=(float)(.125D+v0*.75D), V1=(float)(.125D+v1*.75D);
        quad(out,pose,camera,a,b,e,d,n,U0,V0,U1,V1,light);
        quad(out,pose,camera,bb,aa,dd,ee,n.scale(-1D),U0,V0,U1,V1,light);
        // Sample an opaque texel from JV's metal border for thickness faces.
        quad(out,pose,camera,aa,bb,b,a,f,.025F,.16F,.055F,.20F,light);
        quad(out,pose,camera,d,e,ee,dd,f.scale(-1D),.025F,.16F,.055F,.20F,light);
        quad(out,pose,camera,a,d,dd,aa,s.scale(-1D),.025F,.16F,.055F,.20F,light);
        quad(out,pose,camera,b,bb,ee,e,s,.025F,.16F,.055F,.20F,light);
    }

    private static void drawSpear(PoseStack pose,Vec3 camera,Vec3 anchor,Vec3 end) {
        Minecraft mc=Minecraft.getInstance();
        if (spearVisual.isEmpty()) {
            Item item=ForgeRegistries.ITEMS.getValue(JC_SPEAR);
            spearVisual=new ItemStack(item==null||item==Items.AIR?Items.IRON_SWORD:item);
        }
        Vec3 delta=end.subtract(anchor), f=delta.normalize();
        // The JC model points along its local +Y axis, with the ring below its center.
        double scale=delta.length()/2.35D;
        Vec3 center=anchor.add(f.scale(scale*1.25D));
        Vec3 relative=center.subtract(camera);
        pose.pushPose();
        try {
            pose.translate(relative.x,relative.y,relative.z);
            pose.mulPose(new Quaternionf().rotationTo(new Vector3f(0F,1F,0F),new Vector3f((float)f.x,(float)f.y,(float)f.z)));
            pose.scale((float)scale,(float)scale,(float)scale);
            int light=LevelRenderer.getLightColor(level,BlockPos.containing(center));
            mc.getItemRenderer().renderStatic(spearVisual,ItemDisplayContext.NONE,light,OverlayTexture.NO_OVERLAY,pose,BUFFERS,level,0);
        } finally { pose.popPose(); }
    }

    private static void quad(VertexConsumer out,PoseStack.Pose pose,Vec3 camera,Vec3 a,Vec3 b,Vec3 c,Vec3 d,Vec3 normal,
                             float u0,float v0,float u1,float v1,int light) {
        vertex(out,pose,camera,a,normal,u0,v0,light); vertex(out,pose,camera,b,normal,u1,v0,light);
        vertex(out,pose,camera,c,normal,u1,v1,light); vertex(out,pose,camera,d,normal,u0,v1,light);
    }
    private static void vertex(VertexConsumer out,PoseStack.Pose pose,Vec3 camera,Vec3 p,Vec3 normal,float u,float v,int light) {
        Vec3 relative=p.subtract(camera);
        out.vertex(pose.pose(),(float)relative.x,(float)relative.y,(float)relative.z)
                .color(255,255,255,255).uv(u,v).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light)
                .normal(pose.normal(),(float)normal.x,(float)normal.y,(float)normal.z).endVertex();
    }
}
