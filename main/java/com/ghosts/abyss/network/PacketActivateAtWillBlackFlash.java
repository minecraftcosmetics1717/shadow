package com.ghosts.abyss.network;

import com.ghosts.abyss.blackflash.BlackFlashPoints;
import java.util.function.Supplier;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

/** Retired packet retained only to preserve the existing network registration. */
public class PacketActivateAtWillBlackFlash {
    public static PacketActivateAtWillBlackFlash decode(FriendlyByteBuf buf) { return new PacketActivateAtWillBlackFlash(); }
    public void encode(FriendlyByteBuf buf) {}
    public void handle(Supplier<NetworkEvent.Context> supplier) {
        NetworkEvent.Context ctx = supplier.get();
        ServerPlayer player = ctx.getSender();
        if (player != null) ctx.enqueueWork(() -> {
            player.sendSystemMessage(Component.literal("§cAt-Will Black Flash has been retired"));
            BlackFlashPoints.sync(player);
        });
        ctx.setPacketHandled(true);
    }
}
