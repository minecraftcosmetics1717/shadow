package com.ghosts.abyss.combat.chain;

import com.ghosts.abyss.client.combat.chain.ChainVisuals;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;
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
import java.util.UUID;
import java.util.function.Supplier;

/** Existing player pose protocol is unchanged. NPCs send the same server-owned pose. */
@Mod.EventBusSubscriber(modid = "abyss", bus = Mod.EventBusSubscriber.Bus.MOD)
public final class ChainNetwork {
    private static final String VERSION = "2";
    private static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation("abyss", "chain_pose"), () -> VERSION, VERSION::equals, VERSION::equals);
    private ChainNetwork() {}
    @SubscribeEvent public static void setup(FMLCommonSetupEvent event) {
        CHANNEL.registerMessage(0, Pose.class, Pose::encode, Pose::decode, Pose::handle,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT));
    }
    public record Pose(int entityId, UUID uuid, boolean active, boolean combined, boolean sweeping, Vec3[] nodes) {
        static void encode(Pose p, FriendlyByteBuf b) {
            b.writeVarInt(p.entityId); b.writeUUID(p.uuid); b.writeBoolean(p.active); b.writeBoolean(p.combined); b.writeBoolean(p.sweeping);
            if (p.active) for (Vec3 v : p.nodes) { b.writeDouble(v.x); b.writeDouble(v.y); b.writeDouble(v.z); }
        }
        static Pose decode(FriendlyByteBuf b) {
            int id = b.readVarInt(); UUID uuid = b.readUUID(); boolean active = b.readBoolean(), combined = b.readBoolean(), sweeping = b.readBoolean();
            Vec3[] nodes = new Vec3[active ? ChainController.SEGMENTS+1 : 0];
            for (int i = 0; i < nodes.length; i++) nodes[i] = new Vec3(b.readDouble(), b.readDouble(), b.readDouble());
            return new Pose(id, uuid, active, combined, sweeping, nodes);
        }
        static void handle(Pose p, Supplier<NetworkEvent.Context> supplier) {
            var ctx = supplier.get();
            ctx.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ChainVisuals.receive(p)));
            ctx.setPacketHandled(true);
        }
    }
    static void broadcast(ServerPlayer p, Pose pose) {
        CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> p), pose);
    }
    public static void broadcastNpc(Mob mob, Pose pose) {
        CHANNEL.send(PacketDistributor.TRACKING_ENTITY.with(() -> mob), pose);
    }
}
