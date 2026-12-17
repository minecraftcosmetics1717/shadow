package com.ghosts.abyss.phone;
import com.ghosts.abyss.client.phone.PhoneUnlockClient;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.network.*;
import net.minecraftforge.network.simple.SimpleChannel;
import java.util.Optional;
import java.util.function.Supplier;
@Mod.EventBusSubscriber(modid="abyss",bus=Mod.EventBusSubscriber.Bus.MOD)
public final class PhoneUnlockNetwork {
    private static final SimpleChannel CHANNEL=NetworkRegistry.newSimpleChannel(new ResourceLocation("abyss","phone_unlocks"),()->"1","1"::equals,"1"::equals);
    @SubscribeEvent public static void setup(FMLCommonSetupEvent e){CHANNEL.registerMessage(0,Snapshot.class,Snapshot::encode,Snapshot::decode,Snapshot::handle,Optional.of(NetworkDirection.PLAY_TO_CLIENT));}
    public static void sync(ServerPlayer p,int mask){p.getPersistentData().putInt("abyss_phone_last_mask",mask);CHANNEL.send(PacketDistributor.PLAYER.with(()->p),new Snapshot(mask));}
    public record Snapshot(int mask){static void encode(Snapshot p,FriendlyByteBuf b){b.writeVarInt(p.mask);}static Snapshot decode(FriendlyByteBuf b){return new Snapshot(b.readVarInt());}static void handle(Snapshot p,Supplier<NetworkEvent.Context> s){var c=s.get();c.enqueueWork(()->DistExecutor.unsafeRunWhenOn(Dist.CLIENT,()->()->PhoneUnlockClient.receive(p.mask)));c.setPacketHandled(true);}}
}
