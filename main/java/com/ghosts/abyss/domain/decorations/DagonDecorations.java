package com.ghosts.abyss.domain.decorations;

import com.ghosts.abyss.domain.clash.DomainClashParticipants;
import com.ghosts.abyss.domain.core.DomainInstance;
import net.minecraft.server.level.ServerLevel;
import com.ghosts.abyss.block.ModBlocks;
import com.ghosts.abyss.domain.arena.DagonDomainTerrain;
import net.mcreator.jujutsucraft.init.JujutsucraftModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

final class DagonDecorations {
    private DagonDecorations() {}

    static void spawnDagonPalmTrees(ServerLevel level, DomainInstance inst,
                                     DomainClashParticipants.Participant participant) {
        final int TREE_COUNT = 16;
        final double MIN_SPACING = 8.0D;
        // Fixed positions so trees do not move when the domain rebuilds.
        RandomSource random = RandomSource.create(820816L);
        List<BlockPos> positions = new ArrayList<>();
        for (int attempt = 0; attempt < 500 && positions.size() < TREE_COUNT; attempt++) {
            double forward = 29.0D + random.nextDouble() * 24.0D;
            double lateral = -44.0D + random.nextDouble() * 88.0D;
            int x;
            int z;
            switch (participant.side) {
                case NORTH -> {
                    x = (int) Math.round(lateral);
                    z = (int) Math.round(-forward);
                }
                case SOUTH -> {
                    x = (int) Math.round(-lateral);
                    z = (int) Math.round(forward);
                }
                case WEST -> {
                    x = (int) Math.round(-forward);
                    z = (int) Math.round(-lateral);
                }
                case EAST -> {
                    x = (int) Math.round(forward);
                    z = (int) Math.round(lateral);
                }
                default -> { continue; }
            }
            if (x * x + z * z > 55 * 55) continue;
            if (DagonDomainTerrain.regionAt(x, z, participant.side) != DagonDomainTerrain.Region.GRASS) continue;
            boolean tooClose = false;
            for (BlockPos other : positions) {
                double dx = x - other.getX();
                double dz = z - other.getZ();
                if (dx * dx + dz * dz < MIN_SPACING * MIN_SPACING) {
                    tooClose = true;
                    break;
                }
            }
            if (!tooClose) positions.add(new BlockPos(x, 0, z));
        }

        // Find existing trees belonging to this participant and remove duplicates.
        Map<Integer, Entity> existing = new HashMap<>();
        for (Entity entity : level.getEntities((Entity) null, DecorationHelper.arenaBox(inst),
                e -> e.getPersistentData().getBoolean("abyss_domain_decoration")
                        && e.getType() == JujutsucraftModEntities.PALM_TREE.get()
                        && e.getPersistentData().hasUUID("abyss_decoration_owner")
                        && participant.entityId.equals(e.getPersistentData().getUUID("abyss_decoration_owner")))) {
            int index = entity.getPersistentData().getInt("abyss_dagon_palm_index");
            if (existing.containsKey(index)) {
                entity.discard();
            } else {
                existing.put(index, entity);
            }
        }

        for (int i = 0; i < positions.size(); i++) {
            BlockPos offset = positions.get(i);
            BlockPos grassPos = inst.arenaCenter.offset(offset.getX(), 1, offset.getZ());
            BlockPos sandPos = grassPos.below();
            // Trees require both raised grass and supporting sand.
            boolean hasGrass = level.getBlockState(grassPos).is(ModBlocks.DOMAIN_GRASS.get());
            boolean hasSand = level.getBlockState(sandPos).is(ModBlocks.DOMAIN_SAND.get());
            boolean validGround = hasGrass && hasSand;
            Entity oldTree = existing.get(i);
            if (!validGround) {
                if (oldTree != null) oldTree.discard();
                continue;
            }
            if (oldTree != null && !oldTree.isRemoved()) continue;
            Entity tree = JujutsucraftModEntities.PALM_TREE.get().create(level);
            if (tree == null) continue;
            double px = inst.arenaCenter.getX() + 0.5D + offset.getX();
            double py = inst.arenaCenter.getY() + 2.0D;
            double pz = inst.arenaCenter.getZ() + 0.5D + offset.getZ();
            float yaw = random.nextFloat() * 360.0F;
            tree.moveTo(px, py, pz, yaw, 0.0F);
            tree.setInvulnerable(true);
            tree.setNoGravity(true);
            if (tree instanceof Mob mob) mob.setNoAi(true);
            if (tree instanceof LivingEntity living) living.setYHeadRot(yaw);
            tree.getPersistentData().putBoolean("abyss_domain_decoration", true);
            tree.getPersistentData().putUUID("abyss_decoration_owner", participant.entityId);
            tree.getPersistentData().putInt("abyss_dagon_palm_index", i);
            tree.getPersistentData().putString("OWNER_UUID", participant.entityId.toString());
            level.addFreshEntity(tree);
        }
    }
}
