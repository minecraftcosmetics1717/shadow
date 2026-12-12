package com.ghosts.abyss.network;

import com.ghosts.abyss.rct.RctPoints;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;
import java.util.function.Supplier;

public class PacketSyncRctData {
    private final int exp, efficiencyTier, proficiencyTier;
    private final float accumulator;
    private final boolean outputUnlocked, burnoutUnlocked, gojo, automatic, requirements;

    public PacketSyncRctData(int exp, float accumulator, int efficiencyTier, int proficiencyTier,
                             boolean outputUnlocked, boolean burnoutUnlocked) {
        this(exp, accumulator, efficiencyTier, proficiencyTier, outputUnlocked, burnoutUnlocked, false, false, false);
    }
    public PacketSyncRctData(int exp, float accumulator, int efficiencyTier, int proficiencyTier,
                             boolean outputUnlocked, boolean burnoutUnlocked, boolean gojo, boolean automatic, boolean requirements) {
        this.exp = exp; this.accumulator = accumulator; this.efficiencyTier = efficiencyTier; this.proficiencyTier = proficiencyTier;
        this.outputUnlocked = outputUnlocked; this.burnoutUnlocked = burnoutUnlocked;
        this.gojo = gojo; this.automatic = automatic; this.requirements = requirements;
    }
    public static PacketSyncRctData decode(FriendlyByteBuf buf) {
        int exp = buf.readInt(); float acc = buf.readFloat(); int eff = buf.readInt(), prof = buf.readInt();
        boolean output = buf.readBoolean(), burnout = buf.readBoolean();
        boolean gojo = buf.readableBytes() > 0 && buf.readBoolean();
        boolean automatic = buf.readableBytes() > 0 && buf.readBoolean();
        boolean requirements = buf.readableBytes() > 0 && buf.readBoolean();
        return new PacketSyncRctData(exp, acc, eff, prof, output, burnout, gojo, automatic, requirements);
    }
    public void encode(FriendlyByteBuf buf) {
        buf.writeInt(exp); buf.writeFloat(accumulator); buf.writeInt(efficiencyTier); buf.writeInt(proficiencyTier);
        buf.writeBoolean(outputUnlocked); buf.writeBoolean(burnoutUnlocked); buf.writeBoolean(gojo); buf.writeBoolean(automatic); buf.writeBoolean(requirements);
    }
    public void handle(Supplier<NetworkEvent.Context> supplier) {
        NetworkEvent.Context ctx = supplier.get();
        ctx.enqueueWork(() -> RctPoints.setClientData(exp, accumulator, efficiencyTier, proficiencyTier,
                outputUnlocked, burnoutUnlocked, gojo, automatic, requirements));
        ctx.setPacketHandled(true);
    }
}
