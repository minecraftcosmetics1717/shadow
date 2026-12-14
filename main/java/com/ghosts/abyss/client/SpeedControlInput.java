package com.ghosts.abyss.client;

import com.ghosts.abyss.movement.SpeedControlNetwork;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.client.settings.KeyConflictContext;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Scroll interception only while the dedicated key is held. */
@Mod.EventBusSubscriber(modid = "abyss", bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class SpeedControlInput {
    private SpeedControlInput() {}
    // Literal name is its own translation fallback; no need to replace the existing lang file.
    public static final KeyMapping SPEED_CONTROL = new KeyMapping("Speed Control",
            KeyConflictContext.IN_GAME, InputConstants.Type.KEYSYM, InputConstants.UNKNOWN.getValue(), "key.categories.abyss");
    @Mod.EventBusSubscriber(modid = "abyss", bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class Registration {
        private Registration() {}
        @SubscribeEvent
        public static void register(RegisterKeyMappingsEvent event) { event.register(SPEED_CONTROL); }
    }
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void scroll(InputEvent.MouseScrollingEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.screen != null || mc.player.isSpectator() || !mc.player.isAlive()
                || VesselRenderContext.isViewing() || !SPEED_CONTROL.isDown() || event.getScrollDelta() == 0D) return;
        // Existing orb steering takes priority: do not send both control packets for one scroll.
        if (BlueControlClientState.isControlling() || RedControlClientState.isControlling()) return;
        event.setCanceled(true);
        SpeedControlNetwork.CHANNEL.sendToServer(new SpeedControlNetwork.Scroll(event.getScrollDelta() > 0D ? 1 : -1));
    }
}
