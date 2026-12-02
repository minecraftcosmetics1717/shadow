package com.ghosts.abyss.client;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.world.level.GameType;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = "abyss", bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class VesselCameraEvents {
    private static CameraType previous;

    public static void cyclePerspective() {
        Minecraft mc = Minecraft.getInstance();
        mc.options.setCameraType(mc.options.getCameraType().cycle());
        if (mc.level != null) mc.levelRenderer.needsUpdate();
    }

    @SubscribeEvent public static void onTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        boolean viewing = VesselRenderContext.isViewing();
        if (viewing) {
            // Start in first person once. Do not override subsequent perspective changes.
            if (previous == null) {
                previous = mc.options.getCameraType();
                mc.options.setCameraType(CameraType.FIRST_PERSON);
                if (mc.level != null) mc.levelRenderer.needsUpdate();
            }
        } else if (previous != null) {
            // Keep the chosen view across brief camera detachments during dimension transfer.
            mc.options.setCameraType(previous);
            if (mc.level != null) mc.levelRenderer.needsUpdate();
            previous = null;
        }
    }
    private VesselCameraEvents() {}
}
