package com.ghosts.abyss.network;

import com.ghosts.abyss.adrenaline.Adrenaline;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;
import java.util.function.Supplier;

public final class PacketAdrenalineHold {
    private final boolean holding;
    public PacketAdrenalineHold(boolean holding) { this.holding = holding; }
    public static PacketAdrenalineHold decode(FriendlyByteBuf buf) {
        return new PacketAdrenalineHold(buf.readBoolean());
    }
    public void encode(FriendlyByteBuf buf) { buf.writeBoolean(holding); }
    public void handle(Supplier<NetworkEvent.Context> supplier) {
        var ctx = supplier.get();
        var player = ctx.getSender();
        if (player != null) ctx.enqueueWork(() -> Adrenaline.setHolding(player, holding));
        ctx.setPacketHandled(true);
    }
}
