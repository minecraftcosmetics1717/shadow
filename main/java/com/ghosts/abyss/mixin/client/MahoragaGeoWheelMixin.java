package com.ghosts.abyss.mixin.client;

import com.ghosts.abyss.client.MahoragaWheelVisuals;
import com.ghosts.abyss.tenshadows.MahoragaAdaptation;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.mcreator.jujutsucraft.entity.EightHandledSwordDivergentSilaDivineGeneralMahoragaEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.cache.object.GeoCube;
import software.bernie.geckolib.cache.object.GeoQuad;
import software.bernie.geckolib.cache.object.GeoVertex;
import software.bernie.geckolib.renderer.GeoEntityRenderer;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/** Render-only local-plane spin. Never changes GeckoLib's shared bone pose. */
@Mixin(value = GeoEntityRenderer.class, remap = false)
public abstract class MahoragaGeoWheelMixin {
    // Array layout: center xyz, unit normal xyz. Empty means unsuitable mesh.
    @Unique
    private final Map<GeoBone, float[]> abyss$wheelPlanes = new IdentityHashMap<>();

    @Inject(method = "renderRecursively(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/world/entity/Entity;Lsoftware/bernie/geckolib/cache/object/GeoBone;Lnet/minecraft/client/renderer/RenderType;Lnet/minecraft/client/renderer/MultiBufferSource;Lcom/mojang/blaze3d/vertex/VertexConsumer;ZFIIFFFF)V",
            at = @At(value = "INVOKE",
                    target = "Lsoftware/bernie/geckolib/util/RenderUtils;translateAwayFromPivotPoint(Lcom/mojang/blaze3d/vertex/PoseStack;Lsoftware/bernie/geckolib/core/animatable/model/CoreGeoBone;)V",
                    shift = At.Shift.AFTER, remap = false), remap = false, require = 0)
    private void abyss$spinVisibleWheel(PoseStack pose, Entity entity, GeoBone bone,
                                        RenderType type, MultiBufferSource buffers, VertexConsumer vertices,
                                        boolean reRender, float partialTick, int light, int overlay,
                                        float red, float green, float blue, float alpha, CallbackInfo ci) {
        if (!(entity instanceof EightHandledSwordDivergentSilaDivineGeneralMahoragaEntity living)
                || living.isDeadOrDying()) return;
        if (!("wheel".equals(bone.getName()) || "wheel2".equals(bone.getName()))
                || bone.getCubes().isEmpty()) return;
        // If a replacement model nests visible wheel bones, the outer transform
        // already applies to its children. Do not apply a second turn.
        for (GeoBone parent = bone.getParent(); parent != null; parent = parent.getParent()) {
            if (("wheel".equals(parent.getName()) || "wheel2".equals(parent.getName()))
                    && !parent.getCubes().isEmpty()) return;
        }
        var tag = MahoragaAdaptation.wheel(living).getTag();
        if (tag == null || !tag.contains(MahoragaAdaptation.TURN_TIME)) return;
        double elapsed = living.level().getGameTime() - tag.getLong(MahoragaAdaptation.TURN_TIME) + partialTick;
        // Eight identical spoke positions: after a single 45-degree turn return
        // to the native pose instead of retaining a cumulative rotation offset.
        if (elapsed <= 0D || elapsed >= MahoragaWheelVisuals.TURN_TICKS) return;
        float t = Mth.clamp((float)(elapsed / MahoragaWheelVisuals.TURN_TICKS), 0F, 1F);
        float angle = t * t * (3F - 2F*t) * Mth.PI / 4F;
        float[] plane = abyss$wheelPlanes.get(bone);
        if (plane == null) {
            if (abyss$wheelPlanes.size() >= 16) abyss$wheelPlanes.clear();
            plane = abyss$measurePlane(bone);
            abyss$wheelPlanes.put(bone, plane);
        }
        if (plane.length != 6) return;
        pose.translate(plane[0], plane[1], plane[2]);
        pose.mulPose(new Quaternionf().rotationAxis(angle, plane[3], plane[4], plane[5]));
        pose.translate(-plane[0], -plane[1], -plane[2]);
    }

    /** Fit the actual plane in baked model coordinates (not a world-axis AABB). */
    @Unique
    private static float[] abyss$measurePlane(GeoBone bone) {
        List<Vector3f> points = new ArrayList<>();
        Vector3f mean = new Vector3f();
        for (GeoCube cube : bone.getCubes()) {
            if (cube.quads() == null) continue;
            Vector3f pivot = new Vector3f((float)cube.pivot().x / 16F,
                    (float)cube.pivot().y / 16F, (float)cube.pivot().z / 16F);
            Quaternionf rotation = new Quaternionf().rotationZYX((float)cube.rotation().z,
                    (float)cube.rotation().y, (float)cube.rotation().x);
            for (GeoQuad quad : cube.quads()) {
                if (quad == null) continue;
                for (GeoVertex vertex : quad.vertices()) {
                    if (vertex == null) continue;
                    Vector3f p = new Vector3f(vertex.position()).sub(pivot);
                    rotation.transform(p);
                    p.add(pivot);
                    points.add(p);
                    mean.add(p);
                }
            }
        }
        if (points.size() < 3) return new float[0];
        mean.div(points.size());
        double[][] a = new double[3][3];
        for (Vector3f p : points) {
            double[] d = {p.x-mean.x, p.y-mean.y, p.z-mean.z};
            for (int i=0; i<3; i++) for (int j=0; j<3; j++) a[i][j] += d[i]*d[j];
        }
        // Jacobi eigen decomposition of the symmetric covariance matrix.
        // The smallest eigenvector is perpendicular to the visible wheel.
        double[][] v = {{1,0,0},{0,1,0},{0,0,1}};
        for (int iteration=0; iteration<24; iteration++) {
            int p=0, q=1;
            for (int i=0; i<3; i++) for (int j=i+1; j<3; j++)
                if (Math.abs(a[i][j]) > Math.abs(a[p][q])) { p=i; q=j; }
            double off=a[p][q];
            if (Math.abs(off)<1e-12) break;
            double theta=.5*Math.atan2(2*off, a[q][q]-a[p][p]);
            double c=Math.cos(theta), s=Math.sin(theta);
            double pp=a[p][p], qq=a[q][q];
            for (int k=0; k<3; k++) if (k!=p && k!=q) {
                double kp=a[k][p], kq=a[k][q];
                a[k][p]=a[p][k]=c*kp-s*kq;
                a[k][q]=a[q][k]=s*kp+c*kq;
            }
            a[p][p]=c*c*pp-2*s*c*off+s*s*qq;
            a[q][q]=s*s*pp+2*s*c*off+c*c*qq;
            a[p][q]=a[q][p]=0;
            for (int k=0;k<3;k++) {
                double kp=v[k][p], kq=v[k][q];
                v[k][p]=c*kp-s*kq;
                v[k][q]=s*kp+c*kq;
            }
        }
        int least=0;
        for (int i=1;i<3;i++) if (a[i][i]<a[least][least]) least=i;
        double largest=Math.max(a[0][0],Math.max(a[1][1],a[2][2]));
        if (largest<=1e-12 || a[least][least]>.20*largest) return new float[0];
        Vector3f n=new Vector3f((float)v[0][least],(float)v[1][least],(float)v[2][least]).normalize();
        if (n.y<0F) n.negate();
        // JC's stock wheel2 lies in XZ: use exactly Y, with no sideways error.
        if (Math.abs(n.y)>.9999F) n.set(0F,1F,0F);
        Vector3f u=new Vector3f(Math.abs(n.x)<.8F?1F:0F,Math.abs(n.x)<.8F?0F:1F,0F);
        u.sub(new Vector3f(n).mul(u.dot(n))).normalize();
        Vector3f w=new Vector3f(n).cross(u).normalize();
        float minU=Float.POSITIVE_INFINITY,minW=minU,minN=minU;
        float maxU=Float.NEGATIVE_INFINITY,maxW=maxU,maxN=maxU;
        for (Vector3f p:points) {
            float x=p.dot(u), y=p.dot(w), z=p.dot(n);
            minU=Math.min(minU,x); maxU=Math.max(maxU,x);
            minW=Math.min(minW,y); maxW=Math.max(maxW,y);
            minN=Math.min(minN,z); maxN=Math.max(maxN,z);
        }
        Vector3f center=new Vector3f(u).mul((minU+maxU)*.5F)
                .add(new Vector3f(w).mul((minW+maxW)*.5F))
                .add(new Vector3f(n).mul((minN+maxN)*.5F));
        // The stock model has a deliberately centered wheel pivot. Prefer it
        // when it agrees with the measured center to within half a model pixel.
        Vector3f pivot=new Vector3f(bone.getPivotX()/16F,bone.getPivotY()/16F,bone.getPivotZ()/16F);
        if (pivot.distanceSquared(center)<=(.5F/16F)*(.5F/16F)) center.set(pivot);
        return new float[]{center.x,center.y,center.z,n.x,n.y,n.z};
    }
}
