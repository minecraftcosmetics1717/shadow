package com.ghosts.abyss.movement;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.Optional;
import java.util.function.Supplier;

/** Separate channel, preserving all existing Abyss packet IDs. */
@Mod.EventBusSubscriber(modid = "abyss", bus = Mod.EventBusSubscriber.Bus.MOD)
public final class SpeedControlNetwork {
    private static final String VERSION = "1";
    public static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation("abyss", "speed_control"), () -> VERSION, VERSION::equals, VERSION::equals);
    private SpeedControlNetwork() {}
    @SubscribeEvent
    public static void register(FMLCommonSetupEvent event) {
        CHANNEL.registerMessage(0, Scroll.class, Scroll::encode, Scroll::decode, Scroll::handle,
                Optional.of(NetworkDirection.PLAY_TO_SERVER));
    }
    public record Scroll(int direction) {
        public static void encode(Scroll packet, FriendlyByteBuf buf) { buf.writeByte(packet.direction); }
        public static Scroll decode(FriendlyByteBuf buf) { return new Scroll(buf.readByte()); }
        public static void handle(Scroll packet, Supplier<NetworkEvent.Context> supplier) {
            var ctx = supplier.get();
            var sender = ctx.getSender();
            if (sender != null && (packet.direction == 1 || packet.direction == -1)) {
                ctx.enqueueWork(() -> MovementReinforcement.scroll(sender, packet.direction));
            }
            ctx.setPacketHandled(true);
        }
    }
}
