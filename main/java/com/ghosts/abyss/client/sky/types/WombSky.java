package com.ghosts.abyss.client.sky.types;

import com.ghosts.abyss.client.sky.DomainSkyGeometry;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.BufferBuilder;
import java.util.Random;
import static com.ghosts.abyss.client.sky.DomainSkyGeometry.rgb;

public final class WombSky {
    private WombSky() {}

    public static VertexBuffer create() {
        return DomainSkyGeometry.build(32, 16, WombSky::color, WombSky::addStars);
    }

    private static int color(float x, float y, float z, float radius) {
        return rgb(1, 0, 0);
    }

    private static void addStars(BufferBuilder builder) {
        // Fixed seed keeps star positions stable.
        Random random = new Random(78341L);
        final int starCount = 128;
        final float radius = 47.5F;
        for (int i = 0; i < starCount; i++) {
            double y = random.nextDouble() * 2.0D - 1.0D;
            double angle = random.nextDouble() * Math.PI * 2.0D;
            double horizontal = Math.sqrt(1.0D - y * y);
            float nx = (float) (horizontal * Math.cos(angle));
            float ny = (float) y;
            float nz = (float) (horizontal * Math.sin(angle));
            float sideX = -nz;
            float sideZ = nx;
            float length = (float) Math.sqrt(sideX * sideX + sideZ * sideZ);
            if (length < 0.0001F) continue;
            sideX /= length;
            sideZ /= length;
            float upX = ny * sideZ;
            float upY = nz * sideX - nx * sideZ;
            float upZ = -ny * sideX;
            float size = 0.025F + random.nextFloat() * 0.045F;
            int red = 90 + random.nextInt(65);
            float cx = nx * radius;
            float cy = ny * radius;
            float cz = nz * radius;
            float[][] corners = {{-size, -size}, {-size, size}, {size, size}, {size, -size}};
            for (float[] corner : corners) {
                float sx = corner[0];
                float sy = corner[1];
                builder.vertex(cx + sideX * sx + upX * sy, cy + upY * sy,
                               cz + sideZ * sx + upZ * sy).color(red, 4, 9, 255).endVertex();
            }
        }
    }
}
