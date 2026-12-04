package com.ghosts.abyss.client.sky.types;

import com.ghosts.abyss.client.sky.DomainSkyGeometry;
import com.mojang.blaze3d.vertex.VertexBuffer;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import static com.ghosts.abyss.client.sky.DomainSkyGeometry.rgb;

public final class MahitoSky {
    private MahitoSky() {}

    public static VertexBuffer create() {
        return DomainSkyGeometry.build(MahitoSky::color);
    }

    public static void tick(Minecraft mc) {
        MahitoFloorHandRenderer.tick(mc);
        MahitoCeilingWebRenderer.tick(mc);
    }

    public static void renderDecorations(Minecraft mc, Vec3 camera, Matrix4f pose, Matrix4f projection) {
        MahitoCeilingWebRenderer.render(mc, camera, pose, projection);
        MahitoFloorHandRenderer.render(mc, camera, pose, projection);
    }

    private static int color(float x, float y, float z, float radius) {
        float blend = (1F - y / radius) * 0.5F;
        return rgb((int) (76 * (1F - blend)), (int) (35 * (1F - blend)), (int) (105 * (1F - blend)));
    }
}
