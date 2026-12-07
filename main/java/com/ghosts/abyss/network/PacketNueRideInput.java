package com.ghosts.abyss.network;

import com.ghosts.abyss.tenshadows.NueMountBehavior;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public final class PacketNueRideInput {
    private final int entityId;
    private final int flags;

    public PacketNueRideInput(int entityId, int flags) {
        this.entityId = entityId;
        this.flags = flags & 31;
    }

    public static PacketNueRideInput decode(FriendlyByteBuf buf) {
        return new PacketNueRideInput(buf.readVarInt(), buf.readUnsignedByte());
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeVarInt(entityId);
        buf.writeByte(flags);
    }

    public void handle(Supplier<NetworkEvent.Context> supplier) {
        var ctx = supplier.get();
        var player = ctx.getSender();
        if (player != null) ctx.enqueueWork(() -> NueMountBehavior.acceptInput(player, entityId, flags));
        ctx.setPacketHandled(true);
    }
}
