package com.ghosts.abyss.domain.decorations;

import com.ghosts.abyss.domain.clash.DomainClashParticipants;
import com.ghosts.abyss.domain.core.DomainInstance;
import net.minecraft.server.level.ServerLevel;
import com.ghosts.abyss.domain.core.DomainDimension;
import com.ghosts.abyss.domain.core.DomainInstanceManager;
import net.minecraft.world.entity.Entity;

public final class DomainDecorations {
    private DomainDecorations() {}

    /** Spawn decorations for all active domain participants. */
    public static void spawn(ServerLevel level, DomainInstance inst) {
        if (level == null || inst == null) return;
        for (DomainClashParticipants.Participant p : inst.participants.all()) {
            spawnParticipant(level, inst, p);
        }
    }

    public static void spawnParticipant(ServerLevel level, DomainInstance inst,
                                        DomainClashParticipants.Participant participant) {
        if (level == null || inst == null || participant == null) return;

        // These domains have their own synchronization or duplication checks.
        switch ((int) participant.skillDomain) {
            case 1 -> { SukunaDecorations.syncSukunaShrine(level, inst, participant); return; }
            case 5 -> { YutaDecorations.spawnYutaDecorations(level, inst, participant); return; }
            case 38 -> UroDecorations.updateUroDecorationPosition(level, inst, participant);
            case 8 -> { DagonDecorations.spawnDagonPalmTrees(level, inst, participant); return; }
        }

        if (DecorationHelper.hasDecoration(level, inst, participant.entityId)) return;

        switch ((int) participant.skillDomain) {
            case 2 -> GojoDecorations.spawn(level, inst, participant);
            case 6 -> MegumiDecorations.spawn(level, inst, participant);
            case 12 -> RyuDomainDecorations.spawnInitial(level, inst, participant);
            case 15 -> MahitoDecorations.spawn(level, inst, participant);
            case 27 -> HigurumaDecorations.spawnHigurumaDecorations(level, inst, participant);
            case 29 -> HakariDecorations.spawnHakariGates(level, inst, participant);
            case 38 -> UroDecorations.spawn(level, inst, participant);
            case 39 -> YorozuDecorations.spawnYorozuDecorations(level, inst, participant);
            default -> SimpleDecorations.spawn(level, inst, participant);
        }
    }

    public static void sync(ServerLevel level, DomainInstance inst) {
        if (level == null || inst == null) return;
        MegumiDecorations.cleanupDefeatedMegumiSummons(level, inst);
        inst.yutaDecorationsSpawned.removeIf(casterId -> !inst.participants.contains(casterId));
        for (Entity entity : level.getEntities((Entity) null, DecorationHelper.arenaBox(inst), e ->
                e.getPersistentData().getBoolean("abyss_domain_decoration"))) {
            if (!entity.getPersistentData().hasUUID("abyss_decoration_owner")
                    || !inst.participants.contains(entity.getPersistentData()
                    .getUUID("abyss_decoration_owner"))) {
                entity.discard();
            }
        }
        spawn(level, inst);
    }

    public static void tick(ServerLevel level) {
        if (level == null) return;
        // Keep the original four-tick synchronization/particle cadence.
        if (level.getGameTime() % 4 != 0) return;
        for (int slot = 0; slot < DomainDimension.MAX_SLOTS; slot++) {
            DomainInstance inst = DomainInstanceManager.getBySlot(slot);
            if (inst != null) sync(level, inst);
            if (inst == null || (int) inst.skillDomain != 2) continue;
            GojoDecorations.spawnGojoParticles(level, inst);
        }
    }

    /** Remove decorations in this arena and reset Yuta's one-time spawning state. */
    public static void clear(ServerLevel level, DomainInstance inst) {
        if (level == null || inst == null) return;
        for (Entity entity : level.getEntities((Entity) null, DecorationHelper.arenaBox(inst),
                e -> e.getPersistentData().getBoolean("abyss_domain_decoration"))) {
            entity.discard();
        }
        inst.yutaDecorationsSpawned.clear();
    }
}
