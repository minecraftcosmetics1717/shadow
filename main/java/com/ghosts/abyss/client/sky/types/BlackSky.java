package com.ghosts.abyss.client.sky.types;

import com.ghosts.abyss.client.sky.DomainSkyGeometry;
import com.mojang.blaze3d.vertex.VertexBuffer;
import static com.ghosts.abyss.client.sky.DomainSkyGeometry.rgb;

public final class BlackSky {
    private BlackSky() {}

    public static VertexBuffer create() {
        return DomainSkyGeometry.build(BlackSky::color);
    }

    private static int color(float x, float y, float z, float radius) {
        return rgb(0, 0, 0);
    }
}
