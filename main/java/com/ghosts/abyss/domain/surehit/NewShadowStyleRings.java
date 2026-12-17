package com.ghosts.abyss.domain.surehit;

import net.mcreator.jujutsucraft.init.JujutsucraftModMobEffects;
import net.mcreator.jujutsucraft.entity.KusakabeAtsuyaEntity;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import java.util.*;

/** Visual-only bridge for the native 3105 and 3107 skill stances. */
@Mod.EventBusSubscriber(modid="abyss",bus=Mod.EventBusSubscriber.Bus.FORGE)
public final class NewShadowStyleRings {
    private record View(LivingEntity owner,ServerLevel level,long tick,double radius){}
    private static final Map<UUID,View> VIEWS=new HashMap<>();
    private NewShadowStyleRings(){}
    public static boolean isSkill(Entity e){
        if(e==null)return false;
        double skill=e.getPersistentData().getDouble("skill");
        return skill==3105D||skill==3107D;
    }
    /** Both native techniques use level 4 for Kusakabe or the player's LV4 advancement. */
    private static double cap(LivingEntity e){
        if(e instanceof KusakabeAtsuyaEntity)return 16D;
        if(e instanceof ServerPlayer p){
            var adv=p.server.getAdvancements().getAdvancement(new ResourceLocation("jujutsucraft","skill_new_shadow_style_lv_4"));
            if(adv!=null&&p.getAdvancements().getOrStartProgress(adv).isDone())return 16D;
        }
        return 4D;
    }
    private static boolean active(LivingEntity e){
        return e.isAlive()&&!e.isRemoved()&&!e.isSpectator()&&isSkill(e)
                &&e.hasEffect(JujutsucraftModMobEffects.CURSED_TECHNIQUE.get())
                &&SimpleDomainController.nativeCast(e)
                &&!HollowWickerBasketEvents.protects(e);
    }
    public static void update(LivingEntity e){
        if(!(e.level() instanceof ServerLevel level))return;
        if(!active(e)){clear(e);return;}
        var fx=e.getEffect(JujutsucraftModMobEffects.SIMPLE_DOMAIN.get());
        if(fx==null||fx.isInfiniteDuration()){clear(e);return;}
        // Exact native attack-range formula (not a new hitbox or duration).
        double radius=Math.max(.1D,Math.min(cap(e),e.getBbWidth()+.025D*Math.max(0,fx.getDuration())));
        View old=VIEWS.get(e.getUUID());
        if(old!=null&&(old.owner()!=e||old.level()!=level)){VIEWS.remove(e.getUUID());old=null;}
        long now=level.getGameTime();
        if(old!=null&&old.tick()==now&&Math.abs(old.radius()-radius)<1e-6)return;
        // NPC observation is handled by the existing native-cast observer.
        if(old==null&&e instanceof ServerPlayer)SimpleDomainMastery.observeCast(e);
        VIEWS.put(e.getUUID(),new View(e,level,now,radius));
        SimpleDomainNetwork.pose(e,new SimpleDomainNetwork.Ring(e.getId(),e.getUUID(),true,e.position(),1F,0,0,true,radius,true));
    }
    public static void clear(LivingEntity e){
        View old=VIEWS.get(e.getUUID());
        if(old==null||old.owner()!=e)return;
        VIEWS.remove(e.getUUID());
        if(!e.isRemoved()&&e.level()==old.level())
            SimpleDomainNetwork.pose(e,new SimpleDomainNetwork.Ring(e.getId(),e.getUUID(),false,e.position(),1F,0,0,true,old.radius(),true));
    }
    @SubscribeEvent public static void sweep(TickEvent.ServerTickEvent event){
        if(event.phase!=TickEvent.Phase.END)return;
        for(View v:new ArrayList<>(VIEWS.values())){
            LivingEntity e=v.owner();
            if(!active(e)||e.level()!=v.level()||v.level().getEntity(e.getUUID())!=e)clear(e);
        }
    }
    @SubscribeEvent public static void logout(PlayerEvent.PlayerLoggedOutEvent event){clear(event.getEntity());}
    @SubscribeEvent public static void dimension(PlayerEvent.PlayerChangedDimensionEvent event){clear(event.getEntity());}
    @SubscribeEvent public static void clone(PlayerEvent.Clone event){clear(event.getOriginal());}
    @SubscribeEvent public static void stopped(ServerStoppedEvent event){VIEWS.clear();}
}
