package com.ghosts.abyss.domain.surehit;

import com.ghosts.abyss.client.domain.SimpleDomainVisuals;
import com.ghosts.abyss.domain.clash.RefinementPoints;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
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

@Mod.EventBusSubscriber(modid="abyss",bus=Mod.EventBusSubscriber.Bus.MOD)
public final class SimpleDomainNetwork {
    private static final String VERSION="1";
    private static final SimpleChannel CHANNEL=NetworkRegistry.newSimpleChannel(new ResourceLocation("abyss","simple_domain"),()->VERSION,VERSION::equals,VERSION::equals);
    private SimpleDomainNetwork(){}
    @SubscribeEvent public static void register(FMLCommonSetupEvent e){
        CHANNEL.registerMessage(0,Request.class,Request::encode,Request::decode,Request::handle,Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CHANNEL.registerMessage(1,Refinement.class,Refinement::encode,Refinement::decode,Refinement::handle,Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(2,Ring.class,Ring::encode,Ring::decode,Ring::handle,Optional.of(NetworkDirection.PLAY_TO_CLIENT));
    }
    public static void request(boolean buy){CHANNEL.sendToServer(new Request(buy));}
    public static void syncRefinement(ServerPlayer p){
        RefinementPoints.sync(p);
        CHANNEL.send(PacketDistributor.PLAYER.with(()->p),new Refinement(SimpleDomainRefinement.level(p)));
    }
    static void pose(ServerPlayer p,Ring ring){CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(()->p),ring);}
    public record Request(boolean buy){
        static void encode(Request p,FriendlyByteBuf b){b.writeBoolean(p.buy);}
        static Request decode(FriendlyByteBuf b){return new Request(b.readBoolean());}
        static void handle(Request p,Supplier<NetworkEvent.Context> s){var c=s.get();c.enqueueWork(()->{var player=c.getSender();if(player!=null){if(p.buy)SimpleDomainRefinement.purchase(player);syncRefinement(player);}});c.setPacketHandled(true);}
    }
    public record Refinement(int level){
        static void encode(Refinement p,FriendlyByteBuf b){b.writeVarInt(p.level);}
        static Refinement decode(FriendlyByteBuf b){return new Refinement(b.readVarInt());}
        static void handle(Refinement p,Supplier<NetworkEvent.Context> s){var c=s.get();c.enqueueWork(()->DistExecutor.unsafeRunWhenOn(Dist.CLIENT,()->()->SimpleDomainVisuals.refinement(p.level)));c.setPacketHandled(true);}
    }
    public record Ring(int entityId,UUID uuid,boolean active,Vec3 center,float integrity,int remaining,int capacity){
        static void encode(Ring p,FriendlyByteBuf b){b.writeVarInt(p.entityId);b.writeUUID(p.uuid);b.writeBoolean(p.active);b.writeDouble(p.center.x);b.writeDouble(p.center.y);b.writeDouble(p.center.z);b.writeFloat(p.integrity);b.writeVarInt(p.remaining);b.writeVarInt(p.capacity);}
        static Ring decode(FriendlyByteBuf b){return new Ring(b.readVarInt(),b.readUUID(),b.readBoolean(),new Vec3(b.readDouble(),b.readDouble(),b.readDouble()),b.readFloat(),b.readVarInt(),b.readVarInt());}
        static void handle(Ring p,Supplier<NetworkEvent.Context> s){var c=s.get();c.enqueueWork(()->DistExecutor.unsafeRunWhenOn(Dist.CLIENT,()->()->SimpleDomainVisuals.receive(p)));c.setPacketHandled(true);}
    }
}
