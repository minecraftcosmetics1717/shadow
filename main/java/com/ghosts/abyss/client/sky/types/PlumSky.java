package com.ghosts.abyss.client.sky.types;

import com.ghosts.abyss.client.sky.DomainSkyGeometry;
import com.mojang.blaze3d.vertex.VertexBuffer;

import static com.ghosts.abyss.client.sky.DomainSkyGeometry.rgb;

/** Uraume's white sky, fading to deep plum red only near the zenith. */
public final class PlumSky {
    private static final int ZENITH_RED = 0xAF1C1A;
    private static final float RED_START_HEIGHT = 0.55F;
    private static final float RED_FULL_HEIGHT = 0.94F;

    private PlumSky() {}

    public static VertexBuffer create() {
        return DomainSkyGeometry.build(PlumSky::color);
    }

    private static int color(float x, float y, float z, float radius) {
        float height = y / radius;
        float t = (height - RED_START_HEIGHT) / (RED_FULL_HEIGHT - RED_START_HEIGHT);
        t = Math.max(0F, Math.min(1F, t));
        t = t * t * (3F - 2F * t);

        return rgb(
                channel(ZENITH_RED >>> 16, t),
                channel(ZENITH_RED >>> 8, t),
                channel(ZENITH_RED, t)
        );
    }

    private static int channel(int redChannel, float t) {
        int target = redChannel & 255;
        return Math.round(255F + (target - 255F) * t);
    }
}
