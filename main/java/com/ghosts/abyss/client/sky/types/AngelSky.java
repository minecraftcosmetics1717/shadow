package com.ghosts.abyss.client.sky.types;

import com.ghosts.abyss.client.sky.DomainSkyGeometry;
import com.mojang.blaze3d.vertex.VertexBuffer;

import static com.ghosts.abyss.client.sky.DomainSkyGeometry.rgb;

/** Warm gold near the horizon and lower sky, fading to white above. */
public final class AngelSky {
    private static final int LOWER_GOLD = 0xE5AA38;
    private static final int HORIZON_GOLD = 0xFFD25C;
    private static final int ZENITH_WHITE = 0xFFFFFF;
    private static final float WHITE_HEIGHT = 0.88F;

    private AngelSky() {}

    public static VertexBuffer create() {
        return DomainSkyGeometry.build(AngelSky::color);
    }

    private static int color(float x, float y, float z, float radius) {
        float height = y / radius;
        if (height < 0F) {
            return blend(LOWER_GOLD, HORIZON_GOLD, smooth(height + 1F));
        }
        return blend(HORIZON_GOLD, ZENITH_WHITE, smooth(height / WHITE_HEIGHT));
    }

    private static float smooth(float t) {
        t = Math.max(0F, Math.min(1F, t));
        return t * t * (3F - 2F * t);
    }

    private static int blend(int from, int to, float t) {
        return rgb(
                channel(from >>> 16, to >>> 16, t),
                channel(from >>> 8, to >>> 8, t),
                channel(from, to, t)
        );
    }

    private static int channel(int from, int to, float t) {
        int a = from & 255;
        int b = to & 255;
        return Math.round(a + (b - a) * t);
    }
}
