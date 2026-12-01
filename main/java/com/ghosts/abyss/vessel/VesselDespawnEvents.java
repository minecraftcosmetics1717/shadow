package com.ghosts.abyss.vessel;

import com.ghosts.abyss.entity.VesselBodyEntity;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;
import net.minecraftforge.event.entity.living.MobSpawnEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(
        modid = "abyss",
        bus = Mod.EventBusSubscriber.Bus.FORGE
)
public final class VesselDespawnEvents {

    @SubscribeEvent
    public static void onDespawn(MobSpawnEvent.AllowDespawn event) {
        Mob mob = event.getEntity();

        if (!(mob.level() instanceof ServerLevel level)) return;

        int range = level.getServer().getScaledTrackingDistance(
                mob.getType().clientTrackingRange() * 16);

        for (ServerPlayer player : level.players()) {
            if (!VesselPossession.isActive(player)) continue;

            if (!(player.getCamera() instanceof VesselBodyEntity body)) {
                continue;
            }

            if (!body.isAlive()) continue;

            double dx = Math.abs(mob.getX() - body.getX());
            double dz = Math.abs(mob.getZ() - body.getZ());

            if (dx <= range && dz <= range) {
                event.setResult(Event.Result.DENY);
                return;
            }
        }
    }
}