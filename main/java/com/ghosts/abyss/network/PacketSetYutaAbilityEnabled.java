package com.ghosts.abyss.network;

import com.ghosts.abyss.ability.AbilityScanHandler;
import com.ghosts.abyss.yuta.YutaTechniqueRegistry;
import java.util.function.Supplier;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;

public record PacketSetYutaAbilityEnabled(int index, boolean enabled) {
    public PacketSetYutaAbilityEnabled(FriendlyByteBuf b) { this(b.readInt(), b.readBoolean()); }
    public void encode(FriendlyByteBuf b) { b.writeInt(index); b.writeBoolean(enabled); }
    public void handle(Supplier<NetworkEvent.Context> c) {
        var ctx = c.get();
        ctx.enqueueWork(() -> {
            var p = ctx.getSender();
            if (p == null || !YutaTechniqueRegistry.hasYutaCT(p)) return;
            if (YutaTechniqueRegistry.setEnabled(p, index, enabled)) AbilityScanHandler.scanAndSync(p);
            PacketSyncYutaTechniques.sync(p);
        });
        ctx.setPacketHandled(true);
    }
}
