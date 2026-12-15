package com.ghosts.abyss.event;

import java.util.Random;
import java.util.Set;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;
import net.mcreator.jujutsucraft.init.JujutsucraftModMobEffects;

/** NPC effects remain native; player baskets are now synchronized geometry. */
@Mod.EventBusSubscriber
public class HwbParticleTicker {
    private static final Random RANDOM=new Random();
    private static final Set<String> HWB_BOSS_ENTITIES=Set.of("jujutsucraft:sukuna_perfect","jujutsucraft:sukuna","jujutsucraft:sukuna_fushiguro","jujutsucraft:reggie_star","jujutsucraft:kashimo_hajime","jujutsucrafts:kashimo_old");
    @SubscribeEvent public static void onLevelTick(TickEvent.LevelTickEvent event){
        if(event.phase!=TickEvent.Phase.END||!(event.level instanceof ServerLevel level))return;
        for(var e:level.getAllEntities())if(e instanceof LivingEntity living&&living.isAlive()){
            var id=ForgeRegistries.ENTITY_TYPES.getKey(living.getType());
            if(id==null||!HWB_BOSS_ENTITIES.contains(id.toString())||!living.hasEffect(JujutsucraftModMobEffects.SIMPLE_DOMAIN.get()))continue;
            double radius=Math.max(1.35,living.getBbWidth()*1.2);int count=living.getDeltaMovement().horizontalDistanceSqr()>.005?8:16;
            for(int i=0;i<count;i++){
                int n=RANDOM.nextInt(40);double y=1D-2D*n/39D,r=Math.sqrt(1D-y*y),theta=Math.PI*(3D-Math.sqrt(5D))*n;
                level.sendParticles(ParticleTypes.WAX_OFF,living.getX()+Math.cos(theta)*r*radius,living.getY()+living.getBbHeight()*.5+y*radius,living.getZ()+Math.sin(theta)*r*radius,1,0,0,0,0);
            }
        }
    }
}
