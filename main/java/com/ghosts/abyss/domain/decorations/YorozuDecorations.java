package com.ghosts.abyss.domain.decorations;

import com.ghosts.abyss.domain.clash.DomainClashParticipants;
import com.ghosts.abyss.domain.core.DomainInstance;
import net.minecraft.server.level.ServerLevel;

final class YorozuDecorations {
    private YorozuDecorations() {}

    static void spawnYorozuDecorations(ServerLevel level, DomainInstance inst,
                                      DomainClashParticipants.Participant participant) {
        if (level == null || inst == null || participant == null) return;
        final int decorationCount = 12;
        final double minDistance = 24.0D;
        final double maxDistance = 53.0D;
        double sideAngle = switch (participant.side) {
            case NORTH -> Math.PI;
            case SOUTH -> 0.0D;
            case WEST -> Math.PI * 1.5D;
            case EAST -> Math.PI * 0.5D;
        };
        for (int i = 0; i < decorationCount; i++) {
            double angle = sideAngle + (Math.PI * 2.0D * i / decorationCount)
                    + (level.random.nextDouble() - 0.5D) * 0.25D;
            double distance = minDistance + level.random.nextDouble() * (maxDistance - minDistance);
            double offsetX = Math.sin(angle) * distance;
            double offsetZ = Math.cos(angle) * distance;
            float yaw = level.random.nextFloat() * 360.0F;
            DecorationHelper.spawnDecoration(level, inst, "jujutsucraft:entity_threefold_affliction",
                    offsetX, 3.0D, offsetZ, yaw, participant.entityId, 1.0F);
        }
    }
}
