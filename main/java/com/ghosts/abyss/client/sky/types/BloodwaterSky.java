package com.ghosts.abyss.client.sky.types;

import com.ghosts.abyss.client.sky.DomainSkyGeometry;
import com.ghosts.abyss.domain.core.DomainDimension;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL14;

/** Static red water illusion: a low-resolution depth gradient and a single
 * world-anchored translucent surface quad, clipped by the existing sky stencil. */
public final class BloodwaterSky {
    private static final ResourceLocation SURFACE_TEXTURE =
            new ResourceLocation("abyss", "textures/sky/bloodwater_surface.png");
    private static final float EXTENT = DomainDimension.OUTER_RADIUS + 2F;
    // One full 16x16 Minecraft water frame per block. The standalone texture
    // uses repeat wrapping (Minecraft SimpleTexture's default, clamp=false).
    private static final float UV_PER_BLOCK = 1.0F;
    private static final float SURFACE_ALPHA = 0.58F;
    private static final float SURFACE_RED = 0.48F;
    private static final float SURFACE_GREEN = 0.045F;
    private static final float SURFACE_BLUE = 0.065F;
    private static final int HORIZON_RED = 42;
    private static final int DEEP_RED = 1;
    private static VertexBuffer surface;

    private BloodwaterSky() {}

    /** Darker looking straight into the depths, dark crimson near the horizon. */
    public static VertexBuffer create() {
        return DomainSkyGeometry.build(16, 8, (x, y, z, radius) -> {
            float depth = Math.max(0F, Math.min(1F, -y / radius));
            float fade = (1F - depth) * (1F - depth);
            return DomainSkyGeometry.rgb(
                    (int) (DEEP_RED + (HORIZON_RED - DEEP_RED) * fade),
                    (int) (2F * fade), (int) (5F * fade));
        }, null);
    }

    public static void render(Minecraft mc, Vec3 camera, Matrix4f pose, Matrix4f projection) {
        if (mc.level == null || mc.player == null || !mc.level.dimension().equals(DomainDimension.ID)) return;
        if (GameRenderer.getPositionTexColorShader() == null) return;
        int slot = (int) Math.round(mc.player.getX() / DomainDimension.SLOT_SPACING);
        if (slot < 0 || slot >= DomainDimension.MAX_SLOTS) return;
        double centerX = (double) slot * DomainDimension.SLOT_SPACING;
        double surfaceY = DomainDimension.CENTER_Y + 1.0D;
        if (camera.y < surfaceY - 0.01D) return;
        if (surface == null) surface = buildSurface();

        Matrix4f matrix = new Matrix4f(pose);
        matrix.translate((float) (centerX - camera.x), (float) (surfaceY - camera.y), (float) -camera.z);
        float[] oldColor = RenderSystem.getShaderColor().clone();
        int oldTexture = RenderSystem.getShaderTexture(0);
        boolean wasBlend = GL11.glIsEnabled(GL11.GL_BLEND);
        int srcRgb = GL11.glGetInteger(GL14.GL_BLEND_SRC_RGB);
        int dstRgb = GL11.glGetInteger(GL14.GL_BLEND_DST_RGB);
        int srcAlpha = GL11.glGetInteger(GL14.GL_BLEND_SRC_ALPHA);
        int dstAlpha = GL11.glGetInteger(GL14.GL_BLEND_DST_ALPHA);
        try {
            // Existing stencil already excludes foreground opaque geometry.
            RenderSystem.disableDepthTest();
            RenderSystem.depthMask(false);
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            RenderSystem.setShaderColor(SURFACE_RED, SURFACE_GREEN, SURFACE_BLUE, SURFACE_ALPHA);
            RenderSystem.setShaderTexture(0, SURFACE_TEXTURE);
            RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
            surface.bind();
            surface.drawWithShader(matrix, projection, GameRenderer.getPositionTexColorShader());
        } finally {
            VertexBuffer.unbind();
            RenderSystem.setShaderTexture(0, oldTexture);
            RenderSystem.setShaderColor(oldColor[0], oldColor[1], oldColor[2], oldColor[3]);
            RenderSystem.blendFuncSeparate(srcRgb, dstRgb, srcAlpha, dstAlpha);
            if (wasBlend) RenderSystem.enableBlend(); else RenderSystem.disableBlend();
            RenderSystem.setShader(GameRenderer::getPositionColorShader);
        }
    }

    private static VertexBuffer buildSurface() {
        BufferBuilder b = Tesselator.getInstance().getBuilder();
        b.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        // A single quad, repeated UVs; no per-block geometry and no animation.
        float repeat = 2F * EXTENT * UV_PER_BLOCK;
        b.vertex(-EXTENT, 0, -EXTENT).uv(0, 0).color(255, 255, 255, 255).endVertex();
        b.vertex(-EXTENT, 0, EXTENT).uv(0, repeat).color(255, 255, 255, 255).endVertex();
        b.vertex(EXTENT, 0, EXTENT).uv(repeat, repeat).color(255, 255, 255, 255).endVertex();
        b.vertex(EXTENT, 0, -EXTENT).uv(repeat, 0).color(255, 255, 255, 255).endVertex();
        VertexBuffer buffer = new VertexBuffer(VertexBuffer.Usage.STATIC);
        buffer.bind();
        buffer.upload(b.end());
        VertexBuffer.unbind();
        return buffer;
    }

    public static void clear() {
        if (surface != null) surface.close();
        surface = null;
    }
}
