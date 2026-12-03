package com.ghosts.abyss.client.sky.types;

import com.ghosts.abyss.client.sky.DomainSkyGeometry;
import com.mojang.blaze3d.vertex.VertexBuffer;
import static com.ghosts.abyss.client.sky.DomainSkyGeometry.rgb;

public final class GambleSky {
    private GambleSky() {}

    public static VertexBuffer create() {
        return DomainSkyGeometry.build(GambleSky::color);
    }

    private static int color(float x, float y, float z, float radius) {
        float height = y / radius;
        float middle = 1.0F - Math.abs(height);
        middle = Math.max(0.0F, middle);
        middle = middle * middle * (3.0F - 2.0F * middle);
        return rgb(Math.round(255F + (161F - 255F) * middle),
                   Math.round(255F + (231F - 255F) * middle),
                   Math.round(255F + (178F - 255F) * middle));
    }
}
