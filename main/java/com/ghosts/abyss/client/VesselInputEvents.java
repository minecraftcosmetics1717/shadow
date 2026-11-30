package com.ghosts.abyss.client;

import net.minecraft.client.Minecraft;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Also stop gameplay wheel input, while leaving menu scrolling alone. */
@Mod.EventBusSubscriber(modid = "abyss", bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class VesselInputEvents {
    private VesselInputEvents() {}

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onScroll(InputEvent.MouseScrollingEvent event) {
        if (Minecraft.getInstance().screen == null && VesselRenderContext.isViewing()) {
            event.setCanceled(true);
        }
    }
}
