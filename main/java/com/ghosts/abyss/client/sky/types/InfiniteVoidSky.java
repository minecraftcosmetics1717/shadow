package com.ghosts.abyss.client.sky.types;

import com.ghosts.abyss.client.sky.DomainSkyGeometry;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.BufferBuilder;
import java.util.Random;
import static com.ghosts.abyss.client.sky.DomainSkyGeometry.rgb;

public final class InfiniteVoidSky {
    private InfiniteVoidSky() {}

    public static VertexBuffer create() {
        return DomainSkyGeometry.build(64, 64, InfiniteVoidSky::color, InfiniteVoidSky::addStars);
    }

    private static int color(float x, float y, float z, float radius) {
        float middle = (float) Math.pow(Math.max(0F, 1F - Math.abs(y / radius)), 1.35);
        return rgb(Math.round(26F * middle), Math.round(32F * middle), Math.round(44F * middle));
    }

    private static void addStars(BufferBuilder builder) {
        // Fixed seed keeps star positions stable.
        Random random = new Random(108L);
        final int starCount = 350;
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
            float size = 0.045F + random.nextFloat() * 0.075F;
            if (random.nextInt(12) == 0) size *= 1.5F;
            int brightness = 165 + random.nextInt(91);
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
