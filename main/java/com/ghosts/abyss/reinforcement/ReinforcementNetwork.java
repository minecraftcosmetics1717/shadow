package com.ghosts.abyss.reinforcement;

import com.ghosts.abyss.client.phone.ReinforcementClientData;
import com.ghosts.abyss.movement.MovementReinforcement;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;
import java.util.Optional;
import java.util.function.Supplier;

@Mod.EventBusSubscriber(modid = "abyss", bus = Mod.EventBusSubscriber.Bus.MOD)
public final class ReinforcementNetwork {
    private static final String VERSION = "1";
    private static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation("abyss", "reinforcement"), () -> VERSION, VERSION::equals, VERSION::equals);
    private ReinforcementNetwork() {}
    @SubscribeEvent public static void register(FMLCommonSetupEvent e) {
        CHANNEL.registerMessage(0, Request.class, Request::encode, Request::decode, Request::handle,
                Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CHANNEL.registerMessage(1, Snapshot.class, Snapshot::encode, Snapshot::decode, Snapshot::handle,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT));
    }
    public static void request() { CHANNEL.sendToServer(new Request(-1)); }
    public static void buy(ReinforcementStat stat) { CHANNEL.sendToServer(new Request(stat.ordinal())); }
    public static void sync(ServerPlayer p) {
        int[] levels = new int[ReinforcementStat.values().length];
        for (var stat : ReinforcementStat.values()) levels[stat.ordinal()] = ReinforcementData.level(p, stat);
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> p), new Snapshot(ReinforcementData.points(p),
                ReinforcementData.cap(p), MovementReinforcement.fullRestriction(p), levels));
    }
    public record Request(int stat) {
        static void encode(Request p, FriendlyByteBuf b) { b.writeByte(p.stat); }
        static Request decode(FriendlyByteBuf b) { return new Request(b.readByte()); }
        static void handle(Request p, Supplier<NetworkEvent.Context> s) {
            var ctx = s.get(); var sender = ctx.getSender();
            if (sender != null) ctx.enqueueWork(() -> {
                if (p.stat != -1) ReinforcementData.purchase(sender, ReinforcementStat.fromId(p.stat));
                sync(sender);
            });
            ctx.setPacketHandled(true);
        }
    }
    public record Snapshot(int points, int cap, boolean physical, int[] levels) {
        static void encode(Snapshot p, FriendlyByteBuf b) {
            b.writeVarInt(p.points); b.writeByte(p.cap); b.writeBoolean(p.physical);
            for (int level : p.levels) b.writeByte(level);
        }
        static Snapshot decode(FriendlyByteBuf b) {
            int points = b.readVarInt(), cap = b.readUnsignedByte(); boolean physical = b.readBoolean();
            int[] levels = new int[ReinforcementStat.values().length];
            for (int i=0;i<levels.length;i++) levels[i] = b.readUnsignedByte();
            return new Snapshot(points, cap, physical, levels);
        }
        static void handle(Snapshot p, Supplier<NetworkEvent.Context> s) {
            var ctx = s.get();
            ctx.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ReinforcementClientData.receive(p)));
            ctx.setPacketHandled(true);
        }
    }
}
