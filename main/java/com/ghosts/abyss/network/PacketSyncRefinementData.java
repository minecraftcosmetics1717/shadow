package com.ghosts.abyss.network;

import com.ghosts.abyss.domain.clash.DomainRefinementExperience;
import com.ghosts.abyss.domain.clash.RefinementPoints;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

public class PacketSyncRefinementData {
    private final int available, refinement, experienceTicks;
    public PacketSyncRefinementData(int available, int refinement) {
        this(available, refinement, DomainRefinementExperience.totalTicksForLevel(refinement));
    }
    public PacketSyncRefinementData(int available, int refinement, int experienceTicks) {
        this.available = available;
        this.refinement = refinement;
        this.experienceTicks = experienceTicks;
    }
    public PacketSyncRefinementData(FriendlyByteBuf buf) {
        available = buf.readInt();
        refinement = buf.readInt();
        experienceTicks = buf.readableBytes() >= Integer.BYTES ? buf.readInt() : DomainRefinementExperience.totalTicksForLevel(refinement);
    }
    public void encode(FriendlyByteBuf buf) {
        buf.writeInt(available);
        buf.writeInt(refinement);
        buf.writeInt(experienceTicks);
    }
    public void handle(Supplier<NetworkEvent.Context> contextSupplier) {
        NetworkEvent.Context ctx = contextSupplier.get();
        ctx.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> this::handleClient));
        ctx.setPacketHandled(true);
    }
    @OnlyIn(Dist.CLIENT)
    private void handleClient() {
        Player p = Minecraft.getInstance().player;
        if (p != null) {
            p.getPersistentData().putDouble(RefinementPoints.KEY_AVAILABLE, Math.max(0, available));
            p.getPersistentData().putDouble(RefinementPoints.KEY_SPENT, DomainRefinementExperience.clampLevel(refinement));
            p.getPersistentData().putInt(RefinementPoints.KEY_XP, DomainRefinementExperience.clampTicks(experienceTicks));
        }
    }
}
