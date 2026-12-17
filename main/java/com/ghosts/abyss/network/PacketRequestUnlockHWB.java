package com.ghosts.abyss.network;
import com.ghosts.abyss.phone.PhoneUnlocks;
import java.util.function.Supplier;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;
public class PacketRequestUnlockHWB {
    public PacketRequestUnlockHWB(){}
    public PacketRequestUnlockHWB(FriendlyByteBuf buf){}
    public void encode(FriendlyByteBuf buf){}
    public void handle(Supplier<NetworkEvent.Context> supplier){var c=supplier.get();c.enqueueWork(()->{var p=c.getSender();if(p!=null)PhoneUnlocks.tryUnlockHwb(p);});c.setPacketHandled(true);}
}
