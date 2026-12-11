package com.ghosts.abyss.network;

import java.util.function.Supplier;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;

/** Retired packet ID kept to avoid shifting other registered messages. */
public record PacketRemoveYutaTechnique(int slot) {
    public PacketRemoveYutaTechnique(FriendlyByteBuf b) { this(b.readInt()); }
    public void encode(FriendlyByteBuf b) { b.writeInt(slot); }
    public void handle(Supplier<NetworkEvent.Context> c) { c.get().setPacketHandled(true); }
}
