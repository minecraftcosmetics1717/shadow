package com.ghosts.abyss.domain.surehit;
import com.ghosts.abyss.client.domain.HwbVisuals;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.network.*;
import net.minecraftforge.network.simple.SimpleChannel;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
@Mod.EventBusSubscriber(modid="abyss",bus=Mod.EventBusSubscriber.Bus.MOD)
public final class HwbVisualNetwork {
    private static final String VERSION="1";
    private static final SimpleChannel CHANNEL=NetworkRegistry.newSimpleChannel(new ResourceLocation("abyss","hwb_visual"),()->VERSION,VERSION::equals,VERSION::equals);
    @SubscribeEvent public static void setup(FMLCommonSetupEvent e){CHANNEL.registerMessage(0,State.class,State::encode,State::decode,State::handle,Optional.of(NetworkDirection.PLAY_TO_CLIENT));}
    private static State state(LivingEntity p,boolean active,boolean perfect){return new State(p.getId(),p.getUUID(),p.level().dimension().location(),active,perfect);}
    public static void broadcast(LivingEntity p,boolean active,boolean perfect){
        if(p instanceof ServerPlayer player)CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(()->player),state(p,active,perfect));
        else CHANNEL.send(PacketDistributor.TRACKING_ENTITY.with(()->p),state(p,active,perfect));
    }
    @Mod.EventBusSubscriber(modid="abyss",bus=Mod.EventBusSubscriber.Bus.FORGE)
    public static final class Tracking {
        @SubscribeEvent public static void start(PlayerEvent.StartTracking e){
            if(e.getEntity() instanceof ServerPlayer viewer&&e.getTarget() instanceof LivingEntity p&&HollowWickerBasketEvents.protects(p))
                CHANNEL.send(PacketDistributor.PLAYER.with(()->viewer),state(p,true,p instanceof ServerPlayer&&p.getPersistentData().getBoolean("perfect_body")));
        }
    }
    public record State(int id,UUID uuid,ResourceLocation dimension,boolean active,boolean perfect){
        static void encode(State s,FriendlyByteBuf b){b.writeVarInt(s.id);b.writeUUID(s.uuid);b.writeResourceLocation(s.dimension);b.writeBoolean(s.active);b.writeBoolean(s.perfect);}
        static State decode(FriendlyByteBuf b){return new State(b.readVarInt(),b.readUUID(),b.readResourceLocation(),b.readBoolean(),b.readBoolean());}
        static void handle(State s,Supplier<NetworkEvent.Context> supplier){var c=supplier.get();c.enqueueWork(()->DistExecutor.unsafeRunWhenOn(Dist.CLIENT,()->()->HwbVisuals.receive(s)));c.setPacketHandled(true);}
    }
}
