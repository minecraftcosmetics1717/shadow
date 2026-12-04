package com.ghosts.abyss.domain.decorations;

import com.ghosts.abyss.domain.clash.DomainClashParticipants;
import com.ghosts.abyss.domain.core.DomainInstance;
import net.minecraft.server.level.ServerLevel;

final class HakariDecorations {
    private HakariDecorations() {}

    static void spawnHakariGates(ServerLevel level, DomainInstance inst,
                                 DomainClashParticipants.Participant participant) {
        // Six gates per side, twelve total.
        final int gatesPerSide = 6;
        final double rowOffset = 43.0;
        final double spacing = 14.0;
        boolean eastWestRows = participant.side == DomainClashParticipants.Side.NORTH
                || participant.side == DomainClashParticipants.Side.SOUTH;
        for (int side = -1; side <= 1; side += 2) {
            for (int i = 0; i < gatesPerSide; i++) {
                double along = (i - (gatesPerSide - 1) / 2.0) * spacing;
                double x;
                double z;
                float yaw;
                if (eastWestRows) {
                    x = side * rowOffset;
                    z = along;
                    yaw = side < 0 ? 90.0F : 270.0F;
                } else {
                    x = along;
                    z = side * rowOffset;
                    yaw = side < 0 ? 0.0F : 180.0F;
                }
                DecorationHelper.spawnDecoration(level, inst, "jujutsucraft:ticket_gate",
                        x, 1.0, z, yaw, participant.entityId, 2.0F);
            }
        }
    }
}
