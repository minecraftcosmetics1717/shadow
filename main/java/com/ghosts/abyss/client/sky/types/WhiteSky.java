package com.ghosts.abyss.client.sky.types;

import com.ghosts.abyss.client.sky.DomainSkyGeometry;
import com.mojang.blaze3d.vertex.VertexBuffer;
import static com.ghosts.abyss.client.sky.DomainSkyGeometry.rgb;

public final class WhiteSky {
    private WhiteSky() {}

    public static VertexBuffer create() {
        return DomainSkyGeometry.build(WhiteSky::color);
    }

    private static int color(float x, float y, float z, float radius) {
        return rgb(255, 255, 255);
    }
}
