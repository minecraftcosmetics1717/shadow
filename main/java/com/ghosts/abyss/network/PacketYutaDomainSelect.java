package com.ghosts.abyss.network;

import com.ghosts.abyss.yuta.YutaTechniqueRegistry;
import java.util.function.Supplier;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;

public record PacketYutaDomainSelect(int idx) {
    public PacketYutaDomainSelect(FriendlyByteBuf b) { this(b.readInt()); }
    public void encode(FriendlyByteBuf b) { b.writeInt(idx); }
    public void handle(Supplier<NetworkEvent.Context> c) {
        var ctx = c.get();
        ctx.enqueueWork(() -> {
            var p = ctx.getSender();
            if (p == null || !YutaTechniqueRegistry.hasYutaCT(p)) return;
            if (!YutaTechniqueRegistry.locked(p)) YutaTechniqueRegistry.setDomainIdx(p, idx);
            PacketSyncYutaTechniques.sync(p);
        });
        ctx.setPacketHandled(true);
    }
}
