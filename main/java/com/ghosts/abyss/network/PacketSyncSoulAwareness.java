package com.ghosts.abyss.network;

import java.util.function.Supplier;
import com.ghosts.abyss.soul.SoulAwareness;
import com.ghosts.abyss.soul.SoulAwarenessPoints;
import net.minecraft.client.Minecraft;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

public class PacketSyncSoulAwareness {
    private final int awareness;
    private final int availablePoints;
    private final int innateBonus;

    public PacketSyncSoulAwareness(int awareness, int availablePoints, int innateBonus) {
        this.awareness = awareness;
        this.availablePoints = availablePoints;
        this.innateBonus = innateBonus;
    }

    public PacketSyncSoulAwareness(FriendlyByteBuf buf) {
        this(buf.readInt(), buf.readInt(), buf.readInt());
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeInt(awareness);
        buf.writeInt(availablePoints);
        buf.writeInt(innateBonus);
    }

    public void handle(Supplier<NetworkEvent.Context> contextSupplier) {
        NetworkEvent.Context ctx = contextSupplier.get();
        ctx.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> this::handleClient));
        ctx.setPacketHandled(true);
    }

    @OnlyIn(Dist.CLIENT)
    private void handleClient() {
        var player = Minecraft.getInstance().player;
        if (player == null) return;
        var data = player.getPersistentData();
        data.putInt(SoulAwareness.KEY, Math.max(0, Math.min(SoulAwareness.MAX, awareness)));
        data.putBoolean(SoulAwareness.INITIALIZED, true);
        data.putBoolean(SoulAwareness.MIGRATED, true);
        data.putInt(SoulAwareness.CLIENT_BONUS, Math.max(0, Math.min(SoulAwareness.MAX, innateBonus)));
        data.putInt(SoulAwarenessPoints.KEY_AVAILABLE, Math.max(0, availablePoints));
    }
}
