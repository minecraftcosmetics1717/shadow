
package com.ghosts.abyss.quest;

import net.minecraft.world.entity.MobSpawnType;

import net.minecraftforge.event.entity.living.MobSpawnEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(
        modid = "abyss",
        bus = Mod.EventBusSubscriber.Bus.FORGE
)
public final class QuestSpawnEvents {

    private QuestSpawnEvents() {}

    private static boolean isAllowed(MobSpawnType type) {
        return type == MobSpawnType.COMMAND
                || type == MobSpawnType.SPAWN_EGG
                || type == MobSpawnType.MOB_SUMMONED;
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onSpawnCheck(
            MobSpawnEvent.PositionCheck event
    ) {
        if (!event.getLevel().getLevel()
                .dimension().equals(QuestDimension.ID)) {
            return;
        }

        if (!isAllowed(event.getSpawnType())) {
            event.setResult(Event.Result.DENY);
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onFinalizeSpawn(
            MobSpawnEvent.FinalizeSpawn event
    ) {
        if (!event.getLevel().getLevel()
                .dimension().equals(QuestDimension.ID)) {
            return;
        }

        if (!isAllowed(event.getSpawnType())) {
            event.setSpawnCancelled(true);
        }
    }
}
