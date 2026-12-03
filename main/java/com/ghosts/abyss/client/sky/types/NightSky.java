package com.ghosts.abyss.client.sky.types;

import com.ghosts.abyss.client.sky.DomainSkyGeometry;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.BufferBuilder;
import java.util.Random;
import static com.ghosts.abyss.client.sky.DomainSkyGeometry.rgb;

public final class NightSky {
    private NightSky() {}

    public static VertexBuffer create() {
        return DomainSkyGeometry.build(32, 16, NightSky::color, NightSky::addStars);
    }

    private static int color(float x, float y, float z, float radius) {
        float height = y / radius;
        float horizon = Math.max(0.0F, 1.0F - Math.abs(height));
        horizon = horizon * horizon * (3.0F - 2.0F * horizon);
        return rgb(Math.round(5.0F + 13.0F * horizon), Math.round(9.0F + 20.0F * horizon), Math.round(22.0F + 30.0F * horizon));
    }

    private static void addStars(BufferBuilder builder) {
        // Fixed seed keeps star positions stable.
        Random random = new Random(24681357L);
        final int starCount = 850;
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
            float size = 0.035F + random.nextFloat() * 0.055F;
            if (random.nextInt(18) == 0) size *= 1.6F;
            int brightness = 155 + random.nextInt(101);
            float cx = nx * radius;
            float cy = ny * radius;
            float cz = nz * radius;
            DomainSkyGeometry.starVertex(builder, cx, cy, cz, sideX, 0, sideZ,
                                         upX, upY, upZ, -size, -size, brightness);
            DomainSkyGeometry.starVertex(builder, cx, cy, cz, sideX, 0, sideZ,
                                         upX, upY, upZ, -size, size, brightness);
            DomainSkyGeometry.starVertex(builder, cx, cy, cz, sideX, 0, sideZ,
                                         upX, upY, upZ, size, size, brightness);
            DomainSkyGeometry.starVertex(builder, cx, cy, cz, sideX, 0, sideZ,
                                         upX, upY, upZ, size, -size, brightness);
        }
    }
}
