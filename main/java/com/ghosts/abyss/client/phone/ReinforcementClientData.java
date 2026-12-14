package com.ghosts.abyss.client.phone;

import com.ghosts.abyss.reinforcement.ReinforcementNetwork;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid="abyss", bus=Mod.EventBusSubscriber.Bus.FORGE, value=Dist.CLIENT)
public final class ReinforcementClientData {
    private static ReinforcementNetwork.Snapshot snapshot;
    private ReinforcementClientData() {}
    public static void receive(ReinforcementNetwork.Snapshot data) { snapshot = data; }
    public static ReinforcementNetwork.Snapshot get() { return snapshot; }
    public static void clear() { snapshot = null; }
    @SubscribeEvent public static void logout(ClientPlayerNetworkEvent.LoggingOut e) { clear(); }
}
