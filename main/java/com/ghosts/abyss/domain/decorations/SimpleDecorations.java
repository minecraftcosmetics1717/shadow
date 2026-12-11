package com.ghosts.abyss.domain.decorations;

import com.ghosts.abyss.domain.clash.DomainClashParticipants;
import com.ghosts.abyss.domain.core.DomainInstance;
import net.minecraft.server.level.ServerLevel;

final class SimpleDecorations {
    private SimpleDecorations() {}

    static void spawn(ServerLevel level, DomainInstance inst,
                      DomainClashParticipants.Participant participant) {
        switch ((int) participant.skillDomain) {
            case 9 -> DecorationHelper.spawnOnSide(level, inst, participant,
                    "jujutsucraft:entity_jupiter", 42.0, 6.0, 1.0F);
            case 10 -> DecorationHelper.spawnOnSide(level, inst, participant,
                    "jujutsucraft:entity_heart", 51.0, 2.0, 3.0F);
            case 18 -> DecorationHelper.spawnOnSide(level, inst, participant,
                    "jujutsucraft:entity_womb_profusion",
                    inst.participants.size() > 1 ? 52.0D : 0.0D, 1.0D, 1.0F);
            case 19 -> DecorationHelper.spawnOnSide(level, inst, participant,
                    "jujutsucraft:entity_time_cell_moon_palace", 43.0, 3.5, 1.0F);
            case 28 -> DecorationHelper.spawnOnSide(level, inst, participant,
                    "jujutsucraft:entity_temple_main", 46.0, 1.0, 2.0F);
            default -> { }
        }
    }
}
