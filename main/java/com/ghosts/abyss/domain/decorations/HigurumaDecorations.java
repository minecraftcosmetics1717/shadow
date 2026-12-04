package com.ghosts.abyss.domain.decorations;

import com.ghosts.abyss.domain.clash.DomainClashParticipants;
import com.ghosts.abyss.domain.core.DomainInstance;
import net.minecraft.server.level.ServerLevel;

final class HigurumaDecorations {
    private HigurumaDecorations() {}

    static void spawnHigurumaDecorations(ServerLevel level, DomainInstance inst,
                                        DomainClashParticipants.Participant participant) {
        final int decorationCount = 20;
        final double radius = 48.0D;
        for (int i = 0; i < decorationCount; i++) {
            double angle = Math.PI * 2.0D * i / decorationCount;
            double offsetX = Math.cos(angle) * radius;
            double offsetZ = Math.sin(angle) * radius;
            float yaw = (float) Math.toDegrees(angle) + 90.0F;
            DecorationHelper.spawnDecoration(level, inst, "jujutsucraft:entity_guillotine",
                    offsetX, 1.0D, offsetZ, yaw, participant.entityId, 2.0F);
        }
        double judgeX = 0.0D;
        double judgeZ = 0.0D;
        float judgeYaw = 0.0F;
        switch (participant.side) {
            case NORTH -> { judgeZ = -18.0D; judgeYaw = 0.0F; }
            case SOUTH -> { judgeZ = 18.0D; judgeYaw = 180.0F; }
            case WEST -> { judgeX = -18.0D; judgeYaw = 270.0F; }
            case EAST -> { judgeX = 18.0D; judgeYaw = 90.0F; }
        }
        DecorationHelper.spawnDecoration(level, inst, "jujutsucraft:judgeman",
                judgeX, 1.0D, judgeZ, judgeYaw, participant.entityId, 2.0F);
    }
}
