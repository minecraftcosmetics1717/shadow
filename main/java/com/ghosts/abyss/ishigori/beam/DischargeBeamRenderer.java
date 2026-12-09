package com.ghosts.abyss.ishigori.beam;

import com.ghosts.abyss.init.JujutsuSlopEntities;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;

/** Textureless full-bright blue geometry; constant vertex count regardless of length. */
@Mod.EventBusSubscriber(modid = "abyss", bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class DischargeBeamRenderer extends EntityRenderer<DischargeBeamEntity> {
    private static final int SIDES = 16;
    // Regular alpha blending, rather than additive lightning blending.
    // Sort the nested translucent surfaces back-to-front; keep world depth testing.
    static final RenderType BEAM_RENDER_TYPE = BeamRenderTypes.BEAM;
    private static final class BeamRenderTypes extends RenderType {
        private BeamRenderTypes() {
            super("abyss_discharge_beam_helper", DefaultVertexFormat.POSITION_COLOR,
                    VertexFormat.Mode.QUADS, 256, false, true, () -> {}, () -> {});
        }
        private static final RenderType BEAM = RenderType.create(
                "abyss_discharge_beam", DefaultVertexFormat.POSITION_COLOR,
                VertexFormat.Mode.QUADS, 2048, false, true,
                RenderType.CompositeState.builder()
                        .setShaderState(POSITION_COLOR_SHADER)
                        .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                        .setCullState(NO_CULL)
                        .setDepthTestState(LEQUAL_DEPTH_TEST)
                        .setWriteMaskState(COLOR_WRITE)
                        .createCompositeState(false));
    }
    private static final float[] COS = new float[SIDES + 1], SIN = new float[SIDES + 1];
    static {
        for (int i = 0; i <= SIDES; i++) {
            double angle = i * Math.PI * 2D / SIDES;
            COS[i] = (float)Math.cos(angle);
            SIN[i] = (float)Math.sin(angle);
        }
    }
    public DischargeBeamRenderer(EntityRendererProvider.Context context) {
        super(context);
        shadowRadius = 0F;
    }
    @SubscribeEvent
    public static void register(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(JujutsuSlopEntities.DISCHARGE_BEAM.get(), DischargeBeamRenderer::new);
    }
    @Override public ResourceLocation getTextureLocation(DischargeBeamEntity entity) {
        // The POSITION_COLOR render type below does not sample a texture.
        return new ResourceLocation("minecraft", "textures/block/white_concrete.png");
    }
    @Override public boolean shouldRender(DischargeBeamEntity e, Frustum frustum, double x, double y, double z) {
        if (isLocalFirstPerson(e)) return true;
        Vec3 start = e.position();
        Vec3 end = start.add(e.beamDirection().scale(e.beamLength()));
        // Cull the entire beam, not the tiny entity at its origin.
        return frustum.isVisible(new AABB(start, end).inflate(e.beamRadius() + .5D));
    }
    @Override public void render(DischargeBeamEntity e, float yaw, float partialTick, PoseStack poses, MultiBufferSource buffers, int packedLight) {
        float length = e.beamLength(), radius = e.beamRadius();
        if (length <= .01F || radius <= .01F) return;
        Vec3 dir = e.beamDirection();
        if (dir.lengthSqr() < .5D) return;
        boolean firstPerson = false;
        poses.pushPose();
        if (isLocalFirstPerson(e)) {
            Minecraft mc = Minecraft.getInstance();
            Vec3 camera = mc.gameRenderer.getMainCamera().getPosition();
            Vec3 view = mc.getCameraEntity().getViewVector(partialTick).normalize();
            Vec3 end = e.position().add(dir.scale(length));
            double depth = end.subtract(camera).dot(dir);
            if (view.dot(dir) > .25D && depth > .12D) {
                // First-person only: originate above the eyes, centered on the
                // view axis, and meet the real world-space contact point.
                // Offset beyond the visible beam radius so the camera does not sit inside it.
                Vec3 right = view.cross(new Vec3(0, 1, 0)).normalize();
                if (right.lengthSqr() < .5D) {
                    double angle = Math.toRadians(mc.getCameraEntity().getYRot());
                    right = new Vec3(-Math.cos(angle), 0D, -Math.sin(angle));
                }
                Vec3 up = right.cross(view).normalize();
                double forward = Math.min(.65D, depth * .35D);
                double offset = Math.max(.5D, radius + .18D);
                Vec3 start = camera.add(view.scale(forward)).add(up.scale(offset));
                Vec3 segment = end.subtract(start);
                if (segment.lengthSqr() > .0025D) {
                    Vec3 shift = start.subtract(e.getPosition(partialTick));
                    poses.translate(shift.x, shift.y, shift.z);
                    length = (float)segment.length();
                    dir = segment.normalize();
                    firstPerson = true;
                }
            }
        }
        Vec3 u = dir.cross(Math.abs(dir.y) > .95D ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0)).normalize();
        Vec3 v = dir.cross(u).normalize();
        Matrix4f matrix = poses.last().pose();
        VertexConsumer out = buffers.getBuffer(BEAM_RENDER_TYPE);
        // Keep the first-person origin stable as the visible body shrinks.
        radius *= e.visualScale();
        // Two layers only: saturated blue body and bright inner core.
        tube(out, matrix, dir, u, v, length, radius, 102, 194, 255, 210, firstPerson);
        tube(out, matrix, dir, u, v, length, radius * .50F, 200, 245, 255, 255, firstPerson);
        poses.popPose();
        super.render(e, yaw, partialTick, poses, buffers, packedLight);
    }
    private static boolean isLocalFirstPerson(DischargeBeamEntity e) {
        Minecraft mc = Minecraft.getInstance();
        return mc.options.getCameraType().isFirstPerson() && e.isOwnedBy(mc.getCameraEntity());
    }
    private static void tube(VertexConsumer out, Matrix4f m, Vec3 dir, Vec3 u, Vec3 v,
                             float len, float r, int red, int green, int blue, int alpha, boolean firstPerson) {
        float startTaper = Math.min(len * .22F, r * 1.3F);
        float endTaper = Math.min(len * .22F, r * .8F);
        float[] distances;
        float[] radii;
        if (firstPerson) {
            // Constant diameter: perspective alone creates the apparent taper.
            distances = new float[]{0F, len};
            radii = new float[]{r, r};
        } else {
            distances = new float[]{0F, startTaper, len - endTaper, len};
            radii = new float[]{r * .45F, r, r, r * .45F};
        }
        for (int j = 0; j < distances.length - 1; j++) {
            if (distances[j + 1] - distances[j] < .0001F) continue;
            for (int i = 0; i < SIDES; i++) {
                vertex(out, m, dir, u, v, distances[j], radii[j], i, red, green, blue, alpha);
                vertex(out, m, dir, u, v, distances[j], radii[j], i + 1, red, green, blue, alpha);
                vertex(out, m, dir, u, v, distances[j + 1], radii[j + 1], i + 1, red, green, blue, alpha);
                vertex(out, m, dir, u, v, distances[j + 1], radii[j + 1], i, red, green, blue, alpha);
            }
        }
        // An end disk viewed nearly head-on creates the old suction-cup silhouette.
        // Keep the local first-person end open; remote geometry remains unchanged.
        if (firstPerson) return;
        for (int i = 0; i < SIDES; i++) {
            vertex(out, m, dir, u, v, len, 0F, i, red, green, blue, alpha);
            vertex(out, m, dir, u, v, len, radii[radii.length - 1], i, red, green, blue, alpha);
            vertex(out, m, dir, u, v, len, radii[radii.length - 1], i + 1, red, green, blue, alpha);
            vertex(out, m, dir, u, v, len, 0F, i, red, green, blue, alpha);
        }
    }
    private static void vertex(VertexConsumer out, Matrix4f m, Vec3 dir, Vec3 u, Vec3 v,
                               float distance, float radius, int side, int r, int g, int b, int a) {
        float x = (float)(dir.x * distance + radius * (u.x * COS[side] + v.x * SIN[side]));
        float y = (float)(dir.y * distance + radius * (u.y * COS[side] + v.y * SIN[side]));
        float z = (float)(dir.z * distance + radius * (u.z * COS[side] + v.z * SIN[side]));
        out.vertex(m, x, y, z).color(r, g, b, a).endVertex();
    }
}
