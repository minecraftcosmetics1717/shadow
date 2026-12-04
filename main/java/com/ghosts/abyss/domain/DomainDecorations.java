package com.ghosts.abyss.domain;

import com.ghosts.abyss.domain.clash.DomainClashParticipants;
import com.ghosts.abyss.domain.core.DomainInstance;
import net.minecraft.server.level.ServerLevel;

/** Compatibility entry point for existing callers; implementation lives in decorations. */
public final class DomainDecorations {
    private DomainDecorations() {}

    public static void spawn(ServerLevel level, DomainInstance inst) {
        com.ghosts.abyss.domain.decorations.DomainDecorations.spawn(level, inst);
    }

    public static void spawnParticipant(ServerLevel level, DomainInstance inst,
                                        DomainClashParticipants.Participant participant) {
        com.ghosts.abyss.domain.decorations.DomainDecorations.spawnParticipant(level, inst, participant);
    }

    public static void sync(ServerLevel level, DomainInstance inst) {
        com.ghosts.abyss.domain.decorations.DomainDecorations.sync(level, inst);
    }

    public static void tick(ServerLevel level) {
        com.ghosts.abyss.domain.decorations.DomainDecorations.tick(level);
    }

    public static void clear(ServerLevel level, DomainInstance inst) {
        com.ghosts.abyss.domain.decorations.DomainDecorations.clear(level, inst);
    }
}
