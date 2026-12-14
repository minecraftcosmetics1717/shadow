package com.ghosts.abyss.combat.npc;

import com.ghosts.abyss.client.combat.NativeNpcVisualClient;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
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

/** Independent S2C-only cosmetic channel; existing player packet IDs are unchanged. */
@Mod.EventBusSubscriber(modid = "abyss", bus = Mod.EventBusSubscriber.Bus.MOD)
public final class NativeNpcVisualNetwork {
    private static final String VERSION = "1";
    private static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation("abyss", "native_npc_visuals"), () -> VERSION, VERSION::equals, VERSION::equals);
    private NativeNpcVisualNetwork() {}
    @SubscribeEvent public static void setup(FMLCommonSetupEvent event) {
        CHANNEL.registerMessage(0, Swing.class, Swing::encode, Swing::decode, Swing::handle,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT));
    }
    public record Swing(int entityId, UUID uuid, int type, int index, boolean offHand,
                        Vec3 center, float yaw, float pitch) {
        static void encode(Swing s, FriendlyByteBuf b) {
            b.writeVarInt(s.entityId); b.writeUUID(s.uuid); b.writeByte(s.type); b.writeByte(s.index);
            b.writeBoolean(s.offHand); b.writeDouble(s.center.x); b.writeDouble(s.center.y); b.writeDouble(s.center.z);
            b.writeFloat(s.yaw); b.writeFloat(s.pitch);
        }
        static Swing decode(FriendlyByteBuf b) {
            return new Swing(b.readVarInt(), b.readUUID(), b.readUnsignedByte(), b.readUnsignedByte(),
                    b.readBoolean(), new Vec3(b.readDouble(), b.readDouble(), b.readDouble()), b.readFloat(), b.readFloat());
        }
        static void handle(Swing s, Supplier<NetworkEvent.Context> supplier) {
            var context = supplier.get();
            context.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> NativeNpcVisualClient.receive(s)));
            context.setPacketHandled(true);
        }
    }
    public static void send(Mob mob, Swing s) { CHANNEL.send(PacketDistributor.TRACKING_ENTITY.with(() -> mob), s); }
}
