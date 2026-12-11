package com.ghosts.abyss.angel;

import com.ghosts.abyss.init.JujutsuSlopEntities;
import com.ghosts.abyss.domain.core.DomainDimension;
import com.mojang.blaze3d.vertex.BufferBuilder;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.entity.Entity;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;

/** Full-bright golden light, fixed geometry cost independent of column height. */
@Mod.EventBusSubscriber(modid = "abyss", bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class JacobsLadderPillarRenderer extends EntityRenderer<JacobsLadderPillarEntity> {
    private static final int SIDES = 24;
    private static final float[] COS = new float[SIDES + 1], SIN = new float[SIDES + 1];
    static {
        for (int i = 0; i <= SIDES; i++) {
            double theta = i * Math.PI * 2D / SIDES;
            COS[i] = (float)Math.cos(theta);
            SIN[i] = (float)Math.sin(theta);
        }
    }
    private static final class LightRenderType extends RenderType {
        private LightRenderType() {
            super("abyss_jacobs_ladder_helper", DefaultVertexFormat.POSITION_COLOR,
                    VertexFormat.Mode.QUADS, 256, false, true, () -> {}, () -> {});
        }
        static final RenderType TYPE = RenderType.create("abyss_jacobs_ladder_light",
                DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS, 4096, false, true,
                RenderType.CompositeState.builder()
                        .setShaderState(POSITION_COLOR_SHADER)
                        .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                        .setCullState(NO_CULL)
                        .setDepthTestState(LEQUAL_DEPTH_TEST)
                        .setWriteMaskState(COLOR_WRITE)
                        .createCompositeState(false));
    }
    public JacobsLadderPillarRenderer(EntityRendererProvider.Context context) {
        super(context);
        shadowRadius = 0F;
    }
    @SubscribeEvent
    public static void register(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(JujutsuSlopEntities.JACOBS_LADDER_PILLAR.get(), JacobsLadderPillarRenderer::new);
    }
    @Override public ResourceLocation getTextureLocation(JacobsLadderPillarEntity entity) {
        return new ResourceLocation("minecraft", "textures/block/white_concrete.png");
    }
    @Override public boolean shouldRender(JacobsLadderPillarEntity entity, Frustum frustum, double x, double y, double z) {
        return visible(entity, frustum);
    }
    private static boolean visible(JacobsLadderPillarEntity entity, Frustum frustum) {
        double r = entity.radius() * 1.15D + .5D;
        if (entity.personal()) {
            Entity target = entity.personalTarget();
            Entity base = target == null ? entity : target;
            return frustum.isVisible(new AABB(base.getX() - r, base.getY() - JacobsLadderPillarEntity.LOWER_EXTENSION - .5D,
                    base.getZ() - r, base.getX() + r, base.getY() + entity.height() + .5D, base.getZ() + r));
        }
        // The entity is located at the sky circle; test the complete column.
        return frustum.isVisible(new AABB(entity.getX() - r, entity.getY() - entity.height() - .5D,
                entity.getZ() - r, entity.getX() + r, entity.getY() + .5D, entity.getZ() + r));
    }
    @Override public void render(JacobsLadderPillarEntity entity, float yaw, float partialTick,
                                 PoseStack poses, MultiBufferSource buffers, int light) {
        // Inside Abyss arenas the sky mask runs AFTER_ENTITIES. Render light only
        // after that pass so the sky cannot overwrite the translucent column.
        if (entity.level().dimension().equals(DomainDimension.ID)) return;
        drawLight(entity, partialTick, poses, buffers);
        if (!entity.personal()) super.render(entity, yaw, partialTick, poses, buffers, light);
    }

    private static void drawLight(JacobsLadderPillarEntity entity, float partialTick,
                                  PoseStack poses, MultiBufferSource buffers) {
        float age = entity.renderAge(partialTick);
        if (entity.personal()) {
            // Render from the target's interpolated position, not delayed network movement of the visual entity.
            Entity target = entity.personalTarget();
            poses.pushPose();
            if (target != null) {
                poses.translate(Mth.lerp(partialTick, target.xOld, target.getX()) - Mth.lerp(partialTick, entity.xOld, entity.getX()),
                        Mth.lerp(partialTick, target.yOld, target.getY()) + .02D - Mth.lerp(partialTick, entity.yOld, entity.getY()),
                        Mth.lerp(partialTick, target.zOld, target.getZ()) - Mth.lerp(partialTick, entity.zOld, entity.getZ()));
            }
            poses.translate(0D, entity.height(), 0D);
            Matrix4f m = poses.last().pose();
            VertexConsumer out = buffers.getBuffer(LightRenderType.TYPE);
            float r = entity.radius(), h = entity.height() + JacobsLadderPillarEntity.LOWER_EXTENSION;
            cylinder(out, m, r, h, 255, 208, 89, 46);
            cylinder(out, m, r * .70F, h, 255, 236, 156, 50);
            // A thin golden halo above this person, made of quads instead of another entity.
            for (int i = 0; i < SIDES; i++) {
                float outer = r * 1.15F, inner = r * .93F;
                vertex(out, m, outer * COS[i], 0F, outer * SIN[i], 255, 218, 110, 210);
                vertex(out, m, outer * COS[i+1], 0F, outer * SIN[i+1], 255, 218, 110, 210);
                vertex(out, m, inner * COS[i+1], 0F, inner * SIN[i+1], 255, 248, 205, 210);
                vertex(out, m, inner * COS[i], 0F, inner * SIN[i], 255, 248, 205, 210);
            }
            poses.popPose();
            return;
        }
        float fade = entity.visualFade(age);
        float descent = JacobsLadderPillarEntity.descent(age);
        float length = entity.height() * descent;
        if (length < .01F || fade <= .01F) return;
        float radius = entity.radius() * (.72F + .28F * Mth.clamp(age / 4F, 0F, 1F))
                * (.82F + .18F * fade);
        Matrix4f matrix = poses.last().pose();
        VertexConsumer out = buffers.getBuffer(LightRenderType.TYPE);
        // Open-ended concentric columns. Low alpha avoids fully blinding a camera inside the light.
        cylinder(out, matrix, radius, length, 255, 208, 89, (int)(52 * fade));
        cylinder(out, matrix, radius * .74F, length, 255, 236, 156, (int)(75 * fade));
        cylinder(out, matrix, radius * .36F, length, 255, 251, 225, (int)(112 * fade));
        // A few narrow vertical rays, not a particle stream. Slightly animated around the edge.
        for (int i = 0; i < 8; i++) {
            float angle = (float)(i * Math.PI / 4D + age * .018D);
            float width = .035F;
            float rr = radius * (.80F + .10F * (i % 2));
            float x1 = Mth.cos(angle - width) * rr, z1 = Mth.sin(angle - width) * rr;
            float x2 = Mth.cos(angle + width) * rr, z2 = Mth.sin(angle + width) * rr;
            int a = (int)((70 + 30 * Mth.sin(age * .35F + i)) * fade);
            vertex(out, matrix, x1, 0F, z1, 255, 248, 212, a);
            vertex(out, matrix, x2, 0F, z2, 255, 248, 212, a);
            vertex(out, matrix, x2, -length, z2, 255, 248, 212, a);
            vertex(out, matrix, x1, -length, z1, 255, 248, 212, a);
        }
    }

    /** Independent batch, flushed after DomainSkyMaskRenderer's normal-priority event.
     * Keep LEQUAL depth testing: solid blocks and entities still occlude light normally. */
    @Mod.EventBusSubscriber(modid = "abyss", bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
    public static final class ArenaLightPass {
        private static final MultiBufferSource.BufferSource BUFFER =
                MultiBufferSource.immediate(new BufferBuilder(4096));

        @SubscribeEvent(priority = EventPriority.LOWEST)
        public static void afterSkyMask(RenderLevelStageEvent event) {
            if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES) return;
            Minecraft mc = Minecraft.getInstance();
            if (mc.level == null || !mc.level.dimension().equals(DomainDimension.ID)) return;
            Vec3 camera = event.getCamera().getPosition();
            float partial = event.getPartialTick();
            PoseStack poses = event.getPoseStack();
            try {
                for (Entity entity : mc.level.entitiesForRendering()) {
                    if (!(entity instanceof JacobsLadderPillarEntity beam) || beam.isRemoved()
                            || !beam.shouldRenderAtSqrDistance(beam.distanceToSqr(camera))
                            || !visible(beam, event.getFrustum())) continue;
                    poses.pushPose();
                    try {
                        poses.translate(Mth.lerp(partial, beam.xOld, beam.getX()) - camera.x,
                                Mth.lerp(partial, beam.yOld, beam.getY()) - camera.y,
                                Mth.lerp(partial, beam.zOld, beam.getZ()) - camera.z);
                        drawLight(beam, partial, poses, BUFFER);
                    } finally {
                        poses.popPose();
                    }
                }
            } finally {
                BUFFER.endBatch(LightRenderType.TYPE);
            }
        }
    }
    private static void cylinder(VertexConsumer out, Matrix4f matrix, float radius, float length,
                                 int r, int g, int b, int a) {
        for (int i = 0; i < SIDES; i++) {
            float x1 = radius * COS[i], z1 = radius * SIN[i];
            float x2 = radius * COS[i + 1], z2 = radius * SIN[i + 1];
            vertex(out, matrix, x1, 0F, z1, r, g, b, a);
            vertex(out, matrix, x2, 0F, z2, r, g, b, a);
            vertex(out, matrix, x2, -length, z2, r, g, b, a);
            vertex(out, matrix, x1, -length, z1, r, g, b, a);
        }
    }
    private static void vertex(VertexConsumer out, Matrix4f matrix, float x, float y, float z,
                               int r, int g, int b, int a) {
        out.vertex(matrix, x, y, z).color(r, g, b, a).endVertex();
    }
}
