package com.ghosts.abyss.network;

import com.ghosts.abyss.soul.SoulAwareness;
import com.ghosts.abyss.soul.SoulAwarenessPoints;
import java.util.function.Supplier;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

public class PacketSpendSoulAwarenessPoint {
    public PacketSpendSoulAwarenessPoint() {}
    public PacketSpendSoulAwarenessPoint(FriendlyByteBuf buf) {}
    public void encode(FriendlyByteBuf buf) {}

    public void handle(Supplier<NetworkEvent.Context> contextSupplier) {
        NetworkEvent.Context ctx = contextSupplier.get();
        ctx.enqueueWork(() -> {
            ServerPlayer player = ctx.getSender();
            if (player != null && SoulAwarenessPoints.tryUpgrade(player)) {
                player.displayClientMessage(Component.literal("Soul Awareness: "
                        + SoulAwareness.getEarned(player) + "/50 earned  (+"
                        + SoulAwareness.getInnateBonus(player) + " innate)"), true);
            }
        });
        ctx.setPacketHandled(true);
    }
}
