package com.ghosts.abyss.client;

import com.ghosts.abyss.network.ModNetwork;
import com.ghosts.abyss.network.PacketNueRideInput;
import com.ghosts.abyss.tenshadows.NueMountBehavior;
import net.mcreator.jujutsucraft.entity.NueEntity;
import net.minecraft.client.Minecraft;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Uses the user's existing movement/sprint keybinds; crouch remains vanilla dismount. */
@Mod.EventBusSubscriber(modid = "abyss", value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class NueRideClient {
    private static NueEntity lastMount;
    private static int lastFlags = -1;
    private static int refreshTicks;

    private NueRideClient() {}

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        var player = mc.player;
        if (player == null || mc.level == null || !(player.getVehicle() instanceof NueEntity nue)
                || nue.getFirstPassenger() != player) {
            lastMount = null;
            lastFlags = -1;
            refreshTicks = 0;
            return;
        }
        int flags = 0;
        if (mc.screen == null && !mc.options.keyShift.isDown()) {
            if (mc.options.keyUp.isDown()) flags |= NueMountBehavior.FORWARD;
            if (mc.options.keyDown.isDown()) flags |= NueMountBehavior.BACK;
            if (mc.options.keyLeft.isDown()) flags |= NueMountBehavior.LEFT;
            if (mc.options.keyRight.isDown()) flags |= NueMountBehavior.RIGHT;
            if (mc.options.keySprint.isDown()) flags |= NueMountBehavior.SPRINT;
        }
        if (lastMount != nue || lastFlags != flags || ++refreshTicks >= 3) {
            ModNetwork.CHANNEL.sendToServer(new PacketNueRideInput(nue.getId(), flags));
            lastMount = nue;
            lastFlags = flags;
            refreshTicks = 0;
        }
    }
}
