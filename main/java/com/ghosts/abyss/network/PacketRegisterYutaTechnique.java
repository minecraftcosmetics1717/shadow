package com.ghosts.abyss.network;
import java.util.function.Supplier;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraftforge.network.NetworkEvent;
/** Retain the packet registration for compatibility with the existing Copy app. */
public class PacketRegisterYutaTechnique {
    private final int slot;
    public PacketRegisterYutaTechnique(int slot) { this.slot=slot; }
    public PacketRegisterYutaTechnique(FriendlyByteBuf buf) { this.slot=buf.readInt(); }
    public void encode(FriendlyByteBuf buf) { buf.writeInt(slot); }
    public void handle(Supplier<NetworkEvent.Context> supplier) {
        NetworkEvent.Context ctx=supplier.get();
        ctx.enqueueWork(()->{ if(ctx.getSender()!=null) ctx.getSender().displayClientMessage(Component.literal("Give a technique token to your Rika to copy abilities."),true); });
        ctx.setPacketHandled(true);
    }
}
