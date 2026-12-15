package com.ghosts.abyss.domain.surehit;

import com.ghosts.abyss.domain.clash.RefinementPoints;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;
import java.util.Optional;
import java.util.function.Supplier;

@Mod.EventBusSubscriber(modid="abyss",bus=Mod.EventBusSubscriber.Bus.MOD)
public final class FallingBlossomNetwork {
    private static final String VERSION="2";
    private static final SimpleChannel CHANNEL=NetworkRegistry.newSimpleChannel(new ResourceLocation("abyss","falling_blossom"),()->VERSION,VERSION::equals,VERSION::equals);
    private static int clientLevel=-1;
    private FallingBlossomNetwork(){}
    public static int clientLevel(){return clientLevel;}
    public static void resetClient(){clientLevel=-1;}
    @SubscribeEvent public static void register(FMLCommonSetupEvent e){
        CHANNEL.registerMessage(0,Request.class,Request::encode,Request::decode,Request::handle,Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CHANNEL.registerMessage(1,Sync.class,Sync::encode,Sync::decode,Sync::handle,Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(2,Toggle.class,Toggle::encode,Toggle::decode,Toggle::handle,Optional.of(NetworkDirection.PLAY_TO_SERVER));
    }
    public static void toggle(){CHANNEL.sendToServer(new Toggle());}
    public record Toggle(){
        static void encode(Toggle p,FriendlyByteBuf b){}
        static Toggle decode(FriendlyByteBuf b){return new Toggle();}
        static void handle(Toggle p,Supplier<NetworkEvent.Context> s){var c=s.get();var player=c.getSender();if(player!=null)c.enqueueWork(()->FallingBlossomController.toggle(player));c.setPacketHandled(true);}
    }
    public static void request(boolean buy){CHANNEL.sendToServer(new Request(buy));}
    private static void sync(ServerPlayer p){RefinementPoints.sync(p);CHANNEL.send(PacketDistributor.PLAYER.with(()->p),new Sync(FallingBlossomRefinement.level(p)));}
    public record Request(boolean buy){
        static void encode(Request p,FriendlyByteBuf b){b.writeBoolean(p.buy);}
        static Request decode(FriendlyByteBuf b){return new Request(b.readBoolean());}
        static void handle(Request p,Supplier<NetworkEvent.Context> s){var c=s.get();c.enqueueWork(()->{var player=c.getSender();if(player!=null){if(p.buy)FallingBlossomRefinement.purchase(player);sync(player);}});c.setPacketHandled(true);}
    }
    public record Sync(int level){
        static void encode(Sync p,FriendlyByteBuf b){b.writeVarInt(p.level);}
        static Sync decode(FriendlyByteBuf b){return new Sync(b.readVarInt());}
        static void handle(Sync p,Supplier<NetworkEvent.Context> s){var c=s.get();c.enqueueWork(()->clientLevel=Math.max(0,Math.min(FallingBlossomRefinement.MAX,p.level)));c.setPacketHandled(true);}
    }
}
