package com.ghosts.abyss.domain.decorations;

import com.ghosts.abyss.domain.clash.DomainClashParticipants;
import com.ghosts.abyss.domain.core.DomainInstance;
import net.minecraft.server.level.ServerLevel;
import com.ghosts.abyss.domain.core.DomainDimension;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.registries.ForgeRegistries;
import virtuoel.pehkui.api.ScaleTypes;
import java.util.UUID;

final class DecorationHelper {
    private DecorationHelper() {}

    static AABB arenaBox(DomainInstance inst) {
        BlockPos c = inst.arenaCenter;
        int r = DomainDimension.OUTER_RADIUS + 4;
        return new AABB(c.getX() - r, c.getY() - r, c.getZ() - r,
                c.getX() + r + 1, c.getY() + r + 1, c.getZ() + r + 1);
    }

    static boolean hasDecoration(ServerLevel level, DomainInstance inst, UUID casterId) {
        return !level.getEntities((Entity) null, arenaBox(inst), entity ->
                entity.getPersistentData().getBoolean("abyss_domain_decoration")
                        && entity.getPersistentData().hasUUID("abyss_decoration_owner")
                        && casterId.equals(entity.getPersistentData().getUUID("abyss_decoration_owner"))).isEmpty();
    }

    /** Place a single decoration on the participant's assigned side. */
    static void spawnOnSide(ServerLevel level, DomainInstance inst,
                            DomainClashParticipants.Participant participant,
                            String entityId, double distance, double offsetY, float scale) {
        double offsetX = 0.0;
        double offsetZ = 0.0;
        float yaw = 0.0F;
        switch (participant.side) {
            case NORTH -> { offsetZ = -distance; yaw = 0.0F; }
            case SOUTH -> { offsetZ = distance; yaw = 180.0F; }
            case WEST -> { offsetX = -distance; yaw = 90.0F; }
            case EAST -> { offsetX = distance; yaw = 270.0F; }
        }
        spawnDecoration(level, inst, entityId, offsetX, offsetY, offsetZ, yaw,
                participant.entityId, scale);
    }

    /** A scale of 1 leaves the entity's original scale untouched. */
    static void spawnDecoration(ServerLevel level, DomainInstance inst, String entityId,
                                double offsetX, double offsetY, double offsetZ,
                                float yaw, UUID casterId, float scale) {
        EntityType<?> type = ForgeRegistries.ENTITY_TYPES.getValue(new ResourceLocation(entityId));
        if (type == null) return;
        Entity entity = type.create(level);
        if (entity == null) return;

        double x = inst.arenaCenter.getX() + 0.5 + offsetX;
        double y = inst.arenaCenter.getY() + offsetY;
        double z = inst.arenaCenter.getZ() + 0.5 + offsetZ;
        entity.moveTo(x, y, z, yaw, 0.0F);
        entity.setInvulnerable(true);
        entity.setNoGravity(true);
        if (scale != 1.0F) ScaleTypes.BASE.getScaleData(entity).setScale(scale);
        if (entity instanceof LivingEntity living) living.setYHeadRot(yaw);
        if (entity instanceof Mob mob) mob.setNoAi(true);
        entity.getPersistentData().putBoolean("abyss_domain_decoration", true);
        entity.getPersistentData().putUUID("abyss_decoration_owner", casterId);
        level.addFreshEntity(entity);
    }
}
