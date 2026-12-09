package com.ghosts.abyss.ishigori.beam;

import com.ghosts.abyss.init.JujutsuSlopEntities;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;

/** Connected ring mesh; no entity or draw call per curve segment. */
@Mod.EventBusSubscriber(modid="abyss",bus=Mod.EventBusSubscriber.Bus.MOD,value=Dist.CLIENT)
public final class MultipleDischargeRenderer extends EntityRenderer<MultipleDischargeEntity> {
    private static final int SIDES=8;
    private static final double[] COS=new double[SIDES+1], SIN=new double[SIDES+1];
    static {for(int i=0;i<=SIDES;i++){double a=i*Math.PI*2/SIDES;COS[i]=Math.cos(a);SIN[i]=Math.sin(a);}}
    public MultipleDischargeRenderer(EntityRendererProvider.Context c){super(c);shadowRadius=0;}
    @SubscribeEvent public static void register(EntityRenderersEvent.RegisterRenderers e){
        e.registerEntityRenderer(JujutsuSlopEntities.MULTIPLE_DISCHARGE.get(),MultipleDischargeRenderer::new);
    }
    @Override public ResourceLocation getTextureLocation(MultipleDischargeEntity e){return new ResourceLocation("minecraft","textures/block/white_concrete.png");}
    @Override public boolean shouldRender(MultipleDischargeEntity e,Frustum f,double x,double y,double z){
        // The tiny origin entity is not the whole visible effect.
        Minecraft mc=Minecraft.getInstance();
        if(e.isOwnedBy(mc.getCameraEntity())&&mc.options.getCameraType().isFirstPerson())return true;
        return f.isVisible(e.renderBounds());
    }
    @Override public void render(MultipleDischargeEntity e,float yaw,float partial,PoseStack poses,MultiBufferSource buffers,int light){
        Vec3 firstPersonMuzzle=null;
        Minecraft mc=Minecraft.getInstance();
        if(mc.options.getCameraType().isFirstPerson()&&e.isOwnedBy(mc.getCameraEntity())){
            Vec3 view=mc.getCameraEntity().getViewVector(partial).normalize();
            Vec3 right=view.cross(new Vec3(0,1,0)).normalize();
            if(right.lengthSqr()<.5){double angle=Math.toRadians(mc.getCameraEntity().getYRot());right=new Vec3(-Math.cos(angle),0,-Math.sin(angle));}
            Vec3 up=right.cross(view).normalize();
            Vec3 camera=mc.gameRenderer.getMainCamera().getPosition();
            firstPersonMuzzle=camera.add(view.scale(.45)).add(up.scale(Math.max(.6,e.radius()+.25))).subtract(e.getPosition(partial));
        }
        VertexConsumer out=buffers.getBuffer(DischargeBeamRenderer.BEAM_RENDER_TYPE);
        Matrix4f m=poses.last().pose();
        for(int i=0;i<DischargeCurve.COUNT;i++){
            double head=e.renderHead(i,partial),tail=e.renderTail(i,partial);
            if(head-tail<.001)continue;
            Vec3 shift=Vec3.ZERO;
            if(firstPersonMuzzle!=null){
                Vec3 offset=firstPersonMuzzle.subtract(e.renderPoint(i,0D));
                // Each shot has its own origin; do not drag an old trail after the caster moves away.
                if(offset.lengthSqr()<9D)shift=offset;
            }
            // Sample at integer segment boundaries and exact interpolated head/tail.
            int count=(int)Math.ceil(head)-(int)Math.floor(tail)+1;
            Vec3[] centers=new Vec3[count+1];
            int n=0; centers[n++]=point(e,i,tail,shift);
            for(int j=(int)Math.floor(tail)+1;j<head;j++)centers[n++]=point(e,i,j,shift);
            centers[n++]=point(e,i,head,shift);
            Vec3[] u=new Vec3[n],v=new Vec3[n];
            for(int j=0;j<n;j++){
                Vec3 tangent=centers[Math.min(n-1,j+1)].subtract(centers[Math.max(0,j-1)]).normalize();
                if(tangent.lengthSqr()<.5)tangent=new Vec3(0,0,1);
                // Parallel transport keeps the rings joined without sudden orientation flips.
                Vec3 axis=j==0?tangent.cross(Math.abs(tangent.y)>.95?new Vec3(1,0,0):new Vec3(0,1,0))
                        :u[j-1].subtract(tangent.scale(u[j-1].dot(tangent)));
                if(axis.lengthSqr()<1E-6)axis=tangent.cross(Math.abs(tangent.y)>.95?new Vec3(1,0,0):new Vec3(0,1,0));
                u[j]=axis.normalize();v[j]=tangent.cross(u[j]).normalize();
            }
            tube(out,m,centers,u,v,n,e.radius(),102,194,255,210);
            tube(out,m,centers,u,v,n,e.radius()*.5F,200,245,255,255);
        }
        super.render(e,yaw,partial,poses,buffers,light);
    }
    private static Vec3 point(MultipleDischargeEntity e,int i,double progress,Vec3 shift){
        double t=Math.max(0D,1D-progress/2D);
        return e.renderPoint(i,progress).add(shift.scale(t*t));
    }
    private static void tube(VertexConsumer out,Matrix4f m,Vec3[] c,Vec3[] u,Vec3[] v,int count,float radius,int r,int g,int b,int a){
        for(int j=0;j<count-1;j++)for(int k=0;k<SIDES;k++){
            vertex(out,m,c[j],u[j],v[j],radius,k,r,g,b,a);
            vertex(out,m,c[j],u[j],v[j],radius,k+1,r,g,b,a);
            vertex(out,m,c[j+1],u[j+1],v[j+1],radius,k+1,r,g,b,a);
            vertex(out,m,c[j+1],u[j+1],v[j+1],radius,k,r,g,b,a);
        }
    }
    private static void vertex(VertexConsumer out,Matrix4f m,Vec3 center,Vec3 u,Vec3 v,float radius,int i,int r,int g,int b,int a){
        double c=radius*COS[i],s=radius*SIN[i];
        out.vertex(m,(float)(center.x+c*u.x+s*v.x),(float)(center.y+c*u.y+s*v.y),(float)(center.z+c*u.z+s*v.z)).color(r,g,b,a).endVertex();
    }
}
