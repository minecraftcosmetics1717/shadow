package com.ghosts.abyss.network;

import com.ghosts.abyss.grab.BlindRageHandler;
import com.ghosts.abyss.grab.SoulGraspHandler;
import com.ghosts.abyss.grab.RushHandler;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** Existing grab-input packet; unchanged wire format for all three grab moves. */
public final class PacketBlindRageInput {
    private final boolean holding;

    public PacketBlindRageInput(boolean holding) {
        this.holding = holding;
    }

    public PacketBlindRageInput(FriendlyByteBuf buffer) {
        this.holding = buffer.readBoolean();
    }

    public void encode(FriendlyByteBuf buffer) {
        buffer.writeBoolean(holding);
    }

    public void handle(Supplier<NetworkEvent.Context> supplier) {
        NetworkEvent.Context context = supplier.get();
        context.enqueueWork(() -> {
            ServerPlayer player = context.getSender();
            if (player != null) {
                // Rush must handle its release before the older generic release hooks.
                RushHandler.setHolding(player, holding);
                BlindRageHandler.setHolding(player, holding);
                SoulGraspHandler.setHolding(player, holding);
            }
        });
        context.setPacketHandled(true);
    }
}
