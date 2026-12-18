package com.ghosts.abyss.client.sky;

import com.ghosts.abyss.block.DomainSkyBlock.SkyType;
import com.ghosts.abyss.client.sky.types.*;
import com.mojang.blaze3d.vertex.*;
import java.util.EnumMap;
import java.util.function.Consumer;

/** Shared sphere geometry and one lazily-built vertex buffer per sky type. */
public final class DomainSkyGeometry {
    private static final EnumMap<SkyType, VertexBuffer> SKIES = new EnumMap<>(SkyType.class);
    private static final float RADIUS = 48F;
    private DomainSkyGeometry() {}

    @FunctionalInterface
    public interface SkyColor {
        int rgb(float x, float y, float z, float radius);
    }

    static VertexBuffer get(SkyType type) {
        VertexBuffer sky = SKIES.get(type);
        if (sky == null) {
            sky = switch (type) {
                case DAY -> DaySky.create();
                case NIGHT -> NightSky.create();
                case MAHITO -> MahitoSky.create();
                case BLACK -> BlackSky.create();
                case WHITE -> WhiteSky.create();
                case WOMB -> WombSky.create();
                case INFINITE_VOID -> InfiniteVoidSky.create();
                case MOUNTAIN -> MountainSky.create();
                case GAMBLE -> GambleSky.create();
                case BLOODWATER -> BloodwaterSky.create();
                case SUKUNA -> SukunaSky.create();
                case ANGEL -> AngelSky.create();
                case PLUM -> PlumSky.create();
            };
            SKIES.put(type, sky);
        }
        return sky;
    }

    static void clear() {
        for (VertexBuffer sky : SKIES.values()) sky.close();
        SKIES.clear();
        BloodwaterSky.clear();
    }

    /** Standard 32 x 16 sphere, without extra geometry. */
    public static VertexBuffer build(SkyColor color) {
        return build(32, 16, color, null);
    }

    /** Custom resolution and optional additional quads, e.g. stars. */
    public static VertexBuffer build(int horizontal, int vertical, SkyColor color, Consumer<BufferBuilder> extras) {
        BufferBuilder builder = Tesselator.getInstance().getBuilder();
        builder.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        for (int iy = 0; iy < vertical; iy++) {
            double t0 = Math.PI * iy / vertical;
            double t1 = Math.PI * (iy + 1) / vertical;
            for (int ix = 0; ix < horizontal; ix++) {
                double p0 = Math.PI * 2 * ix / horizontal;
                double p1 = Math.PI * 2 * (ix + 1) / horizontal;
                skyVertex(builder, color, RADIUS, t0, p0);
                skyVertex(builder, color, RADIUS, t1, p0);
                skyVertex(builder, color, RADIUS, t1, p1);
                skyVertex(builder, color, RADIUS, t0, p1);
            }
        }
        if (extras != null) extras.accept(builder);
        VertexBuffer buffer = new VertexBuffer(VertexBuffer.Usage.STATIC);
        buffer.bind();
        buffer.upload(builder.end());
        VertexBuffer.unbind();
        return buffer;
    }

    private static void skyVertex(BufferBuilder builder, SkyColor color, float radius, double theta, double phi) {
        float x = (float) (Math.sin(theta) * Math.cos(phi) * radius);
        float y = (float) (Math.cos(theta) * radius);
        float z = (float) (Math.sin(theta) * Math.sin(phi) * radius);
        int rgb = color.rgb(x, y, z, radius);
        builder.vertex(x, y, z).color((rgb >>> 16) & 255, (rgb >>> 8) & 255, rgb & 255, 255).endVertex();
    }

    public static int rgb(int red, int green, int blue) {
        return (red << 16) | (green << 8) | blue;
    }

    public static void starVertex(BufferBuilder builder, float cx, float cy, float cz,
                                  float sx, float sy, float sz, float ux, float uy, float uz,
                                  float horizontal, float vertical, int brightness) {
        builder.vertex(cx + sx * horizontal + ux * vertical,
                       cy + sy * horizontal + uy * vertical,
                       cz + sz * horizontal + uz * vertical).color(brightness, brightness, brightness, 255).endVertex();
    }
}
