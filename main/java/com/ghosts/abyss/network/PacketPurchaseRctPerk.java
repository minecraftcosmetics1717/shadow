package com.ghosts.abyss.network;

import com.ghosts.abyss.AbyssGamerules;
import com.ghosts.abyss.rct.AutomaticRct;
import com.ghosts.abyss.rct.RctPoints;
import java.util.function.Supplier;
import net.minecraft.advancements.Advancement;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

public class PacketPurchaseRctPerk {
    private final Perk perk;
    public PacketPurchaseRctPerk(Perk perk) { this.perk = perk; }
    public static PacketPurchaseRctPerk decode(FriendlyByteBuf buf) { return new PacketPurchaseRctPerk(buf.readEnum(Perk.class)); }
    public void encode(FriendlyByteBuf buf) { buf.writeEnum(perk); }
    public void handle(Supplier<NetworkEvent.Context> supplier) {
        NetworkEvent.Context ctx = supplier.get();
        ServerPlayer player = ctx.getSender();
        if (player == null) { ctx.setPacketHandled(true); return; }
        ctx.enqueueWork(() -> {
            if (!AbyssGamerules.isEnabled(player, AbyssGamerules.REVERSE_CURSED_TECHNIQUE)) {
                player.sendSystemMessage(Component.literal("§cReverse Cursed Technique is disabled by a server rule"));
                return;
            }
            if (player.getServer() == null) return;
            Advancement grade3 = player.getServer().getAdvancements().getAdvancement(new ResourceLocation("jujutsucraft", "sorcerer_grade_3"));
            if (grade3 == null || !player.getAdvancements().getOrStartProgress(grade3).isDone()) {
                player.sendSystemMessage(Component.literal("§cYou must be at least Grade 3 to develop RCT"));
                return;
            }
            if (perk == Perk.AUTOMATIC && !AutomaticRct.requirements(player)) {
                player.sendSystemMessage(Component.literal("§cAutomatic RCT requires Limitless and RCT Level 2"));
                RctPoints.sync(player);
                return;
            }
            boolean success = switch (perk) {
                case EFFICIENCY -> RctPoints.purchaseEfficiencyTier(player);
                case PROFICIENCY -> RctPoints.purchaseProficiencyTier(player);
                case OUTPUT -> RctPoints.purchaseOutputUnlock(player);
                case BURNOUT -> RctPoints.purchaseBurnoutUnlock(player);
                case AUTOMATIC -> AutomaticRct.purchase(player);
            };
            if (!success) player.sendSystemMessage(Component.literal("§cNot enough RCT experience, or perk already unlocked/maxed"));
            else if (perk == Perk.AUTOMATIC) player.sendSystemMessage(Component.literal("Automatic RCT unlocked. Infinity no longer requires manual upkeep."));
            RctPoints.sync(player);
        });
        ctx.setPacketHandled(true);
    }
    // Preserve original ordinal values.
    public enum Perk { EFFICIENCY, PROFICIENCY, OUTPUT, BURNOUT, AUTOMATIC }
}
