package com.ghosts.abyss.client.phone;

import com.ghosts.abyss.phone.PhoneUnlocks;
import net.minecraft.client.Minecraft;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid="abyss",bus=Mod.EventBusSubscriber.Bus.FORGE,value=Dist.CLIENT)
public final class PhoneUnlockClient {
    private static int mask;
    private static boolean received;
    private PhoneUnlockClient(){}
    public static void receive(int flags){mask=flags;received=true;mirrorHwb();}
    public static boolean has(int flag){return (mask&flag)!=0;}
    // ClientForgeEvents still gates the existing HWB key by this legacy field.
    // Use the authoritative phone snapshot, not a second independent unlock.
    // Repeat before the normal key handler in case the local player was replaced.
    private static void mirrorHwb(){
        var p=Minecraft.getInstance().player;
        if(received&&p!=null&&p.getPersistentData().getBoolean("unlocked_hwb")!=has(PhoneUnlocks.HWB))
            p.getPersistentData().putBoolean("unlocked_hwb",has(PhoneUnlocks.HWB));
    }
    @SubscribeEvent(priority=EventPriority.HIGHEST)
    public static void tick(TickEvent.ClientTickEvent e){if(e.phase==TickEvent.Phase.END)mirrorHwb();}
    @SubscribeEvent public static void logout(ClientPlayerNetworkEvent.LoggingOut e){mask=0;received=false;}
}
