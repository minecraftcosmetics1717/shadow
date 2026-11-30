package com.ghosts.abyss.client;

import com.ghosts.abyss.entity.VesselBodyEntity;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = "abyss", bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class VesselCameraEvents {
    private static CameraType previous;

    @SubscribeEvent public static void onTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        boolean viewing = mc.player != null && mc.getCameraEntity() instanceof VesselBodyEntity body
                && body.vesselOwner().filter(mc.player.getUUID()::equals).isPresent();
        if (viewing) {
            if (previous == null) previous = mc.options.getCameraType();
            if (mc.options.getCameraType() != CameraType.FIRST_PERSON) {
                mc.options.setCameraType(CameraType.FIRST_PERSON);
            }
        } else if (previous != null) {
            mc.options.setCameraType(previous);
            previous = null;
        }
    }
    private VesselCameraEvents() {}
}
