package com.ghosts.abyss.domain.surehit;

import com.ghosts.abyss.domain.clash.RefinementPoints;
import net.mcreator.jujutsucraft.init.JujutsucraftModMobEffects;
import net.mcreator.jujutsucraft.procedures.ActiveTickConditionProcedure;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import java.util.*;

/** Native positive Simple Domain effect remains the compatibility marker. State is server-owned. */
@Mod.EventBusSubscriber(modid="abyss",bus=Mod.EventBusSubscriber.Bus.FORGE)
public final class SimpleDomainController {
    public static final double RADIUS=4D, DISPLACEMENT=.35D, HEIGHT_TOLERANCE=.45D;
    private static final UUID LOCK=UUID.fromString("4e130d25-7523-4de9-b5a2-586159ee8a64");
    private static final TagKey<EntityType<?>> SIMPLE=TagKey.create(Registries.ENTITY_TYPE,new ResourceLocation("jujutsucraft","can_use_simple_domain"));
    private static final TagKey<EntityType<?>> HWB=TagKey.create(Registries.ENTITY_TYPE,new ResourceLocation("jujutsucraft","can_use_hollow_wicker_basket"));
    private static final Map<UUID,State> STATES=new HashMap<>();
    private SimpleDomainController() {}
    private record Pressure(long tick,double rate,boolean hostile) {}
    private static final class State {
        final LivingEntity owner; final ServerLevel level; final Vec3 anchor; final double max;
        final boolean mobile; Vec3 lastPosition;
        final Map<UUID,Pressure> pressure=new HashMap<>();
        double integrity; long lastTick=Long.MIN_VALUE;
        State(LivingEntity p) {
            owner=p;level=(ServerLevel)p.level();anchor=p.position();lastPosition=anchor;
            mobile=SimpleDomainMastery.mobile(p);
            max=p instanceof ServerPlayer player ? SimpleDomainRefinement.capacity(player):100D;integrity=max;
        }
        Vec3 center(){return mobile?owner.position():anchor;}
    }
    public static boolean nativeCast(LivingEntity e) {
        var fx=e.getEffect(JujutsucraftModMobEffects.SIMPLE_DOMAIN.get());
        return fx!=null && fx.getAmplifier()>0;
    }
    /** Native JC uses the same positive effect for HWB; do not turn its hand
     * sign into a blue ring. Kusakabe's separately timed expanded style stays native. */
    public static boolean managesNpc(Entity e) {
        return e instanceof Mob mob && mob.getType().is(SIMPLE) && !mob.getType().is(HWB)
                && !NewShadowStyleRings.isSkill(mob);
    }
    private static boolean displaced(State s) {
        Vec3 d=s.owner.position().subtract(s.mobile?s.lastPosition:s.anchor);
        // Ordinary movement is allowed after mastery; abrupt relocation breaks the ring.
        if(s.mobile)return d.lengthSqr()>16D;
        return d.horizontalDistanceSqr()>DISPLACEMENT*DISPLACEMENT || Math.abs(d.y)>HEIGHT_TOLERANCE;
    }
    private static boolean valid(State s) {
        return s.owner.isAlive() && !s.owner.isRemoved() && !s.owner.isSpectator() && s.owner.level()==s.level
                && (s.owner instanceof ServerPlayer || managesNpc(s.owner))
                && !NewShadowStyleRings.isSkill(s.owner) && nativeCast(s.owner) && !displaced(s) && !flying(s.owner) && !s.owner.isFallFlying() && s.integrity>0;
    }
    private static boolean inside(State s,LivingEntity t) {
        Vec3 d=t.position().subtract(s.center());
        return t.level()==s.level && d.horizontalDistanceSqr()<=RADIUS*RADIUS
                && d.y>=-1D && d.y<=2D;
    }
    public static boolean protects(LivingEntity target) {
        for(State s:STATES.values()) if(valid(s)&&inside(s,target)) return true;
        return false;
    }
    public static void afterKey(ServerPlayer p) {
        if(NewShadowStyleRings.isSkill(p))return;
        if (nativeCast(p) && !STATES.containsKey(p.getUUID())) start(p);
        else if (!nativeCast(p)) stop(p,false,null);
    }
    public static void afterNpcKey(Mob mob) {
        if (!(mob.level() instanceof ServerLevel) || !managesNpc(mob)) return;
        if (nativeCast(mob) && state(mob)==null) start(mob);
        else if (!nativeCast(mob)) stop(mob,false,null);
    }
    private static State state(LivingEntity p) {
        State s=STATES.get(p.getUUID());
        // A teleported NPC can be reconstructed with the same UUID. The old
        // object must never anchor the new entity or send its old position.
        if(s!=null&&s.owner!=p){STATES.remove(p.getUUID(),s);lock(s.owner,false);s=null;}
        return s;
    }
    private static boolean flying(LivingEntity p) {
        return p instanceof ServerPlayer player && player.getAbilities().flying;
    }
    private static void start(LivingEntity p) {
        if(NewShadowStyleRings.isSkill(p))return;
        NewShadowStyleRings.clear(p);
        if(!(p.level() instanceof ServerLevel))return;
        if(p instanceof ServerPlayer player && !SimpleDomainMastery.learned(player)){
            p.removeEffect(JujutsucraftModMobEffects.SIMPLE_DOMAIN.get());return;
        }
        if(!p.isAlive()||p.isSpectator()||!p.onGround()||p.isPassenger()||flying(p)||p.isFallFlying()) {
            p.removeEffect(JujutsucraftModMobEffects.SIMPLE_DOMAIN.get()); return;
        }
        var fx=p.getEffect(JujutsucraftModMobEffects.SIMPLE_DOMAIN.get()); if(fx==null||fx.getAmplifier()<=0)return;
        State s=new State(p);STATES.put(p.getUUID(),s);
        // Keep players' established indefinite integrity-managed cast. NPCs
        // retain their native finite duration and native AI on/off decisions.
        if(p instanceof ServerPlayer) p.addEffect(new MobEffectInstance(fx.getEffect(),-1,fx.getAmplifier(),true,false,true));
        lock(p,!s.mobile);if(!s.mobile)p.setSprinting(false);send(s,true);
        SimpleDomainMastery.observeCast(p);
    }
    private static void lock(LivingEntity p, boolean active) {
        var speed=p.getAttribute(Attributes.MOVEMENT_SPEED);
        if(speed!=null){
            if(active && speed.getModifier(LOCK)==null) speed.addTransientModifier(new AttributeModifier(LOCK,"Abyss Simple Domain anchor",-1D,AttributeModifier.Operation.MULTIPLY_TOTAL));
            else if(!active) speed.removeModifier(LOCK);
        }
        if(active&&p instanceof Mob mob) mob.getNavigation().stop();
    }
    private static void send(State s,boolean active) {
        if(s.owner.isRemoved()||s.owner.level()!=s.level)return;
        SimpleDomainNetwork.pose(s.owner,new SimpleDomainNetwork.Ring(s.owner.getId(),s.owner.getUUID(),active,s.center(),
                (float)(s.integrity/s.max), (int)Math.ceil(s.integrity),(int)s.max,s.mobile));
    }
    private static void stop(LivingEntity p,boolean remove,String reason) {
        State s=STATES.get(p.getUUID());
        if(s!=null&&s.owner==p)STATES.remove(p.getUUID(),s);else s=null;
        lock(p,false);
        if(remove && nativeCast(p)) {
            p.removeEffect(JujutsucraftModMobEffects.SIMPLE_DOMAIN.get());
            // Native expiry callback may not run on an explicit removal; ensure normal cooldown.
            if(!p.hasEffect(JujutsucraftModMobEffects.COOLDOWN_TIME_SIMPLE_DOMAIN.get()))
                p.addEffect(new MobEffectInstance(JujutsucraftModMobEffects.COOLDOWN_TIME_SIMPLE_DOMAIN.get(),60,0));
        }
        if(s!=null)send(s,false);
        if(reason!=null&&p instanceof ServerPlayer player)player.displayClientMessage(Component.literal(reason),true);
    }
    private static double pressureRate(Entity caster) {
        int rank=caster instanceof ServerPlayer p ? RefinementPoints.getRefinement(p) : 0;
        return 5D+0.5D*Math.max(0,Math.min(50,rank));
    }
    private static void mark(State s,Entity caster) {
        if(caster==null||caster==s.owner||caster.level()!=s.level||!valid(s))return;
        var data=caster.getPersistentData();
        double domain=data.getDouble("skill_domain");
        double friend=s.owner.getPersistentData().getDouble("friend_num");
        boolean hostile=caster instanceof LivingEntity living && living.isAlive()
                && domain>0D && domain!=12D && domain!=27D && domain!=29D
                && !data.getBoolean("Failed") && !data.getBoolean("Cover") && !data.getBoolean("DomainDefeated")
                && !caster.isAlliedTo(s.owner) && !s.owner.isAlliedTo(caster)
                && (friend==0D || friend!=data.getDouble("friend_num"));
        s.pressure.put(caster.getUUID(),new Pressure(s.level.getGameTime(),pressureRate(caster),hostile));
    }
    /** Called once per active closed-domain sure-hit dispatch, including custom implementations. */
    public static void territory(ServerLevel level,Entity caster,Vec3 center,double radius) {
        if(caster==null||!Double.isFinite(radius)||radius<=0)return;
        for(State s:STATES.values()) if(s.level==level&&s.center().distanceToSqr(center)<=radius*radius)mark(s,caster);
    }
    /** Native sure-hit query: mark pressure once per source and block a protected target. */
    public static boolean blockSureHit(Entity caster,LivingEntity target) {
        boolean blocked=false;
        for(State s:STATES.values()) if(valid(s)&&inside(s,target)) {
            blocked=true;mark(s,caster);
        }
        return blocked;
    }
    /** Transition from an ordinary barrier to a native New Shadow Style attack.
     * Remove only the ordinary controller's own positive marker before the native skill creates its timed one. */
    public static void beforeStyle(LivingEntity p) {
        if(!(p.level() instanceof ServerLevel)||!NewShadowStyleRings.isSkill(p))return;
        if(state(p)!=null){stop(p,false,null);p.removeEffect(JujutsucraftModMobEffects.SIMPLE_DOMAIN.get());}
    }
    private static void tickState(LivingEntity p) {
        if(NewShadowStyleRings.isSkill(p)){
            beforeStyle(p);NewShadowStyleRings.update(p);return;
        }
        NewShadowStyleRings.clear(p);
        State s=state(p);
        if(s==null) { if(nativeCast(p))start(p); else lock(p,false); return; }
        if(!nativeCast(p)||!p.isAlive()||p.isSpectator()) {stop(p,false,null);return;}
        if(p.level()!=s.level||displaced(s)||p.isPassenger()||flying(p)||p.isFallFlying()) {
            stop(p,true,null);return;
        }
        // JC's generic predicate can be false for idle NPCs while an addon
        // owns their anti-domain action locks. Keep the player's CE check;
        // for NPCs retain the native invalid-skill rule and explicit AI state.
        if(p instanceof ServerPlayer ? !ActiveTickConditionProcedure.execute(p)
                : p.getPersistentData().getDouble("skill")<=-999D || p instanceof Mob mob&&mob.isNoAi()){
            stop(p,true,null);return;
        }
        lock(p,!s.mobile); if(!s.mobile)p.setSprinting(false);
        s.lastPosition=p.position();
        long now=s.level.getGameTime();
        if(s.lastTick!=now) {
            s.lastTick=now;s.pressure.entrySet().removeIf(v->now-v.getValue().tick()>10L);
            double rate=s.pressure.values().stream().mapToDouble(Pressure::rate).max().orElse(0D);
            if(p instanceof ServerPlayer player && s.pressure.values().stream().anyMatch(v->v.hostile()&&now-v.tick()<=1L))
                SimpleDomainMastery.practice(player);
            s.integrity=Math.max(0D,s.integrity-rate/20D);
            if(s.integrity<=0D){stop(p,true,null);return;}
        }
        // The native amplifier-zero marker also supports custom/third-party sure-hit checks.
        // Refresh all entities inside the ring, without replacing their own positive cast.
        for(LivingEntity target:s.level.getEntitiesOfClass(LivingEntity.class,
                new AABB(s.center(),s.center()).inflate(RADIUS,2D,RADIUS),t->t!=p&&t.isAlive()&&!t.isSpectator())) {
            if(!inside(s,target)||nativeCast(target))continue;
            target.addEffect(new MobEffectInstance(JujutsucraftModMobEffects.SIMPLE_DOMAIN.get(),3,0,true,false,false));
        }
        if(p.tickCount%5==0)send(s,true);
    }
    @SubscribeEvent public static void tick(TickEvent.PlayerTickEvent e) {
        if(e.phase==TickEvent.Phase.END&&e.player instanceof ServerPlayer p)tickState(p);
    }
    @SubscribeEvent public static void npcTick(LivingEvent.LivingTickEvent e) {
        if(!(e.getEntity() instanceof Mob mob)||!(mob.level() instanceof ServerLevel))return;
        if(NewShadowStyleRings.isSkill(mob)){
            beforeStyle(mob);NewShadowStyleRings.update(mob);return;
        }
        NewShadowStyleRings.clear(mob);
        if(!managesNpc(mob)) {
            // Leave native HWB and the distinct expanded New Shadow Style cast alone.
            if(state(mob)!=null)stop(mob,false,null);
            return;
        }
        if(nativeCast(mob)||state(mob)!=null)tickState(mob);
    }
    @SubscribeEvent public static void sweep(TickEvent.ServerTickEvent e) {
        if(e.phase!=TickEvent.Phase.END)return;
        // Unloaded/dead NPCs no longer receive LivingTickEvent.
        for(State s:new ArrayList<>(STATES.values())) {
            if(s.owner instanceof Mob && (!s.owner.isAlive()||s.owner.isRemoved()||s.owner.level()!=s.level
                    ||s.level.getEntity(s.owner.getUUID())!=s.owner))stop(s.owner,false,null);
        }
    }
    @SubscribeEvent public static void login(PlayerEvent.PlayerLoggedInEvent e){if(e.getEntity() instanceof ServerPlayer p)stop(p,true,null);}
    @SubscribeEvent public static void logout(PlayerEvent.PlayerLoggedOutEvent e){if(e.getEntity() instanceof ServerPlayer p)stop(p,true,null);}
    @SubscribeEvent public static void changedDimension(PlayerEvent.PlayerChangedDimensionEvent e){if(e.getEntity() instanceof ServerPlayer p)stop(p,true,null);}
    @SubscribeEvent public static void clone(PlayerEvent.Clone e){if(e.getOriginal() instanceof ServerPlayer p)stop(p,true,null);if(e.getEntity() instanceof ServerPlayer p)lock(p,false);}
    @SubscribeEvent public static void stopped(ServerStoppedEvent e){STATES.clear();}
}
