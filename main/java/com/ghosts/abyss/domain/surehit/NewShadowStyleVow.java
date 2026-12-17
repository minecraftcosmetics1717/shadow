package com.ghosts.abyss.domain.surehit;

import com.ghosts.abyss.phone.PhoneUnlockNetwork;
import com.ghosts.abyss.phone.PhoneUnlocks;
import com.ghosts.abyss.reinforcement.ReinforcementData;
import com.ghosts.abyss.reinforcement.ReinforcementStat;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Persistent New Shadow Style agreement. Quest code owns the instructor and recovery conditions. */
@Mod.EventBusSubscriber(modid="abyss",bus=Mod.EventBusSubscriber.Bus.FORGE)
public final class NewShadowStyleVow {
    public static final double HEALTH_COST=8D;
    public static final double OFFER_RANGE=6D;
    private static final long OFFER_TICKS=20*60L;
    private static final String KEY="abyss_new_shadow_style_vow";
    private static final String ACTIVE="active", COMPLETED="completed", SPONSOR="sponsor";
    private static final UUID HEALTH_MODIFIER=UUID.fromString("0e40a794-e98b-449e-bef7-6dc01e486a2f");
    private record Offer(ServerLevel level,UUID sponsor,long expires){}
    private static final Map<UUID,Offer> OFFERS=new HashMap<>();
    private NewShadowStyleVow(){}

    private static CompoundTag read(Player p){return p.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG).getCompound(KEY);}
    private static void write(Player p,CompoundTag vow){
        var root=p.getPersistentData();var saved=root.getCompound(Player.PERSISTED_NBT_TAG);
        saved.put(KEY,vow);root.put(Player.PERSISTED_NBT_TAG,saved);
    }
    public static boolean active(Player p){return read(p).getBoolean(ACTIVE);}
    public static boolean completed(Player p){return read(p).getBoolean(COMPLETED);}
    public static UUID sponsor(Player p){var data=read(p);return data.hasUUID(SPONSOR)?data.getUUID(SPONSOR):null;}
    private static boolean canLearn(ServerPlayer p){
        return SimpleDomainMastery.eligible(p)&&!SimpleDomainMastery.learned(p)&&!active(p)&&!completed(p)
                &&ReinforcementData.level(p,ReinforcementStat.CE_EFFICIENCY)>=SimpleDomainMastery.REQUIRED_EFFICIENCY
                &&p.getAttribute(Attributes.MAX_HEALTH)!=null&&p.getMaxHealth()>HEALTH_COST+1D;
    }
    private static boolean near(ServerPlayer p,Entity e){return e instanceof Mob m&&m.isAlive()&&!m.isRemoved()
            &&p.level()==m.level()&&p.distanceToSqr(m)<=OFFER_RANGE*OFFER_RANGE&&p.hasLineOfSight(m);}

    /** Trusted instructor/quest entry point. No ordinary NPC offers this until wired by a quest. */
    public static boolean offer(ServerPlayer p,Mob instructor){
        SimpleDomainMastery.migrate(p);
        if(!canLearn(p)||!near(p,instructor))return false;
        OFFERS.put(p.getUUID(),new Offer(p.serverLevel(),instructor.getUUID(),p.serverLevel().getGameTime()+OFFER_TICKS));
        p.sendSystemMessage(Component.literal(instructor.getName().getString()+": I can teach you Simple Domain. In return, the vow will take a portion of your lifespan (four maximum hearts).")
                .withStyle(ChatFormatting.GOLD));
        p.sendSystemMessage(Component.literal("[Accept binding vow]")
                .withStyle(s->s.withColor(ChatFormatting.GREEN).withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND,"/abyss newshadowstyle accept")))
                .append(Component.literal("  "))
                .append(Component.literal("[Decline]").withStyle(s->s.withColor(ChatFormatting.RED).withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND,"/abyss newshadowstyle decline")))));
        return true;
    }
    public static boolean accept(ServerPlayer p){
        SimpleDomainMastery.migrate(p);
        Offer offer=OFFERS.remove(p.getUUID());
        if(offer==null||p.level()!=offer.level||offer.level.getGameTime()>=offer.expires||!canLearn(p))return false;
        Entity e=offer.level.getEntity(offer.sponsor);
        if(!near(p,e))return false;
        var data=read(p);
        data.putBoolean(ACTIVE,true);data.putBoolean(COMPLETED,false);data.putUUID(SPONSOR,e.getUUID());
        var type=ForgeRegistries.ENTITY_TYPES.getKey(e.getType());
        if(type!=null)data.putString("sponsor_type",type.toString());
        data.putString("sponsor_name",e.getName().getString());
        // Learn only after verifying the entire agreement. The normal learning API
        // awards the existing JC advancement and leaves movement mastery at its current value.
        if(!SimpleDomainMastery.learn(p))return false;
        write(p,data);apply(p);
        PhoneUnlockNetwork.sync(p,PhoneUnlocks.mask(p));
        p.sendSystemMessage(Component.literal("New Shadow Style binding vow accepted. Maximum health reduced by four hearts.").withStyle(ChatFormatting.GOLD));
        return true;
    }
    /** Remove just our modifier; grade, reinforcement and temporary bonuses remain intact. */
    private static void apply(ServerPlayer p){
        var attribute=p.getAttribute(Attributes.MAX_HEALTH);if(attribute==null)return;
        var current=attribute.getModifier(HEALTH_MODIFIER);
        if(active(p)){
            if(current==null||Double.compare(current.getAmount(),-HEALTH_COST)!=0||current.getOperation()!=AttributeModifier.Operation.ADDITION){
                if(current!=null)attribute.removeModifier(HEALTH_MODIFIER);
                attribute.addPermanentModifier(new AttributeModifier(HEALTH_MODIFIER,"Abyss New Shadow Style lifespan vow",-HEALTH_COST,AttributeModifier.Operation.ADDITION));
            }
            if(p.getHealth()>p.getMaxHealth())p.setHealth(p.getMaxHealth());
        }else if(current!=null)attribute.removeModifier(HEALTH_MODIFIER);
    }
    /** Trusted future quest API. Quest validates its objective and passes the recorded
     * instructor identity; this method refuses duplicates or a different instructor. */
    public static boolean recoverFromQuest(ServerPlayer p,UUID instructor){
        var data=read(p);
        if(!data.getBoolean(ACTIVE)||instructor==null||!instructor.equals(sponsor(p)))return false;
        data.putBoolean(ACTIVE,false);data.putBoolean(COMPLETED,true);write(p,data);apply(p);
        p.sendSystemMessage(Component.literal("New Shadow Style vow ended. Your four maximum hearts have been restored.").withStyle(ChatFormatting.GREEN));
        return true;
    }
    @SubscribeEvent public static void tick(TickEvent.PlayerTickEvent e){
        if(e.phase==TickEvent.Phase.END&&e.player instanceof ServerPlayer p&&p.tickCount%20==0)apply(p);
    }
    @SubscribeEvent public static void clone(PlayerEvent.Clone e){
        var prior=read(e.getOriginal());if(!prior.isEmpty())write(e.getEntity(),prior.copy());
        OFFERS.remove(e.getOriginal().getUUID());
    }
    @SubscribeEvent public static void login(PlayerEvent.PlayerLoggedInEvent e){if(e.getEntity() instanceof ServerPlayer p)apply(p);}
    @SubscribeEvent public static void respawn(PlayerEvent.PlayerRespawnEvent e){if(e.getEntity() instanceof ServerPlayer p)apply(p);}
    @SubscribeEvent public static void dimension(PlayerEvent.PlayerChangedDimensionEvent e){if(e.getEntity() instanceof ServerPlayer p){OFFERS.remove(p.getUUID());apply(p);}}
    @SubscribeEvent public static void logout(PlayerEvent.PlayerLoggedOutEvent e){OFFERS.remove(e.getEntity().getUUID());}
    @SubscribeEvent public static void stopped(ServerStoppedEvent e){OFFERS.clear();}
    @SubscribeEvent public static void commands(RegisterCommandsEvent e){
        var vow=Commands.literal("newshadowstyle")
            .then(Commands.literal("offer").requires(s->s.hasPermission(2))
                .then(Commands.argument("instructor",EntityArgument.entity()).executes(c->{
                    ServerPlayer p=c.getSource().getPlayerOrException();Entity target=EntityArgument.getEntity(c,"instructor");
                    boolean ok=target instanceof Mob instructor&&offer(p,instructor);
                    if(!ok)c.getSource().sendFailure(Component.literal("Cannot offer vow: require a nearby living NPC, CE Efficiency 10, sufficient maximum health and unlearned Simple Domain."));
                    return ok?1:0;
                })))
            .then(Commands.literal("accept").executes(c->{
                boolean ok=accept(c.getSource().getPlayerOrException());
                if(!ok)c.getSource().sendFailure(Component.literal("No valid New Shadow Style offer. It may have expired or its requirements are no longer met."));return ok?1:0;
            }))
            .then(Commands.literal("decline").executes(c->{OFFERS.remove(c.getSource().getPlayerOrException().getUUID());c.getSource().sendSuccess(()->Component.literal("Binding vow declined."),false);return 1;}))
            .then(Commands.literal("status").executes(c->{
                ServerPlayer p=c.getSource().getPlayerOrException();var d=read(p);
                c.getSource().sendSuccess(()->Component.literal(active(p)?"Active: -4 maximum hearts | Instructor: "+d.getString("sponsor_name"):completed(p)?"Completed: maximum hearts restored":"No accepted New Shadow Style vow."),false);return 1;
            }))
            .then(Commands.literal("testrecover").requires(s->s.hasPermission(2)).executes(c->{
                ServerPlayer p=c.getSource().getPlayerOrException();boolean ok=recoverFromQuest(p,sponsor(p));
                if(!ok)c.getSource().sendFailure(Component.literal("No active vow to recover."));return ok?1:0;
            }));
        e.getDispatcher().register(Commands.literal("abyss").then(vow));
    }
}
