package com.ghosts.abyss.client.sky.types;

import com.ghosts.abyss.domain.core.DomainDimension;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;

import java.util.Random;

/** Static, arena-anchored hand web, drawn only through the Mahito sky stencil. */
final class MahitoCeilingWebRenderer {
    // Heights measured from the arena floor. The real ceiling is 64 blocks up.
    private static final double NEAR_HEIGHT = DomainDimension.OUTER_RADIUS + 2.0;
    private static final double FAR_HEIGHT = NEAR_HEIGHT + 31.0;
    private static final double NEAR_RADIUS = 176.0;
    private static final double FAR_RADIUS = 240.0;
    private static final double NEAR_SPACING = 26.0;
    private static final double FAR_SPACING = 39.0;
    // Keeps the illusion inside the projection's far plane without changing its angles.
    private static final float PROJECTION_SCALE = 0.20F;
    private static final long SEED = 0x4D414849544FL;

    private static VertexBuffer mesh;
    private static ClientLevel level;
    private static boolean failed;

    private MahitoCeilingWebRenderer() {}

    static void tick(Minecraft mc) {
        if (mc.level != level) {
            close();
            level = mc.level;
        }
    }

    static void render(Minecraft mc, Vec3 camera, Matrix4f pose, Matrix4f projection) {
        if (failed || mc.level == null || mc.player == null
                || !mc.level.dimension().equals(DomainDimension.ID)) return;
        int slot = (int) Math.round(mc.player.getX() / DomainDimension.SLOT_SPACING);
        if (slot < 0 || slot >= DomainDimension.MAX_SLOTS) return;
        double cx = (double) slot * DomainDimension.SLOT_SPACING + 0.5;
        double cz = 0.5;
        if (Math.abs(mc.player.getX() - cx) > DomainDimension.OUTER_RADIUS + 2
                || Math.abs(mc.player.getZ() - cz) > DomainDimension.OUTER_RADIUS + 2) return;
        if (GameRenderer.getPositionColorShader() == null) return;

        boolean wasBlend = GL11.glIsEnabled(GL11.GL_BLEND);
        float[] oldColor = RenderSystem.getShaderColor().clone();
        float oldFogStart = RenderSystem.getShaderFogStart();
        float oldFogEnd = RenderSystem.getShaderFogEnd();
        try {
            if (mesh == null) mesh = build();
            // The enclosing renderer already masks out terrain and foreground entities.
            // Leave world depth and stencil untouched. Far layer is baked first.
            RenderSystem.setShader(GameRenderer::getPositionColorShader);
            RenderSystem.setShaderColor(1F, 1F, 1F, 1F);
            RenderSystem.setShaderFogStart(10000F);
            RenderSystem.setShaderFogEnd(20000F);
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            Matrix4f matrix = new Matrix4f(pose);
            matrix.scale(PROJECTION_SCALE);
            matrix.translate((float) (cx - camera.x),
                    (float) (DomainDimension.CENTER_Y - camera.y),
                    (float) (cz - camera.z));
            mesh.bind();
            mesh.drawWithShader(matrix, projection, GameRenderer.getPositionColorShader());
        } catch (Exception e) {
            failed = true;
            System.err.println("[Abyss] Mahito ceiling web disabled for this level: " + e);
        } finally {
            VertexBuffer.unbind();
            RenderSystem.setShaderFogStart(oldFogStart);
            RenderSystem.setShaderFogEnd(oldFogEnd);
            RenderSystem.setShaderColor(oldColor[0], oldColor[1], oldColor[2], oldColor[3]);
            if (wasBlend) RenderSystem.enableBlend(); else RenderSystem.disableBlend();
        }
    }

    private static void close() {
        if (mesh != null) mesh.close();
        mesh = null;
        failed = false;
    }

    private static VertexBuffer build() {
        // All geometry, variation and shading generated once, not every frame.
        BufferBuilder b = new BufferBuilder(2 * 1024 * 1024);
        b.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        layer(b, new Random(SEED + 1), FAR_HEIGHT, FAR_RADIUS, FAR_SPACING, false);
        layer(b, new Random(SEED), NEAR_HEIGHT, NEAR_RADIUS, NEAR_SPACING, true);
        VertexBuffer result = new VertexBuffer(VertexBuffer.Usage.STATIC);
        try {
            result.bind();
            result.upload(b.end());
            return result;
        } catch (RuntimeException e) {
            result.close();
            throw e;
        } finally {
            VertexBuffer.unbind();
        }
    }

    private static void layer(BufferBuilder b, Random random, double height,
                              double radius, double spacing, boolean near) {
        int range = (int) Math.ceil(radius / spacing);
        int size = range * 2 + 1;
        Vec3[][] nodes = new Vec3[size][size];
        for (int i = 0; i < size; i++) {
            for (int j = 0; j < size; j++) {
                double x = (i - range) * spacing + jitter(random, spacing * 0.32);
                double z = (j - range) * spacing + jitter(random, spacing * 0.32);
                double y = height + jitter(random, near ? 5.0 : 9.0);
                nodes[i][j] = new Vec3(x, y, z);
            }
        }
        for (int i = 0; i < size; i++) {
            for (int j = 0; j < size; j++) {
                Vec3 a = nodes[i][j];
                if (radial(a) > radius + spacing) continue;
                // Irregular lattice, with missing edges and occasional diagonals.
                if (i + 1 < size && random.nextDouble() < 0.86)
                    edge(b, random, a, nodes[i+1][j], radius, near);
                if (j + 1 < size && random.nextDouble() < 0.86)
                    edge(b, random, a, nodes[i][j+1], radius, near);
                if (i + 1 < size && j + 1 < size && random.nextDouble() < 0.28) {
                    if (random.nextBoolean()) edge(b, random, a, nodes[i+1][j+1], radius, near);
                    else edge(b, random, nodes[i+1][j], nodes[i][j+1], radius, near);
                }
            }
        }
    }

    private static void edge(BufferBuilder b, Random random, Vec3 a, Vec3 z,
                             double radius, boolean near) {
        Vec3 mid = a.add(z).scale(0.5);
        if (radial(mid) >= radius) return;
        Vec3 dir = flat(z.subtract(a));
        if (dir.lengthSqr() < 0.01) return;
        Vec3 side = side(dir);
        double width = (near ? 1.45 : 2.05) * (0.78 + random.nextDouble() * 0.55);
        mid = mid.add(side.scale(jitter(random, 2.8))).add(0, -random.nextDouble() * 4.0, 0);
        // Two opposing arms reach across each opening and overlap at their blunt ends.
        Vec3 wristA = mid.subtract(dir.scale(width * 0.8)).add(side.scale(width * 0.35));
        Vec3 wristB = mid.add(dir.scale(width * 0.8)).subtract(side.scale(width * 0.35));
        int tone = random.nextInt(13) - 6;
        Shade shade = new Shade(radius, near, tone);
        arm(b, random, a, wristA, dir, width, shade);
        arm(b, random, z, wristB, dir.scale(-1), width * 0.93, shade);
    }

    /** Exactly two segments per arm: upper arm and forearm, joined at one elbow. */
    private static void arm(BufferBuilder b, Random random, Vec3 root, Vec3 wrist,
                            Vec3 reachDirection, double width, Shade shade) {
        Vec3 d = flat(wrist.subtract(root));
        Vec3 s = side(d);
        // Preserve the original random sequence so the rest of the lattice
        // keeps the same nodes, connections, widths and colors.
        double shoulderVariation = jitter(random, 1.5);
        double elbowVariation = jitter(random, 3.4);
        double forearmVariation = jitter(random, 1.0);
        Vec3 elbow = root.lerp(wrist, 0.53)
                .add(s.scale(elbowVariation + (shoulderVariation + forearmVariation) * 0.25))
                .add(0, -1.4, 0);

        // Fold the old fingerless palm into the forearm, not a third segment.
        // Keep the original reach so opposing arms still overlap.
        Vec3 end = wrist.add(reachDirection.scale(width * 1.75))
                .add(0, -width * 0.23, 0);
        double halfWidth = width * 0.84;
        ribbon(b, new Vec3[]{root, elbow, end},
                new double[]{halfWidth, halfWidth, halfWidth}, shade);
    }

    /** Rectangular cross-sections, with flat-colored faces like a Blockbench model.
     * Keep joints connected and preserve the original radial fade. No lighting pass is needed.
     */
    private static void ribbon(BufferBuilder b, Vec3[] points, double[] widths, Shade shade) {
        int count = points.length;
        Vec3[] left = new Vec3[count], right = new Vec3[count];
        Vec3[] bottomLeft = new Vec3[count], bottomRight = new Vec3[count];
        for (int i = 0; i < count; i++) {
            Vec3 before = points[Math.max(0, i-1)];
            Vec3 after = points[Math.min(count-1, i+1)];
            Vec3 normal = side(flat(after.subtract(before))).scale(widths[i]);
            left[i] = points[i].add(normal);
            right[i] = points[i].subtract(normal);
            // Widths are half-widths; 1.55 gives a nearly square, blocky arm.
            double thickness = widths[i] * 1.55;
            bottomLeft[i] = left[i].add(0, -thickness, 0);
            bottomRight[i] = right[i].add(0, -thickness, 0);
        }
        for (int i = 0; i < count-1; i++) {
            int j = i+1;
            // Two vertical faces with constant, distinct shades; no rounded ridge.
            face(b, left[i], left[j], bottomLeft[j], bottomLeft[i], shade, .68);
            face(b, right[j], right[i], bottomRight[i], bottomRight[j], shade, .82);
            // Flat underside, drawn last as the web is viewed from below.
            face(b, bottomLeft[i], bottomLeft[j], bottomRight[j], bottomRight[i], shade, 1.0);
        }
        // Square tips at the ends of each strip.
        face(b, left[0], bottomLeft[0], bottomRight[0], right[0], shade, .74);
        int last = count - 1;
        face(b, right[last], bottomRight[last], bottomLeft[last], left[last], shade, .74);
    }

    private static void face(BufferBuilder b, Vec3 a, Vec3 c, Vec3 d, Vec3 e,
                             Shade shade, double light) {
        vertex(b, a, shade, light);
        vertex(b, c, shade, light);
        vertex(b, d, shade, light);
        vertex(b, e, shade, light);
    }

    private record Shade(double radius, boolean near, int tone) {}

    private static void vertex(BufferBuilder b, Vec3 p, Shade shade, double light) {
        // Farther connections fade to transparent, so the lattice has no visible rim.
        double t = Math.max(0.0, Math.min(1.0, (radial(p) - shade.radius*.40) / (shade.radius*.60)));
        double fade = 1.0 - t*t*(3.0 - 2.0*t);
        int alpha = (int) ((shade.near ? 242 : 130) * fade);
        int tone = shade.tone;
        int r = clamp((int) (((shade.near ? 105 : 57) + tone) * light));
        int g = clamp((int) (((shade.near ? 84 : 42) + tone) * light));
        int bl = clamp((int) (((shade.near ? 117 : 73) + tone) * light));
        b.vertex(p.x, p.y, p.z).color(r,g,bl,alpha).endVertex();
    }

    private static Vec3 flat(Vec3 v) { return new Vec3(v.x, 0, v.z).normalize(); }
    private static Vec3 side(Vec3 d) { return new Vec3(-d.z, 0, d.x); }
    private static double radial(Vec3 p) { return Math.hypot(p.x, p.z); }
    private static double jitter(Random r, double amplitude) { return (r.nextDouble()*2-1)*amplitude; }
    private static int clamp(int v) { return Math.max(0, Math.min(255, v)); }
}
