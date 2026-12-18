package com.ghosts.abyss.client.sky;

import com.ghosts.abyss.block.DomainSkyBlock.SkyType;
import com.ghosts.abyss.client.sky.types.BloodwaterSky;
import com.ghosts.abyss.client.sky.types.MahitoSky;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexBuffer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;

/** Shared render pass: draw every sky through its visible block-face mask. */
@Mod.EventBusSubscriber(modid = "abyss", value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class DomainSkyMaskRenderer {
    private DomainSkyMaskRenderer() {}

    public static void requestBoost() {
        DomainSkyCache.requestBoost();
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        DomainSkyCache.tick(Minecraft.getInstance());
        MahitoSky.tick(Minecraft.getInstance());
    }

    @SubscribeEvent
    public static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || DomainSkyCache.isEmpty()) return;

        mc.getMainRenderTarget().enableStencil();
        Vec3 camera = event.getCamera().getPosition();
        Matrix4f worldMatrix = new Matrix4f(event.getPoseStack().last().pose());
        worldMatrix.translate((float) -camera.x, (float) -camera.y, (float) -camera.z);
        Matrix4f skyMatrix = new Matrix4f(event.getPoseStack().last().pose());
        Matrix4f projection = event.getProjectionMatrix();

        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        RenderSystem.disableCull();
        // Foreground entities and blocks occlude the sky mask.
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(false);
        GL11.glEnable(GL11.GL_STENCIL_TEST);
        GL11.glStencilMask(0xFF);

        try {
            for (SkyType type : SkyType.values()) {
                GL11.glClearStencil(0);
                GL11.glClear(GL11.GL_STENCIL_BUFFER_BIT);
                RenderSystem.enableDepthTest();
                GL11.glStencilFunc(GL11.GL_ALWAYS, 1, 0xFF);
                GL11.glStencilOp(GL11.GL_KEEP, GL11.GL_KEEP, GL11.GL_REPLACE);
                RenderSystem.colorMask(false, false, false, false);

                boolean hasMasks = DomainSkyCache.drawMasks(type, worldMatrix, projection);
                VertexBuffer.unbind();
                RenderSystem.colorMask(true, true, true, true);
                if (!hasMasks) continue;

                // The mask is already depth-tested; the sky sphere itself is not.
                RenderSystem.disableDepthTest();
                GL11.glStencilMask(0x00);
                GL11.glStencilFunc(GL11.GL_EQUAL, 1, 0xFF);
                GL11.glStencilOp(GL11.GL_KEEP, GL11.GL_KEEP, GL11.GL_KEEP);

                VertexBuffer sky = DomainSkyGeometry.get(type);
                float oldFogStart = RenderSystem.getShaderFogStart();
                float oldFogEnd = RenderSystem.getShaderFogEnd();
                float[] oldFogColor = RenderSystem.getShaderFogColor().clone();
                try {
                    DomainSkyFog.apply(mc);
                    if (type == SkyType.BLOODWATER || type == SkyType.ANGEL || type == SkyType.PLUM) {
                        // These skies bake their colors into the gradient, independent of world fog.
                        RenderSystem.setShaderFogStart(10000F);
                        RenderSystem.setShaderFogEnd(10001F);
                    }
                    sky.bind();
                    sky.drawWithShader(skyMatrix, projection, GameRenderer.getPositionColorShader());
                    if (type == SkyType.MAHITO) {
                        VertexBuffer.unbind();
                        MahitoSky.renderDecorations(mc, camera, skyMatrix, projection);
                    } else if (type == SkyType.BLOODWATER) {
                        VertexBuffer.unbind();
                        BloodwaterSky.render(mc, camera, skyMatrix, projection);
                    }
                } finally {
                    VertexBuffer.unbind();
                    RenderSystem.setShaderFogStart(oldFogStart);
                    RenderSystem.setShaderFogEnd(oldFogEnd);
                    RenderSystem.setShaderFogColor(oldFogColor[0], oldFogColor[1], oldFogColor[2], oldFogColor[3]);
                }
                GL11.glStencilMask(0xFF);
                RenderSystem.enableDepthTest();
            }
        } finally {
            RenderSystem.colorMask(true, true, true, true);
            GL11.glStencilMask(0xFF);
            GL11.glDisable(GL11.GL_STENCIL_TEST);
            RenderSystem.depthMask(true);
            RenderSystem.enableDepthTest();
            RenderSystem.enableCull();
        }
    }
}
