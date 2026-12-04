package com.ghosts.abyss.client.sky.types;

import com.ghosts.abyss.client.sky.DomainSkyGeometry;
import com.mojang.blaze3d.vertex.VertexBuffer;
import static com.ghosts.abyss.client.sky.DomainSkyGeometry.rgb;

public final class SukunaSky {
    private SukunaSky() {}

    public static VertexBuffer create() {
        return DomainSkyGeometry.build(SukunaSky::color);
    }

    private static int color(float x, float y, float z, float radius) {
        float height = y / radius;
        float t = Math.max(0.0F, Math.min(1.0F,
                (height + 1.0F) * 0.5F));

        t = t * t * (3.0F - 2.0F * t);

        return rgb(
                Math.round(240.0F * (1.0F - t)),
                0,
                Math.round(16.0F * (1.0F - t))
        );
    }
}