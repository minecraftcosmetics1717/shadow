package com.ghosts.abyss.client;

import com.ghosts.abyss.entity.PiercingBloodEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

public class PiercingBloodEntityRenderer extends EntityRenderer<PiercingBloodEntity> {
    private static final double HALF_WIDTH=.075, FIRST_PERSON_FORWARD=.85, FIRST_PERSON_DOWN=.65;
    private static final ResourceLocation TEXTURE=new ResourceLocation("abyss","textures/entity/piercing_blood.png");
    public PiercingBloodEntityRenderer(EntityRendererProvider.Context context){super(context);shadowRadius=0;}
    @Override public void render(PiercingBloodEntity beam,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light){
        Player owner=beam.getOwnerPlayer();
        if(owner==null&&!beam.isFixed())return;
        Minecraft mc=Minecraft.getInstance();
        boolean first=!beam.isFixed()&&owner==mc.player&&mc.options.getCameraType().isFirstPerson();
        Vec3 dir=beam.isFixed()?beam.fixedDirection():owner.getViewVector(partial).normalize();
        Vec3 start=Vec3.ZERO,end=dir.scale(beam.getBeamLength());
        if(first){
            var camera=mc.gameRenderer.getMainCamera(); Vec3 cam=camera.getPosition();
            Vec3 ent=new Vec3(Mth.lerp(partial,beam.xOld,beam.getX()),Mth.lerp(partial,beam.yOld,beam.getY()),Mth.lerp(partial,beam.zOld,beam.getZ()));
            Vec3 right=dir.cross(new Vec3(0,1,0));right=right.lengthSqr()<.0001?new Vec3(1,0,0):right.normalize();
            start=cam.add(dir.scale(FIRST_PERSON_FORWARD)).add(dir.cross(right).normalize().scale(FIRST_PERSON_DOWN)).subtract(ent);
            var look=camera.getLookVector();end=cam.add(new Vec3(look.x(),look.y(),look.z()).scale(beam.getBeamLength())).subtract(ent);
        }
        drawBeam(buffers.getBuffer(RenderType.entityCutoutNoCull(TEXTURE)),pose.last().pose(),start,end,light,beam.isWaterVariant());
        super.render(beam,yaw,partial,pose,buffers,light);
    }
    private static void drawBeam(VertexConsumer b,Matrix4f m,Vec3 start,Vec3 end,int light,boolean water){
        Vec3 delta=end.subtract(start);if(delta.lengthSqr()<.000001)return;Vec3 forward=delta.normalize();Vec3 ref=Math.abs(forward.y)>.98?new Vec3(1,0,0):new Vec3(0,1,0);
        Vec3 right=forward.cross(ref).normalize(), up=right.cross(forward).normalize();double angle=Math.toRadians((System.currentTimeMillis()%1000L)*.36);
        quad(b,m,start,end,right.scale(Math.cos(angle)).add(up.scale(Math.sin(angle))).scale(HALF_WIDTH),light,water);
        quad(b,m,start,end,up.scale(Math.cos(angle)).subtract(right.scale(Math.sin(angle))).scale(HALF_WIDTH),light,water);
    }
    private static void quad(VertexConsumer b,Matrix4f m,Vec3 start,Vec3 end,Vec3 off,int light,boolean water){
        Vec3 a=start.subtract(off),c=end.add(off),d=end.subtract(off),e=start.add(off);
        for(Vec3 p:new Vec3[]{a,e,c,d,d,c,e,a})b.vertex(m,(float)p.x,(float)p.y,(float)p.z).color(water?118:127,water?207:0,water?255:0,255).uv(0,0).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(0,1,0).endVertex();
    }
    @Override public boolean shouldRender(PiercingBloodEntity e,Frustum f,double x,double y,double z){return true;}
    @Override public ResourceLocation getTextureLocation(PiercingBloodEntity e){return TEXTURE;}
}
