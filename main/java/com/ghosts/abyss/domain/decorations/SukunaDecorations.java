package com.ghosts.abyss.domain.decorations;

import com.ghosts.abyss.domain.clash.DomainClashParticipants;
import com.ghosts.abyss.domain.core.DomainInstance;
import net.minecraft.server.level.ServerLevel;
import net.mcreator.jujutsucraft.init.JujutsucraftModEntities;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import virtuoel.pehkui.api.ScaleTypes;

final class SukunaDecorations {
    private SukunaDecorations() {}

    static void syncSukunaShrine(ServerLevel level, DomainInstance inst,
                                 DomainClashParticipants.Participant participant) {
        // Centered when alone; toward the assigned side during clashes.
        double distance = inst.participants.size() > 1 ? 54.0D : 0.0D;
        double x = inst.arenaCenter.getX() + 0.5D;
        double y = inst.arenaCenter.getY() + 0.0D;
        double z = inst.arenaCenter.getZ() + 0.5D;
        float yaw = 0.0F;
        switch (participant.side) {
            case NORTH -> { z -= distance; yaw = 0.0F; }
            case SOUTH -> { z += distance; yaw = 180.0F; }
            case WEST -> { x -= distance; yaw = 90.0F; }
            case EAST -> { x += distance; yaw = 270.0F; }
        }

        Entity existing = null;
        for (Entity entity : level.getEntities((Entity) null, DecorationHelper.arenaBox(inst),
                e -> e.getPersistentData().getBoolean("abyss_sukuna_shrine")
                        && e.getPersistentData().hasUUID("abyss_decoration_owner")
                        && participant.entityId.equals(e.getPersistentData().getUUID("abyss_decoration_owner")))) {
            if (existing == null) {
                existing = entity;
            } else {
                entity.discard();
            }
        }
        if (existing != null) {
            ScaleTypes.BASE.getScaleData(existing).setScale(3.0F);
            if (existing.distanceToSqr(x, y, z) > 0.01D) existing.setPos(x, y, z);
            existing.setYRot(yaw);
            if (existing instanceof LivingEntity living) {
                living.setYHeadRot(yaw);
                living.setYBodyRot(yaw);
            }
            return;
        }

        Entity shrine = JujutsucraftModEntities.ENTITY_MALEVOLENT_SHRINE.get().create(level);
        if (shrine == null) return;
        shrine.moveTo(x, y, z, yaw, 0.0F);
        shrine.setInvulnerable(true);
        shrine.setNoGravity(true);
        ScaleTypes.BASE.getScaleData(shrine).setScale(3.0F);
        if (shrine instanceof Mob mob) {
            mob.setNoAi(true);
            mob.setYHeadRot(yaw);
            mob.setYBodyRot(yaw);
        }
        shrine.getPersistentData().putBoolean("abyss_domain_decoration", true);
        shrine.getPersistentData().putBoolean("abyss_sukuna_shrine", true);
        shrine.getPersistentData().putUUID("abyss_decoration_owner", participant.entityId);
        level.addFreshEntity(shrine);
    }
}
