package com.ghosts.abyss.domain.core;

import net.minecraft.world.entity.MobSpawnType;
import net.minecraftforge.event.entity.living.MobSpawnEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Prevent ambient mob spawning in the separate domain dimension. */
@Mod.EventBusSubscriber(modid = "abyss", bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class DomainSpawnEvents {
    private DomainSpawnEvents() {}

    private static boolean isBlocked(MobSpawnType type) {
        return type == MobSpawnType.NATURAL
                || type == MobSpawnType.CHUNK_GENERATION
                || type == MobSpawnType.PATROL;
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onSpawnCheck(MobSpawnEvent.PositionCheck event) {
        if (event.getLevel().getLevel().dimension().equals(DomainDimension.ID)
                && isBlocked(event.getSpawnType())) {
            event.setResult(Event.Result.DENY);
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onFinalizeSpawn(MobSpawnEvent.FinalizeSpawn event) {
        if (event.getLevel().getLevel().dimension().equals(DomainDimension.ID)
                && isBlocked(event.getSpawnType())) {
            event.setSpawnCancelled(true);
        }
    }
}
