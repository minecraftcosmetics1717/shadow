package com.ghosts.abyss.network;

import com.ghosts.abyss.domain.surehit.HollowWickerBasketEvents;
import java.util.function.Supplier;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;

/** Existing packet wire format is unchanged. */
public class PacketActivateHWB {
    private final boolean active;
    public PacketActivateHWB(boolean active){this.active=active;}
    public PacketActivateHWB(FriendlyByteBuf buf){this(buf.readBoolean());}
    public void encode(FriendlyByteBuf buf){buf.writeBoolean(active);}
    public void handle(Supplier<NetworkEvent.Context> supplier){
        var ctx=supplier.get();ctx.enqueueWork(()->{var p=ctx.getSender();if(p!=null)HollowWickerBasketEvents.request(p,active);});ctx.setPacketHandled(true);
    }
}
