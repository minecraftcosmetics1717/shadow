package com.ghosts.abyss.domain.decorations;

import com.ghosts.abyss.domain.clash.DomainClashParticipants;
import com.ghosts.abyss.domain.core.DomainInstance;
import net.minecraft.server.level.ServerLevel;

final class MahitoDecorations {
    private MahitoDecorations() {}

    // Self-Embodiment of Perfection: server-side hand totem.
    // The floor hand remains in client/sky/types/MahitoFloorHandRenderer.java.
    private static final double DISTANCE = 57.0;
    private static final double HEIGHT = 1.0;
    private static final float SCALE = 3.0F;

    static void spawn(ServerLevel level, DomainInstance inst,
                      DomainClashParticipants.Participant participant) {
        DecorationHelper.spawnOnSide(level, inst, participant, "jujutsucraft:entity_hands",
                DISTANCE, HEIGHT, SCALE);
    }
}
