package com.ghosts.abyss.client;

import com.ghosts.abyss.entity.PiercingBloodEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid="abyss",bus=Mod.EventBusSubscriber.Bus.FORGE,value=Dist.CLIENT)
public final class PiercingBloodSensitivity {
    private static final double PIERCING_MULTIPLIER=.35,RED_MULTIPLIER=.45,BLUE_MULTIPLIER=.65;
    private static Double originalSensitivity=null;private static double appliedMultiplier=1;
    private PiercingBloodSensitivity(){}
    @SubscribeEvent public static void onClientTick(TickEvent.ClientTickEvent event){
        if(event.phase!=TickEvent.Phase.END)return;Minecraft mc=Minecraft.getInstance();
        if(mc.player==null||mc.level==null){BlueControlClientState.setControlling(false);RedControlClientState.setControlling(false);}
        boolean firing=false;
        if(mc.level!=null&&mc.player!=null)for(Entity e:mc.level.entitiesForRendering())if(e instanceof PiercingBloodEntity beam&&!beam.isFixed()&&beam.getOwnerPlayer()==mc.player){firing=true;break;}
        double wanted=firing?PIERCING_MULTIPLIER:RedControlClientState.isControlling()?RED_MULTIPLIER:BlueControlClientState.isControlling()?BLUE_MULTIPLIER:1;
        if(wanted==1){if(originalSensitivity!=null){mc.options.sensitivity().set(originalSensitivity);originalSensitivity=null;}appliedMultiplier=1;return;}
        if(originalSensitivity==null)originalSensitivity=mc.options.sensitivity().get();
        if(appliedMultiplier!=wanted){mc.options.sensitivity().set(originalSensitivity*wanted);appliedMultiplier=wanted;}
    }
}
