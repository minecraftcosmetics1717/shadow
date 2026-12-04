package com.ghosts.abyss.domain.decorations;

import com.ghosts.abyss.domain.clash.DomainClashParticipants;
import com.ghosts.abyss.domain.core.DomainInstance;
import net.minecraft.server.level.ServerLevel;
import com.ghosts.abyss.domain.core.DomainDimension;
import net.mcreator.jujutsucraft.init.JujutsucraftModEntities;
import net.minecraft.world.entity.Entity;

final class UroDecorations {
    private UroDecorations() {}

    static void spawn(ServerLevel level, DomainInstance inst,
                      DomainClashParticipants.Participant participant) {
        double distance = inst.participants.size() > 1 ? DomainDimension.INNER_RADIUS * 0.5D : 0.0D;
        DecorationHelper.spawnOnSide(level, inst, participant, "jujutsucraft:entity_domain_uro",
                distance, 1.0, 1.0F);
    }

    static void updateUroDecorationPosition(ServerLevel level, DomainInstance inst,
                                            DomainClashParticipants.Participant participant) {
        // Center when alone, halfway to the wall during clashes.
        double distance = inst.participants.size() > 1 ? DomainDimension.INNER_RADIUS * 0.5D : 0.0D;
        double x = inst.arenaCenter.getX() + 0.5D;
        double y = inst.arenaCenter.getY() + 1.0D;
        double z = inst.arenaCenter.getZ() + 0.5D;
        switch (participant.side) {
            case NORTH -> z -= distance;
            case SOUTH -> z += distance;
            case WEST -> x -= distance;
            case EAST -> x += distance;
        }
        for (Entity entity : level.getEntities((Entity) null, DecorationHelper.arenaBox(inst),
                e -> e.getType() == JujutsucraftModEntities.ENTITY_DOMAIN_URO.get()
                        && e.getPersistentData().getBoolean("abyss_domain_decoration")
                        && e.getPersistentData().hasUUID("abyss_decoration_owner")
                        && participant.entityId.equals(e.getPersistentData().getUUID("abyss_decoration_owner")))) {
            if (entity.distanceToSqr(x, y, z) > 0.01D) entity.setPos(x, y, z);
        }
    }
}
