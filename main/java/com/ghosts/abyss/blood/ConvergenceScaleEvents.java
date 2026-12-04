package com.ghosts.abyss.blood;

import net.mcreator.jujutsucraft.entity.BloodBallEntity;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import virtuoel.pehkui.api.ScaleTypes;

@Mod.EventBusSubscriber(modid="abyss", bus=Mod.EventBusSubscriber.Bus.FORGE)
public final class ConvergenceScaleEvents {
    @SubscribeEvent public static void onJoin(EntityJoinLevelEvent e) {
        if (!e.getLevel().isClientSide && e.getEntity() instanceof BloodBallEntity ball) {
            ScaleTypes.BASE.getScaleData(ball).setScale(.9F);
        }
    }
}
