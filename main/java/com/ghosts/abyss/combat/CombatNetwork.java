package com.ghosts.abyss.combat;

import com.ghosts.abyss.client.combat.CombatAnimationPreview;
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

/** Independent channel: does not change the packet IDs in ModNetwork. */
@Mod.EventBusSubscriber(modid = "abyss", bus = Mod.EventBusSubscriber.Bus.MOD)
public final class CombatNetwork {
    private static final String VERSION = "1";
    public static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation("abyss", "combat_foundation"), () -> VERSION,
            VERSION::equals, VERSION::equals);
    private CombatNetwork() {}

    @SubscribeEvent
    public static void setup(FMLCommonSetupEvent event) {
        CHANNEL.registerMessage(0, Input.class, Input::encode, Input::decode, Input::handle,
                Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CHANNEL.registerMessage(1, Visual.class, Visual::encode, Visual::decode, Visual::handle,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT));
    }

    public record Input(boolean enabled, boolean held, boolean block, boolean tap) {
        static void encode(Input m, FriendlyByteBuf b) {
            b.writeBoolean(m.enabled); b.writeBoolean(m.held); b.writeBoolean(m.block); b.writeBoolean(m.tap);
        }
        static Input decode(FriendlyByteBuf b) {
            return new Input(b.readBoolean(), b.readBoolean(), b.readBoolean(), b.readBoolean());
        }
        static void handle(Input m, Supplier<NetworkEvent.Context> supplier) {
            var ctx = supplier.get();
            ServerPlayer sender = ctx.getSender();
            if (sender != null) ctx.enqueueWork(() -> CombatManager.input(sender, m));
            ctx.setPacketHandled(true);
        }
    }

    public static final int IDLE = 0, SWING = 1, BLOCK = 2, CANCEL = 3, SOUND = 4;
    /** Server-to-client visual event. The client never supplies an animation name, duration or target. */
    public record Visual(int entityId, UUID uuid, int kind, int type, int index,
                         int length, float upswing, boolean offHand, float pitch) {
        static void encode(Visual m, FriendlyByteBuf b) {
            b.writeVarInt(m.entityId); b.writeUUID(m.uuid); b.writeByte(m.kind);
            b.writeByte(m.type); b.writeByte(m.index); b.writeVarInt(m.length);
            b.writeFloat(m.upswing); b.writeBoolean(m.offHand); b.writeFloat(m.pitch);
        }
        static Visual decode(FriendlyByteBuf b) {
            return new Visual(b.readVarInt(), b.readUUID(), b.readUnsignedByte(), b.readUnsignedByte(),
                    b.readUnsignedByte(), b.readVarInt(), b.readFloat(), b.readBoolean(), b.readFloat());
        }
        static void handle(Visual m, Supplier<NetworkEvent.Context> supplier) {
            var ctx = supplier.get();
            ctx.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                    () -> () -> CombatAnimationPreview.receive(m)));
            ctx.setPacketHandled(true);
        }
    }
    public static void broadcast(ServerPlayer p, Visual m) {
        CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> p), m);
    }
    public static void send(ServerPlayer recipient, Visual m) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> recipient), m);
    }
}
