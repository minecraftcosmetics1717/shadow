package com.ghosts.abyss.network;

import com.ghosts.abyss.yuta.ClientYutaTechniqueCache;
import com.ghosts.abyss.yuta.YutaTechniqueRegistry;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.PacketDistributor;

public class PacketSyncYutaTechniques {
    private final List<ClientYutaTechniqueCache.Entry> entries;
    private final int domainIdx;
    public PacketSyncYutaTechniques(List<ClientYutaTechniqueCache.Entry> entries, int domainIdx) {
        this.entries = entries; this.domainIdx = domainIdx;
    }
    public static PacketSyncYutaTechniques from(ServerPlayer p) {
        var list = YutaTechniqueRegistry.getList(p);
        var entries = new ArrayList<ClientYutaTechniqueCache.Entry>(list.size());
        for (int i = 0; i < list.size(); i++) {
            var t = list.getCompound(i);
            entries.add(new ClientYutaTechniqueCache.Entry(t.getDouble("skill"), t.getDouble("cooldown_ticks"),
                    t.getString("name"), t.getDouble("ce_cost"), YutaTechniqueRegistry.enabled(t)));
        }
        return new PacketSyncYutaTechniques(entries, YutaTechniqueRegistry.getDomainIdx(p));
    }
    public static PacketSyncYutaTechniques decode(FriendlyByteBuf b) {
        int size = b.readVarInt();
        if (size < 0 || size > YutaTechniqueRegistry.MAX_COUNT) throw new IllegalArgumentException("Invalid Copy library size");
        var entries = new ArrayList<ClientYutaTechniqueCache.Entry>(size);
        for (int i = 0; i < size; i++) entries.add(new ClientYutaTechniqueCache.Entry(b.readDouble(), b.readDouble(), b.readUtf(), b.readDouble(), b.readBoolean()));
        return new PacketSyncYutaTechniques(entries, b.readInt());
    }
    public void encode(FriendlyByteBuf b) {
        b.writeVarInt(entries.size());
        for (var e : entries) { b.writeDouble(e.skill()); b.writeDouble(e.cooldownTicks()); b.writeUtf(e.name()); b.writeDouble(e.ceCost()); b.writeBoolean(e.enabled()); }
        b.writeInt(domainIdx);
    }
    public void handle(Supplier<NetworkEvent.Context> c) {
        var ctx = c.get(); ctx.enqueueWork(() -> ClientYutaTechniqueCache.update(entries, domainIdx)); ctx.setPacketHandled(true);
    }
    public static void sync(ServerPlayer p) { ModNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> p), from(p)); }
}
