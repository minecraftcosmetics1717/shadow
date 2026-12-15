package com.ghosts.abyss.movement.dash;

import com.ghosts.abyss.client.movement.DashClient;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.network.*;
import net.minecraftforge.network.simple.SimpleChannel;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;

/** Independent channel: existing ModNetwork registrations and packet IDs are unchanged. */
@Mod.EventBusSubscriber(modid="abyss",bus=Mod.EventBusSubscriber.Bus.MOD)
public final class DashNetwork {
    private static final String VERSION="2";
    private static final SimpleChannel CHANNEL=NetworkRegistry.newSimpleChannel(new ResourceLocation("abyss","dash"),()->VERSION,VERSION::equals,VERSION::equals);
    private DashNetwork(){}
    @SubscribeEvent public static void register(FMLCommonSetupEvent e){
        CHANNEL.registerMessage(0,Request.class,Request::encode,Request::decode,Request::handle,Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CHANNEL.registerMessage(1,Pose.class,Pose::encode,Pose::decode,Pose::handle,Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(2,Cooldown.class,Cooldown::encode,Cooldown::decode,Cooldown::handle,Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(3,HorizontalMotion.class,HorizontalMotion::encode,HorizontalMotion::decode,HorizontalMotion::handle,Optional.of(NetworkDirection.PLAY_TO_CLIENT));
    }
    public static void request(int forward,int left){CHANNEL.sendToServer(new Request(forward,left));}
    static void pose(ServerPlayer p,boolean active,Vec3 direction,int ticks){
        CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(()->p),new Pose(p.getId(),p.getUUID(),active,direction,ticks));
    }
    static void poseTo(ServerPlayer viewer,ServerPlayer p,Vec3 direction,int ticks){
        CHANNEL.send(PacketDistributor.PLAYER.with(()->viewer),new Pose(p.getId(),p.getUUID(),true,direction,ticks));
    }
    static void cooldown(ServerPlayer p,int remaining,int total){CHANNEL.send(PacketDistributor.PLAYER.with(()->p),new Cooldown(remaining,total));}
    static void velocity(ServerPlayer p,double x,double z){
        CHANNEL.send(PacketDistributor.PLAYER.with(()->p),new HorizontalMotion(p.getId(),p.getUUID(),x,z));
    }
    /** Horizontal-only motion update. Preserve local jumping/falling velocity at receipt time. */
    public record HorizontalMotion(int entityId,UUID uuid,double x,double z){
        static void encode(HorizontalMotion p,FriendlyByteBuf b){b.writeVarInt(p.entityId);b.writeUUID(p.uuid);b.writeDouble(p.x);b.writeDouble(p.z);}
        static HorizontalMotion decode(FriendlyByteBuf b){return new HorizontalMotion(b.readVarInt(),b.readUUID(),b.readDouble(),b.readDouble());}
        static void handle(HorizontalMotion p,Supplier<NetworkEvent.Context> s){var c=s.get();c.enqueueWork(()->DistExecutor.unsafeRunWhenOn(Dist.CLIENT,()->()->DashClient.velocity(p)));c.setPacketHandled(true);}
    }
    private record Request(int forward,int left){
        static void encode(Request p,FriendlyByteBuf b){b.writeByte(p.forward);b.writeByte(p.left);}
        static Request decode(FriendlyByteBuf b){return new Request(b.readByte(),b.readByte());}
        static void handle(Request p,Supplier<NetworkEvent.Context> s){var c=s.get();c.enqueueWork(()->{var player=c.getSender();if(player!=null&&Math.abs(p.forward)<=1&&Math.abs(p.left)<=1)DashController.request(player,p.forward,p.left);});c.setPacketHandled(true);}
    }
    public record Pose(int entityId,UUID uuid,boolean active,Vec3 direction,int ticks){
        static void encode(Pose p,FriendlyByteBuf b){b.writeVarInt(p.entityId);b.writeUUID(p.uuid);b.writeBoolean(p.active);b.writeDouble(p.direction.x);b.writeDouble(p.direction.z);b.writeByte(p.ticks);}
        static Pose decode(FriendlyByteBuf b){return new Pose(b.readVarInt(),b.readUUID(),b.readBoolean(),new Vec3(b.readDouble(),0D,b.readDouble()),b.readUnsignedByte());}
        static void handle(Pose p,Supplier<NetworkEvent.Context> s){var c=s.get();c.enqueueWork(()->DistExecutor.unsafeRunWhenOn(Dist.CLIENT,()->()->DashClient.receive(p)));c.setPacketHandled(true);}
    }
    public record Cooldown(int remaining,int total){
        static void encode(Cooldown p,FriendlyByteBuf b){b.writeVarInt(p.remaining);b.writeVarInt(p.total);}
        static Cooldown decode(FriendlyByteBuf b){return new Cooldown(b.readVarInt(),b.readVarInt());}
        static void handle(Cooldown p,Supplier<NetworkEvent.Context> s){var c=s.get();c.enqueueWork(()->DistExecutor.unsafeRunWhenOn(Dist.CLIENT,()->()->DashClient.cooldown(p)));c.setPacketHandled(true);}
    }
}
