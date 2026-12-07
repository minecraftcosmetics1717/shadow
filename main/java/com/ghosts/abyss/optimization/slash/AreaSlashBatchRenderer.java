package com.ghosts.abyss.optimization.slash;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;

import java.util.concurrent.ThreadLocalRandom;

/** Client only. Preserve JC-S's two textures, geometry, random ranges and infinite projection. */
public final class AreaSlashBatchRenderer {
    private static final ResourceLocation EMITTER_ID = new ResourceLocation("jujutsucrafts", "entity_render_slash");
    private static final ResourceLocation TEXTURE_A = new ResourceLocation("jujutsucrafts", "textures/slash_itadori.png");
    private static final ResourceLocation TEXTURE_B = new ResourceLocation("jujutsucrafts", "textures/slash_itadori2.png");
    private static final int QUADS = 250;
    private static final float RAD = (float) (Math.PI / 180D);
    private static Batch a, b;
    private AreaSlashBatchRenderer() {}

    /** False means the native renderer should run instead. */
    public static boolean render(RenderLevelStageEvent event) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        ShaderInstance shader = GameRenderer.getPositionTexColorShader();
        if (level == null || event.getCamera().getEntity() == null) return true;
        if (shader == null) return false;
        EntityType<?> emitter = BuiltInRegistries.ENTITY_TYPE.getOptional(EMITTER_ID).orElse(null);
        if (emitter == null) return false;
        Vec3 camera = event.getCamera().getPosition();
        Matrix4f transform = null;
        ThreadLocalRandom rng = null;
        boolean begun = false;
        for (Entity e : level.entitiesForRendering()) {
            if (e.getType() != emitter) continue;
            // Lazy allocation: no GPU/buffer work when there are no area slashes.
            if (!begun) {
                if (a == null) { a = new Batch(); b = new Batch(); }
                a.begin(); b.begin(); begun = true;
                transform = new Matrix4f();
                rng = ThreadLocalRandom.current();
            }
            for (int i = 0; i < QUADS; i++) {
                boolean first = rng.nextBoolean();
                float x = (float) (e.getX() - camera.x + (rng.nextDouble() - .5D) * 100D);
                float y = (float) (e.getY() - camera.y + (rng.nextDouble() - .2D) * 100D);
                float z = (float) (e.getZ() - camera.z + (rng.nextDouble() - .5D) * 100D);
                float yaw = (rng.nextBoolean() ? 90F : 0F) + jitter(rng);
                float pitch = 90F + jitter(rng), roll = jitter(rng);
                float sx = (first ? 10F : 70F) * size(rng);
                float sy = 70F * size(rng), sz = (first ? 70F : 10F) * size(rng);
                // Exact original order: negative Y, positive X, negative Z.
                transform.translation(x, y, z).rotateY(-yaw * RAD)
                        .rotateX(pitch * RAD).rotateZ(-roll * RAD).scale(sx, sy, sz);
                (first ? a : b).quad(transform);
            }
        }
        if (!begun) return true;
        Matrix4f projection = new Matrix4f(event.getProjectionMatrix());
        projection.m22(-1F); projection.m32(-.1F);
        Matrix4f view = event.getPoseStack().last().pose();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        RenderSystem.depthMask(true);
        RenderSystem.setShaderColor(1F, 1F, 1F, 1F);
        try {
            a.draw(TEXTURE_A, view, projection, shader);
            b.draw(TEXTURE_B, view, projection, shader);
        } finally {
            VertexBuffer.unbind();
            RenderSystem.setShaderColor(1F, 1F, 1F, 1F);
            RenderSystem.defaultBlendFunc();
            RenderSystem.disableBlend();
            RenderSystem.enableCull();
            RenderSystem.enableDepthTest();
            RenderSystem.depthMask(true);
        }
        return true;
    }

    private static float jitter(ThreadLocalRandom r) { return (r.nextFloat() - .5F) * 20F; }
    private static float size(ThreadLocalRandom r) { return (r.nextFloat() + 2F) * .5F; }

    private static final class Batch {
        private final BufferBuilder builder = new BufferBuilder(32 * 1024);
        private final VertexBuffer buffer = new VertexBuffer(VertexBuffer.Usage.DYNAMIC);
        private int count;
        void begin() { count = 0; }
        void quad(Matrix4f matrix) {
            if (count++ == 0) builder.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
            vertex(matrix, .5F, .5F, 0F, 0F);
            vertex(matrix, .5F, -.5F, 0F, 1F);
            vertex(matrix, -.5F, -.5F, 1F, 1F);
            vertex(matrix, -.5F, .5F, 1F, 0F);
        }
        private void vertex(Matrix4f matrix, float x, float z, float u, float v) {
            builder.vertex(matrix, x, 0F, z).uv(u, v).color(255, 255, 255, 255).endVertex();
        }
        void draw(ResourceLocation texture, Matrix4f view, Matrix4f projection, ShaderInstance shader) {
            if (count == 0) return;
            RenderSystem.setShaderTexture(0, texture);
            buffer.bind();
            buffer.upload(builder.end());
            buffer.drawWithShader(view, projection, shader);
        }
    }
}
