package com.ghosts.abyss.client.sky.types;

import com.ghosts.abyss.client.sky.DomainSkyGeometry;
import com.mojang.blaze3d.vertex.VertexBuffer;
import static com.ghosts.abyss.client.sky.DomainSkyGeometry.rgb;

public final class MountainSky {
    private MountainSky() {}

    public static VertexBuffer create() {
        return DomainSkyGeometry.build(MountainSky::color);
    }

    private static int color(float x, float y, float z, float radius) {
        float height = y / radius;
        float t = Math.max(0.0F, Math.min(1.0F, (height + 1.0F) * 0.5F));
        t = t * t * (3.0F - 2.0F * t);
        return rgb(Math.round(164.0F * (1.0F - t) + 88.0F * t),
                   Math.round(106.0F * (1.0F - t) + 53.0F * t),
                   Math.round(75.0F * (1.0F - t) + 47.0F * t));
    }
}
