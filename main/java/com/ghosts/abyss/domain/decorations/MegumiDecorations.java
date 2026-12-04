package com.ghosts.abyss.domain.decorations;

import com.ghosts.abyss.domain.clash.DomainClashParticipants;
import com.ghosts.abyss.domain.core.DomainInstance;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;

final class MegumiDecorations {
    private MegumiDecorations() {}

    static void spawn(ServerLevel level, DomainInstance inst,
                      DomainClashParticipants.Participant participant) {
        DecorationHelper.spawnOnSide(level, inst, participant,
                "jujutsucraft:entity_chimera_shadow_garden", 52.0, 1.0, 3.0F);
    }

    static void cleanupDefeatedMegumiSummons(ServerLevel level, DomainInstance inst) {
        TagKey<EntityType<?>> tenShadowsTag = TagKey.create(Registries.ENTITY_TYPE,
                new ResourceLocation("jujutsucraft", "ten_shadows_technique"));
        for (Entity summoned : level.getEntities((Entity) null, DecorationHelper.arenaBox(inst),
                e -> e.getPersistentData().getBoolean("domain_entity") && e.getType().is(tenShadowsTag))) {
            String ownerUuid = summoned.getPersistentData().getString("OWNER_UUID");
            if (ownerUuid.isEmpty()) continue;
            boolean ownerStillParticipating = false;
            for (DomainClashParticipants.Participant participant : inst.participants.all()) {
                if (participant.skillDomain == 6.0D && participant.entityId.toString().equals(ownerUuid)) {
                    ownerStillParticipating = true;
                    break;
                }
            }
            if (!ownerStillParticipating) summoned.discard();
        }
    }
}
