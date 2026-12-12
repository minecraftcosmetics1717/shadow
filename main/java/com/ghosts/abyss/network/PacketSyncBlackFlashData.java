package com.ghosts.abyss.network;

import com.ghosts.abyss.blackflash.BlackFlashPoints;
import java.util.function.Supplier;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;

public class PacketSyncBlackFlashData {
    private final int exp, chanceTier, fatigueTier, energyTier, brainTier, focusTier, composureTier;
    private final boolean atWillUnlocked, atWillCharged;
    private final long atWillCooldownEnd;
    public PacketSyncBlackFlashData(int exp, int chanceTier, int fatigueTier, int energyTier, int brainTier,
                                   boolean atWillUnlocked, boolean atWillCharged, long atWillCooldownEnd) {
        this(exp, chanceTier, fatigueTier, energyTier, brainTier, atWillUnlocked, atWillCharged, atWillCooldownEnd, 0, 0);
    }
    public PacketSyncBlackFlashData(int exp, int chanceTier, int fatigueTier, int energyTier, int brainTier,
                                   boolean atWillUnlocked, boolean atWillCharged, long atWillCooldownEnd, int focusTier, int composureTier) {
        this.exp = exp;
        this.chanceTier = chanceTier;
        this.fatigueTier = fatigueTier;
        this.energyTier = energyTier;
        this.brainTier = brainTier;
        this.atWillUnlocked = atWillUnlocked;
        this.atWillCharged = atWillCharged;
        this.atWillCooldownEnd = atWillCooldownEnd;
        this.focusTier = focusTier;
        this.composureTier = composureTier;
    }
    public static PacketSyncBlackFlashData decode(FriendlyByteBuf buf) {
        return new PacketSyncBlackFlashData(buf.readInt(), buf.readInt(), buf.readInt(), buf.readInt(), buf.readInt(),
                buf.readBoolean(), buf.readBoolean(), buf.readLong(), buf.readInt(), buf.readInt());
    }
    public void encode(FriendlyByteBuf buf) {
        buf.writeInt(exp); buf.writeInt(chanceTier); buf.writeInt(fatigueTier); buf.writeInt(energyTier); buf.writeInt(brainTier);
        buf.writeBoolean(atWillUnlocked); buf.writeBoolean(atWillCharged); buf.writeLong(atWillCooldownEnd);
        buf.writeInt(focusTier); buf.writeInt(composureTier);
    }
    public void handle(Supplier<NetworkEvent.Context> supplier) {
        NetworkEvent.Context ctx = supplier.get();
        if (!ctx.getDirection().getReceptionSide().isServer()) {
            ctx.enqueueWork(() -> BlackFlashPoints.setClientData(exp, chanceTier, fatigueTier, energyTier, brainTier,
                    atWillUnlocked, atWillCharged, atWillCooldownEnd, focusTier, composureTier));
        }
        ctx.setPacketHandled(true);
    }
}
