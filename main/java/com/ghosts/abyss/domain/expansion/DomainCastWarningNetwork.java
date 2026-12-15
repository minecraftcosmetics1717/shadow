package com.ghosts.abyss.domain.expansion;

import com.ghosts.abyss.client.domain.DomainCastGlowClient;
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
import java.util.UUID;
import java.util.function.Supplier;

/** Independent S2C channel: does not change existing ModNetwork packet IDs. */
@Mod.EventBusSubscriber(modid = "abyss", bus = Mod.EventBusSubscriber.Bus.MOD)
public final class DomainCastWarningNetwork {
    private static final String VERSION = "1";
    private static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation("abyss", "domain_cast_warning"),
            () -> VERSION, VERSION::equals, VERSION::equals);

    private DomainCastWarningNetwork() {}

    @SubscribeEvent
    public static void setup(FMLCommonSetupEvent event) {
        CHANNEL.registerMessage(0, State.class, State::encode, State::decode,
                State::handle, Optional.of(NetworkDirection.PLAY_TO_CLIENT));
    }

    static void send(ServerPlayer viewer, State state) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> viewer), state);
    }

    public record State(int entityId, UUID uuid, ResourceLocation dimension, int domainId, boolean active) {
        static void encode(State s, FriendlyByteBuf buf) {
            buf.writeVarInt(s.entityId);
            buf.writeUUID(s.uuid);
            buf.writeResourceLocation(s.dimension);
            buf.writeVarInt(s.domainId);
            buf.writeBoolean(s.active);
        }
        static State decode(FriendlyByteBuf buf) {
            return new State(buf.readVarInt(), buf.readUUID(), buf.readResourceLocation(),
                    buf.readVarInt(), buf.readBoolean());
        }
        static void handle(State state, Supplier<NetworkEvent.Context> supplier) {
            NetworkEvent.Context context = supplier.get();
            context.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                    () -> () -> DomainCastGlowClient.receive(state)));
            context.setPacketHandled(true);
        }
    }
}
