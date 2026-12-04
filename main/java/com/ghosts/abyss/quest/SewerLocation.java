package com.ghosts.abyss.quest;

import com.ghosts.abyss.Abyss;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraftforge.registries.ForgeRegistries;

import java.io.InputStream;

/** Permanent shared sewer. Coordinates below are relative to the supplied NBT. */
public final class SewerLocation {
    public static final String ID = "abyss:sewer";
    private static final ResourceLocation RESOURCE =
            new ResourceLocation("abyss", "structures/sewer.nbt");
    private static final int WIDTH = 53, HEIGHT = 11, LENGTH = 113;
    // Center the footprint at X/Z zero, not its corner.
    public static final BlockPos ORIGIN = new BlockPos(-26, 64, -56);
    public static final BlockPos ARRIVAL = ORIGIN.offset(44, 2, 55);
    public static final float ARRIVAL_YAW = 90.0F; // West, away from ladder support.
    private static final String SAVE_ID = "abyss_quest_sewer_v1";

    private SewerLocation() {}

    public static boolean ensureBuilt(ServerLevel level, ServerPlayer player) {
        if (!QuestDimension.isQuestWorld(level)) return false;
        SewerData data = level.getDataStorage().computeIfAbsent(
                SewerData::load, SewerData::new, SAVE_ID);
        if (data.built) {
            if (level.getBlockState(ORIGIN.offset(45, 3, 55)).is(Blocks.LADDER)
                    && level.getBlockState(ORIGIN.offset(9, 4, 12)).is(Blocks.BLACK_CONCRETE)
                    && level.getBlockState(ORIGIN.offset(31, 5, 34)).is(Blocks.BLUE_TERRACOTTA)) {
                return true;
            }
            player.sendSystemMessage(Component.literal(
                    "The saved sewer is missing blocks. Check the quest world and installed mods."));
            return false;
        }
        try {
            CompoundTag root;
            try (InputStream in = level.getServer().getResourceManager()
                    .getResourceOrThrow(RESOURCE).open()) {
                root = NbtIo.readCompressed(in);
            }
            ListTag size = root.getList("size", Tag.TAG_INT);
            if (size.size() != 3 || size.getInt(0) != WIDTH
                    || size.getInt(1) != HEIGHT || size.getInt(2) != LENGTH) {
                throw new IllegalStateException("Unexpected sewer NBT size");
            }
            // Validate every palette entry before changing the world. Missing mods
            // must not silently turn the intended structure into air.
            for (Tag raw : root.getList("palette", Tag.TAG_COMPOUND)) {
                CompoundTag entry = (CompoundTag) raw;
                ResourceLocation id = new ResourceLocation(entry.getString("Name"));
                if (!ForgeRegistries.BLOCKS.containsKey(id)) {
                    throw new IllegalStateException("Missing sewer block: " + id);
                }
                Block block = ForgeRegistries.BLOCKS.getValue(id);
                CompoundTag properties = entry.getCompound("Properties");
                for (String key : properties.getAllKeys()) {
                    Property<?> prop = block.getStateDefinition().getProperty(key);
                    if (prop == null || prop.getValue(properties.getString(key)).isEmpty()) {
                        throw new IllegalStateException("Incompatible sewer block state: "
                                + id + " " + key + "=" + properties.getString(key));
                    }
                }
            }
            StructureTemplate template = new StructureTemplate();
            // The source was made on a newer version. Load the normalized palette
            // directly rather than invoking a forward-only data fixer.
            template.load(BuiltInRegistries.BLOCK.asLookup(), root);
            for (int cx = Math.floorDiv(ORIGIN.getX(), 16);
                    cx <= Math.floorDiv(ORIGIN.getX() + WIDTH - 1, 16); cx++) {
                for (int cz = Math.floorDiv(ORIGIN.getZ(), 16);
                        cz <= Math.floorDiv(ORIGIN.getZ() + LENGTH - 1, 16); cz++) {
                    level.getChunk(cx, cz);
                }
            }
            boolean placed = template.placeInWorld(level, ORIGIN, ORIGIN,
                    new StructurePlaceSettings().setIgnoreEntities(true).setKnownShape(true),
                    level.random, Block.UPDATE_CLIENTS);
            if (!placed) throw new IllegalStateException("Sewer template placement failed");
            if (!level.getBlockState(ORIGIN.offset(45, 3, 55)).is(Blocks.LADDER)
                    || !level.getBlockState(ARRIVAL.below()).is(Blocks.DEEPSLATE_BRICKS)
                    || !level.getBlockState(ARRIVAL).isAir()
                    || !level.getBlockState(ARRIVAL.above()).isAir()
                    || !level.getBlockState(ORIGIN.offset(9, 4, 12)).is(Blocks.BLACK_CONCRETE)
                    || !level.getBlockState(ORIGIN.offset(31, 5, 34)).is(Blocks.BLUE_TERRACOTTA)) {
                throw new IllegalStateException("Sewer arrival or encounter blocks failed to place");
            }
            data.built = true;
            data.setDirty();
            // The old platform is below the new structure, outside its footprint in Y.
            QuestDimension.removeLegacyTestPlatform(level);
            return true;
        } catch (Exception ex) {
            Abyss.LOGGER.error("[Abyss] Failed to build sewer", ex);
            player.sendSystemMessage(Component.literal("Could not load sewer: " + ex.getMessage()));
            return false;
        }
    }

    public static boolean isExit(BlockPos worldPos) {
        BlockPos p = worldPos.subtract(ORIGIN);
        return p.getX() == 45 && p.getZ() == 55 && p.getY() >= 3 && p.getY() <= 9;
    }

    public static boolean isBreathingWall(BlockPos worldPos) {
        BlockPos p = worldPos.subtract(ORIGIN);
        int y = p.getY(), z = p.getZ();
        if (p.getX() != 31) return false;
        return switch (y) {
            case 2, 8 -> z >= 32 && z <= 36;
            case 3 -> z >= 31 && z <= 37;
            case 4, 5, 6, 7 -> z >= 30 && z <= 38;
            case 9 -> z == 33 || z == 35;
            default -> false;
        };
    }

    public static boolean isMahitoWall(BlockPos worldPos) {
        BlockPos p = worldPos.subtract(ORIGIN);
        return p.getX() == 9 && p.getY() >= 1 && p.getY() <= 9
                && p.getZ() >= 8 && p.getZ() <= 16;
    }

    public static boolean outsideRecoveryBounds(ServerPlayer player) {
        return player.getX() < ORIGIN.getX() - 3
                || player.getX() > ORIGIN.getX() + WIDTH + 3
                || player.getZ() < ORIGIN.getZ() - 3
                || player.getZ() > ORIGIN.getZ() + LENGTH + 3
                || player.getY() < ORIGIN.getY() - 4
                || player.getY() > ORIGIN.getY() + HEIGHT + 5;
    }

    public static void recover(ServerPlayer player) {
        if (!ensureBuilt(player.serverLevel(), player)) return;
        player.teleportTo(player.serverLevel(), ARRIVAL.getX() + 0.5,
                ARRIVAL.getY(), ARRIVAL.getZ() + 0.5, ARRIVAL_YAW, 0.0F);
        player.setDeltaMovement(0, 0, 0);
        player.fallDistance = 0;
    }

    private static final class SewerData extends SavedData {
        private boolean built;
        private static SewerData load(CompoundTag tag) {
            SewerData data = new SewerData();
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
