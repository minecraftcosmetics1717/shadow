package com.ghosts.abyss.client;

import com.ghosts.abyss.network.ModNetwork;
import com.ghosts.abyss.network.PacketAdrenalineHold;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.client.settings.KeyConflictContext;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Separate client subscriber so existing keybind files do not need replacement. */
@Mod.EventBusSubscriber(modid = "abyss", bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class AdrenalineClient {
    public static final KeyMapping KEY = new KeyMapping("key.abyss.adrenaline",
            KeyConflictContext.IN_GAME, InputConstants.Type.KEYSYM, -1, "key.categories.abyss");
    private static boolean wasDown;
    private static int ticksSinceSend;
    private static Object connection;
    private AdrenalineClient() {}

    @Mod.EventBusSubscriber(modid = "abyss", bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class Registration {
        @SubscribeEvent
        public static void register(RegisterKeyMappingsEvent event) { event.register(KEY); }
    }

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        if (connection != mc.getConnection()) {
            connection = mc.getConnection();
            wasDown = false;
            ticksSinceSend = 0;
        }
        if (mc.getConnection() == null) return;
        boolean down = mc.player != null && mc.player.isAlive()
                && !mc.player.isSpectator() && mc.screen == null
                && mc.isWindowActive() && KEY.isDown();
        ticksSinceSend++;
        if (down != wasDown || (down && ticksSinceSend >= 10)) {
            ModNetwork.CHANNEL.sendToServer(new PacketAdrenalineHold(down));
            wasDown = down;
            ticksSinceSend = 0;
        }
    }
}
