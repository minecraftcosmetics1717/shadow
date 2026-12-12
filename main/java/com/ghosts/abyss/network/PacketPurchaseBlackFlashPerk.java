package com.ghosts.abyss.network;

import com.ghosts.abyss.blackflash.BlackFlashPoints;
import com.ghosts.abyss.AbyssGamerules;
import java.util.function.Supplier;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

public class PacketPurchaseBlackFlashPerk {
    private final Perk perk;
    public PacketPurchaseBlackFlashPerk(Perk perk) { this.perk = perk; }
    public static PacketPurchaseBlackFlashPerk decode(FriendlyByteBuf buf) { return new PacketPurchaseBlackFlashPerk(buf.readEnum(Perk.class)); }
    public void encode(FriendlyByteBuf buf) { buf.writeEnum(perk); }
    public void handle(Supplier<NetworkEvent.Context> supplier) {
        NetworkEvent.Context ctx = supplier.get();
        ServerPlayer player = ctx.getSender();
        if (player != null) ctx.enqueueWork(() -> {
            if (!AbyssGamerules.isEnabled(player, AbyssGamerules.BLACK_FLASH)) {
                player.sendSystemMessage(Component.literal("§cBlack Flash features have been disabled by a server rule"));
                return;
            }
            if (perk == Perk.CHANCE || perk == Perk.AT_WILL) {
                player.sendSystemMessage(Component.literal("§cThis Black Flash upgrade has been retired"));
                BlackFlashPoints.sync(player);
                return;
            }
            boolean success = switch (perk) {
                case FATIGUE -> BlackFlashPoints.purchaseTier(player, BlackFlashPoints.KEY_FATIGUE_TIER, BlackFlashPoints.MAX_FATIGUE_TIER);
                case ENERGY -> BlackFlashPoints.purchaseTier(player, BlackFlashPoints.KEY_ENERGY_TIER, BlackFlashPoints.MAX_ENERGY_TIER);
                case BRAIN -> BlackFlashPoints.purchaseTier(player, BlackFlashPoints.KEY_BRAIN_TIER, BlackFlashPoints.MAX_BRAIN_TIER);
                case FOCUS -> BlackFlashPoints.purchaseTier(player, BlackFlashPoints.KEY_FOCUS_TIER, BlackFlashPoints.MAX_FOCUS_TIER);
                case COMPOSURE -> BlackFlashPoints.purchaseTier(player, BlackFlashPoints.KEY_COMPOSURE_TIER, BlackFlashPoints.MAX_COMPOSURE_TIER);
                default -> false;
            };
            if (!success) player.sendSystemMessage(Component.literal("§cNot enough Black Flash experience, or perk already maxed"));
            BlackFlashPoints.sync(player);
        });
        ctx.setPacketHandled(true);
    }
    // Append new values so existing enum ordinals are unchanged.
    public enum Perk { CHANCE, FATIGUE, ENERGY, BRAIN, AT_WILL, FOCUS, COMPOSURE }
}
