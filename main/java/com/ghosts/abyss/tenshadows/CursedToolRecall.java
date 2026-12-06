package com.ghosts.abyss.tenshadows;

import net.mcreator.jujutsucraft.network.JujutsucraftModVariables;
import net.mcreator.jujutsucraft.procedures.DieTenShadowsTechniqueProcedure;
import net.mcreator.jujutsucraft.procedures.ReturnTenShadowsNumProcedure;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraftforge.registries.ForgeRegistries;
import java.util.ArrayList;
import java.util.List;

/** Forced recall: use native recall bookkeeping, never damage or kill a summon. */
public final class CursedToolRecall {
    private static final TagKey<EntityType<?>> SHIKIGAMI = TagKey.create(Registries.ENTITY_TYPE,
            new ResourceLocation("jujutsucraft", "ten_shadows_technique"));
    private static final ResourceLocation SHADOW_DOG = new ResourceLocation("jujutsucrafts", "divine_dog_shadow");
    private CursedToolRecall() {}

    public static void recall(ServerPlayer owner) {
        var vars = owner.getCapability(JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY).orElse(null);
        if (vars == null || (vars.PlayerCurseTechnique != 6D && vars.PlayerCurseTechnique2 != 6D)) return;
        // Collect first: discard removes entities from their level's collections.
        List<Entity> summons = new ArrayList<>();
        String ownerId = owner.getStringUUID();
        double friend = owner.getPersistentData().getDouble("friend_num");
        for (ServerLevel level : owner.server.getAllLevels()) {
            for (Entity summon : level.getAllEntities()) {
                if (summon == owner || !summon.isAlive() || summon.isRemoved()) continue;
                var data = summon.getPersistentData();
                if (!ownerId.equals(data.getString("OWNER_UUID")) || !data.getBoolean("Ambush")
                        || data.getBoolean("domain_entity") || data.getBoolean("Despawn")) continue;
                if (friend == 0D || (friend != data.getDouble("friend_num")
                        && friend != data.getDouble("friend_num2"))) continue;
                if (!summon.getType().is(SHIKIGAMI) && !WellsSummonTracker.isWells(summon)
                        && !SHADOW_DOG.equals(ForgeRegistries.ENTITY_TYPES.getKey(summon.getType()))) continue;
                summons.add(summon);
            }
        }
        // Handles loaded and unloaded tracked Wells entities, releases Nue/Toad reservations.
        WellsSummonTracker.recall(owner);
        for (Entity summon : summons) {
            if (summon.isRemoved()) continue;
            var data = summon.getPersistentData();
            // JC checks Ambush BEFORE Despawn. Match FollowEntityProcedure's exact recall state.
            data.putBoolean("flag_despawn", true);
            data.putBoolean("Ambush", false);
            data.putDouble("Ambush_Number", 1D);
            data.putBoolean("Despawn", true);
            // Call in owner's level so JC resolves the correct owner even across dimensions.
            // Addon-only summons return 0; do not write TenShadowsTechnique0 or duplicate their tracking.
            if (ReturnTenShadowsNumProcedure.execute(summon) > 0D) {
                DieTenShadowsTechniqueProcedure.execute(owner.serverLevel(), summon);
            }
            if (summon.level() instanceof ServerLevel level) {
                level.sendParticles(ParticleTypes.SQUID_INK, summon.getX(),
                        summon.getY() + summon.getBbHeight() * 0.5D, summon.getZ(),
                        12, 0.3D, 0.3D, 0.3D, 0D);
            }
            summon.discard();
        }
    }
}
