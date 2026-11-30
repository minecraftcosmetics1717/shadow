package com.ghosts.abyss.client;

import com.ghosts.abyss.entity.VesselBodyEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.GameType;

/** Client-only presentation state. Never changes actual game mode or camera. */
public final class VesselRenderContext {
    private static VesselBodyEntity hudBody;
    private static VesselBodyEntity handBody;

    private VesselRenderContext() {}

    public static VesselBodyEntity viewedBody() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.gameMode == null) return null;
        if (hudBody != null) return hudBody;
        if (handBody != null) return handBody;
        Entity camera = mc.getCameraEntity();
        if (camera instanceof VesselBodyEntity body
                && body.vesselOwner().filter(mc.player.getUUID()::equals).isPresent()
                && mc.gameMode.getPlayerMode() == GameType.SPECTATOR) return body;
        return null;
    }

    public static boolean isViewing() { return viewedBody() != null; }
    public static VesselBodyEntity hudBody() { return hudBody; }
    public static VesselBodyEntity handBody() { return handBody; }
    public static boolean rendering() { return hudBody != null || handBody != null; }
    public static boolean isLocal(Entity entity) { return entity == Minecraft.getInstance().player; }

    public static void beginHud() { hudBody = viewedBody(); }
    public static void endHud() { hudBody = null; }
    public static void beginHand() { handBody = viewedBody(); }
    public static void endHand() { handBody = null; }
    public static void reset() { hudBody = null; handBody = null; }
}
