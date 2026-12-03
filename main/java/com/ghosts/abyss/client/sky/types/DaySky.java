package com.ghosts.abyss.client.sky.types;

import com.ghosts.abyss.client.sky.DomainSkyGeometry;
import com.mojang.blaze3d.vertex.VertexBuffer;
import static com.ghosts.abyss.client.sky.DomainSkyGeometry.rgb;

public final class DaySky {
    private DaySky() {}

    public static VertexBuffer create() {
        return DomainSkyGeometry.build(DaySky::color);
    }

    private static int color(float x, float y, float z, float radius) {
        float blend = (1F - y / radius) * 0.5F;
        return rgb((int) (55 + 145 * blend), (int) (125 + 95 * blend), 255);
    }
}
