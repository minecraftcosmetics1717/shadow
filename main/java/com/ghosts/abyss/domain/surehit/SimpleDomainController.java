package com.ghosts.abyss.domain.surehit;

import com.ghosts.abyss.domain.clash.RefinementPoints;
import net.mcreator.jujutsucraft.init.JujutsucraftModMobEffects;
import net.mcreator.jujutsucraft.procedures.ActiveTickConditionProcedure;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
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
    private static final Map<UUID,State> STATES=new HashMap<>();
    private SimpleDomainController() {}
    private record Pressure(long tick,double rate) {}
    private static final class State {
        final ServerPlayer owner; final ServerLevel level; final Vec3 center; final double max;
        final Map<UUID,Pressure> pressure=new HashMap<>();
        double integrity; long lastTick=Long.MIN_VALUE;
        State(ServerPlayer p) { owner=p;level=p.serverLevel();center=p.position();max=SimpleDomainRefinement.capacity(p);integrity=max; }
    }
    public static boolean nativeCast(LivingEntity e) {
        var fx=e.getEffect(JujutsucraftModMobEffects.SIMPLE_DOMAIN.get());
        return fx!=null && fx.getAmplifier()>0;
    }
    private static boolean displaced(State s) {
        Vec3 d=s.owner.position().subtract(s.center);
        return d.horizontalDistanceSqr()>DISPLACEMENT*DISPLACEMENT || Math.abs(d.y)>HEIGHT_TOLERANCE;
    }
    private static boolean valid(State s) {
        return s.owner.isAlive() && !s.owner.isRemoved() && !s.owner.isSpectator() && s.owner.level()==s.level
                && nativeCast(s.owner) && !displaced(s) && s.integrity>0;
    }
    private static boolean inside(State s,LivingEntity t) {
        Vec3 d=t.position().subtract(s.center);
        return t.level()==s.level && d.horizontalDistanceSqr()<=RADIUS*RADIUS
                && d.y>=-1D && d.y<=2D;
    }
    public static boolean protects(LivingEntity target) {
        for(State s:STATES.values()) if(valid(s)&&inside(s,target)) return true;
        return false;
    }
    public static void afterKey(ServerPlayer p) {
        if (nativeCast(p) && !STATES.containsKey(p.getUUID())) start(p);
        else if (!nativeCast(p)) stop(p,false,null);
    }
    private static void start(ServerPlayer p) {
        if(!p.isAlive()||p.isSpectator()||!p.onGround()||p.isPassenger()||p.getAbilities().flying) {
            p.removeEffect(JujutsucraftModMobEffects.SIMPLE_DOMAIN.get()); return;
        }
        var fx=p.getEffect(JujutsucraftModMobEffects.SIMPLE_DOMAIN.get()); if(fx==null||fx.getAmplifier()<=0)return;
        State s=new State(p);STATES.put(p.getUUID(),s);
        // Preserve native amplifier, but replace the short duration with managed integrity.
        p.addEffect(new MobEffectInstance(fx.getEffect(),-1,fx.getAmplifier(),true,false,true));
        lock(p,true);p.setSprinting(false); send(s,true);
    }
    private static void lock(ServerPlayer p, boolean active) {
        var speed=p.getAttribute(Attributes.MOVEMENT_SPEED);if(speed==null)return;
        if(active && speed.getModifier(LOCK)==null) speed.addTransientModifier(new AttributeModifier(LOCK,"Abyss Simple Domain anchor",-1D,AttributeModifier.Operation.MULTIPLY_TOTAL));
        else if(!active) speed.removeModifier(LOCK);
    }
    private static void send(State s,boolean active) {
        SimpleDomainNetwork.pose(s.owner,new SimpleDomainNetwork.Ring(s.owner.getId(),s.owner.getUUID(),active,s.center,
                (float)(s.integrity/s.max), (int)Math.ceil(s.integrity),(int)s.max));
    }
    private static void stop(ServerPlayer p,boolean remove,String reason) {
        State s=STATES.remove(p.getUUID());lock(p,false);
        if(remove && nativeCast(p)) {
            p.removeEffect(JujutsucraftModMobEffects.SIMPLE_DOMAIN.get());
            // Native expiry callback may not run on an explicit removal; ensure normal cooldown.
            if(!p.hasEffect(JujutsucraftModMobEffects.COOLDOWN_TIME_SIMPLE_DOMAIN.get()))
                p.addEffect(new MobEffectInstance(JujutsucraftModMobEffects.COOLDOWN_TIME_SIMPLE_DOMAIN.get(),60,0));
        }
        if(s!=null)send(s,false);
        if(reason!=null)p.displayClientMessage(Component.literal(reason),true);
    }
    private static double pressureRate(Entity caster) {
        int rank=caster instanceof ServerPlayer p ? RefinementPoints.getRefinement(p) : 0;
        // The existing offensive refinement has a 0-50 scale, not 0-20.
        return 5D+0.5D*Math.max(0,Math.min(50,rank));
    }
    private static void mark(State s,Entity caster) {
        if(caster==null||caster==s.owner||caster.level()!=s.level||!valid(s))return;
        s.pressure.put(caster.getUUID(),new Pressure(s.level.getGameTime(),pressureRate(caster)));
    }
    /** Called once per active closed-domain sure-hit dispatch, including custom implementations. */
    public static void territory(ServerLevel level,Entity caster,Vec3 center,double radius) {
        if(caster==null||!Double.isFinite(radius)||radius<=0)return;
        for(State s:STATES.values()) if(s.level==level&&s.center.distanceToSqr(center)<=radius*radius)mark(s,caster);
    }
    /** Native sure-hit query: mark pressure once per source and block a protected target. */
    public static boolean blockSureHit(Entity caster,LivingEntity target) {
        boolean blocked=false;
        for(State s:STATES.values()) if(valid(s)&&inside(s,target)) {
            blocked=true;mark(s,caster);
        }
        return blocked;
    }
    @SubscribeEvent public static void tick(TickEvent.PlayerTickEvent e) {
        if(e.phase!=TickEvent.Phase.END||!(e.player instanceof ServerPlayer p))return;
        State s=STATES.get(p.getUUID());
        if(s==null) { if(nativeCast(p))start(p); else lock(p,false); return; }
        if(!nativeCast(p)||!p.isAlive()||p.isSpectator()) {stop(p,false,null);return;}
        if(p.level()!=s.level||displaced(s)||p.isPassenger()||p.getAbilities().flying) {
            stop(p,true,"Simple Domain canceled: position lost.");return;
        }
        if(!ActiveTickConditionProcedure.execute(p)){stop(p,true,"Simple Domain ended.");return;}
        lock(p,true); p.setSprinting(false);
        long now=s.level.getGameTime();
        if(s.lastTick!=now) {
            s.lastTick=now;s.pressure.entrySet().removeIf(v->now-v.getValue().tick()>10L);
            double rate=s.pressure.values().stream().mapToDouble(Pressure::rate).max().orElse(0D);
            s.integrity=Math.max(0D,s.integrity-rate/20D);
            if(s.integrity<=0D){stop(p,true,"Simple Domain shattered!");return;}
        }
        // The native amplifier-zero marker also supports custom/third-party sure-hit checks.
        // Refresh all entities inside the ring, without replacing their own positive cast.
        for(LivingEntity target:s.level.getEntitiesOfClass(LivingEntity.class,
                new AABB(s.center,s.center).inflate(RADIUS,2D,RADIUS),t->t!=p&&t.isAlive()&&!t.isSpectator())) {
            if(!inside(s,target)||nativeCast(target))continue;
            target.addEffect(new MobEffectInstance(JujutsucraftModMobEffects.SIMPLE_DOMAIN.get(),3,0,true,false,false));
        }
        if(p.tickCount%5==0)send(s,true);
    }
    @SubscribeEvent public static void login(PlayerEvent.PlayerLoggedInEvent e){if(e.getEntity() instanceof ServerPlayer p)stop(p,true,null);}
    @SubscribeEvent public static void logout(PlayerEvent.PlayerLoggedOutEvent e){if(e.getEntity() instanceof ServerPlayer p)stop(p,true,null);}
    @SubscribeEvent public static void changedDimension(PlayerEvent.PlayerChangedDimensionEvent e){if(e.getEntity() instanceof ServerPlayer p)stop(p,true,null);}
    @SubscribeEvent public static void clone(PlayerEvent.Clone e){if(e.getOriginal() instanceof ServerPlayer p)stop(p,true,null);if(e.getEntity() instanceof ServerPlayer p)lock(p,false);}
    @SubscribeEvent public static void stopped(ServerStoppedEvent e){STATES.clear();}
}
