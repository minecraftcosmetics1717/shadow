package com.ghosts.abyss.client.sky.types;

import com.ghosts.abyss.domain.core.DomainDimension;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/** One static, arena-anchored palm. Drawn with its own depth buffer through the sky stencil. */
final class MahitoFloorHandRenderer {
    private static final ResourceLocation MODEL = new ResourceLocation("abyss", "models/sky/mahito_floor_hand.json");
    private static final ResourceLocation TEXTURE = new ResourceLocation("abyss", "textures/block/mahito.png");

    private static final float SCALE = 24.0F;
    private static final float TOP_OFFSET = -1.0F;
    private static final float OFFSET_X = -2.0F;
    private static final float OFFSET_Z = 0.0F;
    private static final float YAW_DEGREES = 180.0F;

    private static VertexBuffer hand;
    private static VertexBuffer screen;
    private static TextureTarget target;
    private static ClientLevel level;
    private static boolean failed;

    private MahitoFloorHandRenderer() {}

    static void tick(Minecraft mc) {
        ClientLevel current = mc.level;
        if (current != level) {
            close();
            level = current;
        }
    }

    /** Called only after the Mahito sky gradient, while the visible sky stencil is active. */
    static void render(Minecraft mc, Vec3 camera, Matrix4f pose, Matrix4f projection) {
        if (failed || mc.level == null || mc.player == null
                || !mc.level.dimension().equals(DomainDimension.ID)) return;
        int slot = (int) Math.round(mc.player.getX() / DomainDimension.SLOT_SPACING);
        if (slot < 0 || slot >= DomainDimension.MAX_SLOTS) return;
        double centerX = (double) slot * DomainDimension.SLOT_SPACING + 0.5D;
        double centerZ = 0.5D;
        if (Math.abs(mc.player.getX() - centerX) > DomainDimension.OUTER_RADIUS + 2
                || Math.abs(mc.player.getZ() - centerZ) > DomainDimension.OUTER_RADIUS + 2) return;
        RenderTarget main = mc.getMainRenderTarget();
        if (main.width <= 0 || main.height <= 0 || GameRenderer.getPositionTexShader() == null) return;

        float[] oldColor = RenderSystem.getShaderColor().clone();
        int oldTexture = RenderSystem.getShaderTexture(0);
        int oldDepthFunc = GL11.glGetInteger(GL11.GL_DEPTH_FUNC);
        boolean wasBlend = GL11.glIsEnabled(GL11.GL_BLEND);
        try {
            // The real floor has an opaque barrier beneath it. Render the palm into a
            // transparent target instead, so that barrier cannot hide the model.
            GL11.glDisable(GL11.GL_STENCIL_TEST);
            ensureBuffers(mc, main.width, main.height);
            RenderSystem.setShaderColor(1F, 1F, 1F, 1F);
            RenderSystem.enableDepthTest();
            RenderSystem.depthFunc(GL11.GL_LEQUAL);
            RenderSystem.depthMask(true);
            target.setClearColor(0F, 0F, 0F, 0F);
            target.clear(Minecraft.ON_OSX);
            target.bindWrite(true);
            RenderSystem.setShader(GameRenderer::getPositionTexShader);
            RenderSystem.setShaderTexture(0, TEXTURE);

            Matrix4f matrix = new Matrix4f(pose);
            matrix.translate((float) (centerX + OFFSET_X - camera.x),
                    (float) (DomainDimension.CENTER_Y + TOP_OFFSET - camera.y),
                    (float) (centerZ + OFFSET_Z - camera.z));
            matrix.rotateY((float) Math.toRadians(YAW_DEGREES));
            hand.bind();
            hand.drawWithShader(matrix, projection, GameRenderer.getPositionTexShader());
            VertexBuffer.unbind();

            // Composite only onto sky pixels. The world's depth buffer remains untouched.
            main.bindWrite(true);
            RenderSystem.disableDepthTest();
            RenderSystem.depthMask(false);
            GL11.glEnable(GL11.GL_STENCIL_TEST);
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            RenderSystem.setShaderTexture(0, target.getColorTextureId());
            Matrix4f identity = new Matrix4f();
            screen.bind();
            screen.drawWithShader(identity, identity, GameRenderer.getPositionTexShader());
        } catch (Exception e) {
            // Keep the gradient usable if an asset or framebuffer fails.
            failed = true;
            System.err.println("[Abyss] Mahito floor hand disabled for this level: " + e);
        } finally {
            VertexBuffer.unbind();
            main.bindWrite(true);
            GL11.glEnable(GL11.GL_STENCIL_TEST);
            RenderSystem.disableDepthTest();
            RenderSystem.depthMask(false);
            RenderSystem.depthFunc(oldDepthFunc);
            RenderSystem.setShaderColor(oldColor[0], oldColor[1], oldColor[2], oldColor[3]);
            RenderSystem.setShaderTexture(0, oldTexture);
            RenderSystem.setShader(GameRenderer::getPositionColorShader);
            if (wasBlend) RenderSystem.enableBlend(); else RenderSystem.disableBlend();
        }
    }

    private static void ensureBuffers(Minecraft mc, int width, int height) throws Exception {
        if (hand == null) hand = buildHand(mc);
        if (screen == null) {
            BufferBuilder b = Tesselator.getInstance().getBuilder();
            b.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
            b.vertex(-1, -1, 0).uv(0, 0).endVertex();
            b.vertex(1, -1, 0).uv(1, 0).endVertex();
            b.vertex(1, 1, 0).uv(1, 1).endVertex();
            b.vertex(-1, 1, 0).uv(0, 1).endVertex();
            screen = upload(b);
        }
        if (target == null) {
            target = new TextureTarget(width, height, true, Minecraft.ON_OSX);
        } else if (target.width != width || target.height != height) {
            target.resize(width, height, Minecraft.ON_OSX);
        }
    }

    private static void close() {
        if (hand != null) hand.close();
        if (screen != null) screen.close();
        if (target != null) target.destroyBuffers();
        hand = null;
        screen = null;
        target = null;
        failed = false;
    }

    private record Vertex(float x, float y, float z, float u, float v) {}

    private static VertexBuffer buildHand(Minecraft mc) throws Exception {
        List<Vertex> vertices = new ArrayList<>();
        try (var input = mc.getResourceManager().open(MODEL);
             var reader = new InputStreamReader(input, StandardCharsets.UTF_8)) {
            JsonObject root = JsonParser.parseReader(reader).getAsJsonObject();
            for (JsonElement element : root.getAsJsonArray("elements")) {
                appendElement(vertices, element.getAsJsonObject());
            }
        }
        if (vertices.isEmpty()) throw new IllegalArgumentException("Empty floor hand model");
        float minX = Float.POSITIVE_INFINITY, minZ = Float.POSITIVE_INFINITY;
        float maxX = Float.NEGATIVE_INFINITY, maxY = Float.NEGATIVE_INFINITY, maxZ = Float.NEGATIVE_INFINITY;
        for (Vertex v : vertices) {
            minX = Math.min(minX, v.x); maxX = Math.max(maxX, v.x);
            maxY = Math.max(maxY, v.y);
            minZ = Math.min(minZ, v.z); maxZ = Math.max(maxZ, v.z);
        }
        float centerX = (minX + maxX) * 0.5F;
        float centerZ = (minZ + maxZ) * 0.5F;
        float scale = SCALE / 16.0F;
        BufferBuilder b = Tesselator.getInstance().getBuilder();
        b.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
        for (Vertex v : vertices) {
            b.vertex((v.x - centerX) * scale, (v.y - maxY) * scale, (v.z - centerZ) * scale)
                    .uv(v.u, v.v).endVertex();
        }
        return upload(b);
    }

    private static VertexBuffer upload(BufferBuilder b) {
        VertexBuffer buffer = new VertexBuffer(VertexBuffer.Usage.STATIC);
        buffer.bind();
        buffer.upload(b.end());
        VertexBuffer.unbind();
        return buffer;
    }

    private static float[] vec(JsonArray a) {
        return new float[]{a.get(0).getAsFloat(), a.get(1).getAsFloat(), a.get(2).getAsFloat()};
    }

    private static void appendElement(List<Vertex> out, JsonObject element) {
        float[] lo = vec(element.getAsJsonArray("from"));
        float[] hi = vec(element.getAsJsonArray("to"));
        float[] origin = {8, 8, 8};
        float[] angles = {0, 0, 0};
        if (element.has("rotation")) {
            JsonObject rotation = element.getAsJsonObject("rotation");
            if (rotation.has("origin")) origin = vec(rotation.getAsJsonArray("origin"));
            if (rotation.has("axis") && rotation.has("angle")) {
                int axis = "xyz".indexOf(rotation.get("axis").getAsString());
                if (axis >= 0) angles[axis] = rotation.get("angle").getAsFloat();
            } else {
                String[] axes = {"x", "y", "z"};
                for (int i = 0; i < 3; i++) if (rotation.has(axes[i])) angles[i] = rotation.get(axes[i]).getAsFloat();
            }
        }
        float x0 = lo[0], y0 = lo[1], z0 = lo[2], x1 = hi[0], y1 = hi[1], z1 = hi[2];
        String[] names = {"north", "south", "west", "east", "up", "down"};
        // Vanilla FaceInfo corner order, paired with BlockFaceUV's four corners.
        float[][][] corners = {
                {{x1,y1,z0},{x1,y0,z0},{x0,y0,z0},{x0,y1,z0}},
                {{x0,y1,z1},{x0,y0,z1},{x1,y0,z1},{x1,y1,z1}},
                {{x0,y1,z0},{x0,y0,z0},{x0,y0,z1},{x0,y1,z1}},
                {{x1,y1,z1},{x1,y0,z1},{x1,y0,z0},{x1,y1,z0}},
                {{x0,y1,z0},{x0,y1,z1},{x1,y1,z1},{x1,y1,z0}},
                {{x0,y0,z1},{x0,y0,z0},{x1,y0,z0},{x1,y0,z1}}
        };
        JsonObject faces = element.getAsJsonObject("faces");
        for (int face = 0; face < names.length; face++) {
            if (!faces.has(names[face])) continue;
            JsonObject f = faces.getAsJsonObject(names[face]);
            JsonArray uv = f.getAsJsonArray("uv");
            if (uv == null) continue;
            float u0 = uv.get(0).getAsFloat()/16F, v0 = uv.get(1).getAsFloat()/16F;
            float u1 = uv.get(2).getAsFloat()/16F, v1 = uv.get(3).getAsFloat()/16F;
            float[][] coords = {{u0,v0},{u0,v1},{u1,v1},{u1,v0}};
            int turns = f.has("rotation") ? Math.floorMod(f.get("rotation").getAsInt()/90,4) : 0;
            for (int i = 0; i < 4; i++) {
                float[] p = corners[face][i];
                rotate(p, origin, angles);
                float[] t = coords[(i + turns) % 4];
                out.add(new Vertex(p[0], p[1], p[2], t[0], t[1]));
            }
        }
    }

    /** Newer Blockbench exports rotate about X, then Y, then Z. Also handles legacy single-axis elements. */
    private static void rotate(float[] p, float[] origin, float[] angles) {
        for (int i = 0; i < 3; i++) p[i] -= origin[i];
        for (int axis = 0; axis < 3; axis++) {
            if (angles[axis] == 0) continue;
            int a = (axis + 1) % 3, b = (axis + 2) % 3;
            double radians = Math.toRadians(angles[axis]);
            double cos = Math.cos(radians), sin = Math.sin(radians);
            float pa = p[a], pb = p[b];
            p[a] = (float) (pa * cos - pb * sin);
            p[b] = (float) (pa * sin + pb * cos);
        }
        for (int i = 0; i < 3; i++) p[i] += origin[i];
    }
}
