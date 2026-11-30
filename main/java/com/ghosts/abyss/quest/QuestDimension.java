package com.ghosts.abyss.quest;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.saveddata.SavedData;

/** Shared, permanent quest dimension. No domain arena lifecycle is involved. */
public final class QuestDimension {
    public static final ResourceKey<Level> ID = ResourceKey.create(
            Registries.DIMENSION, new ResourceLocation("abyss", "quest_world"));

    // Legacy Phase 1 platform coordinates, used only for cleanup.
    public static final BlockPos TEST_ARRIVAL = new BlockPos(0, 64, 0);

    private QuestDimension() {}

    public static boolean isQuestWorld(LevelAccessor world) {
        return world instanceof Level level && level.dimension().equals(ID);
    }

    /** Remove only the old generated test platform, and only once. */
    public static void removeLegacyTestPlatform(ServerLevel level) {
        TestPlatformData data = level.getDataStorage().computeIfAbsent(
                TestPlatformData::load, TestPlatformData::new, "abyss_quest_test_platform");
        if (!data.built) return;
        BlockPos floor = TEST_ARRIVAL.below();
        for (int dx = -6; dx <= 6; dx++) {
            for (int dz = -6; dz <= 6; dz++) {
                BlockPos pos = floor.offset(dx, 0, dz);
                if (level.getBlockState(pos).is(Blocks.STONE_BRICKS)) {
                    level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
                }
            }
        }
        data.built = false;
        data.setDirty();
    }

    private static final class TestPlatformData extends SavedData {
        private boolean built;

        private static TestPlatformData load(CompoundTag tag) {
            TestPlatformData data = new TestPlatformData();
            data.built = tag.getBoolean("built");
            return data;
        }

        @Override
        public CompoundTag save(CompoundTag tag) {
            tag.putBoolean("built", built);
            return tag;
        }
    }
}
