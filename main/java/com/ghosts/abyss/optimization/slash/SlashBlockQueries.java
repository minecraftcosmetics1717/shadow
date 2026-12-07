package com.ghosts.abyss.optimization.slash;

import com.ghosts.abyss.domain.core.DomainDimension;
import com.ghosts.abyss.quest.QuestDimension;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkStatus;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraftforge.registries.ForgeRegistries;
import net.mcreator.jujutsucraft.procedures.ReturnEntitySizeProcedure;

/** Read-only, short-lived block queries. Never cache a non-air result across destruction. */
public final class SlashBlockQueries {
    private static final ResourceLocation JC_SLASH = new ResourceLocation("jujutsucraft", "projectile_slash");
    private static final ResourceLocation JCS_SLASH = new ResourceLocation("jujutsucrafts", "entity_dismantle");

    private SlashBlockQueries() {}

    public static boolean isSlash(Entity entity) {
        if (entity == null) return false;
        ResourceLocation id = ForgeRegistries.ENTITY_TYPES.getKey(entity.getType());
        return JC_SLASH.equals(id) || JCS_SLASH.equals(id);
    }

    public static boolean protectedWorld(Level level) {
        return level.dimension().equals(DomainDimension.ID) || QuestDimension.isQuestWorld(level);
    }

    public static boolean safeThread(Level level) {
        return level.isClientSide || (level instanceof ServerLevel server && server.getServer().isSameThread());
    }

    /** A missing chunk is UNKNOWN, not air. Native queries remain responsible for those. */
    private static ChunkAccess loadedChunk(Level level, int cx, int cz) {
        if (level instanceof ServerLevel server) return server.getChunkSource().getChunkNow(cx, cz);
        if (level.isClientSide) return level.getChunkSource().getChunk(cx, cz, ChunkStatus.FULL, false);
        return null;
    }

    /** Check the exact cube traversed by the native BlockDestroyAllDirection procedure.
     * Only bypass it when every intersected in-height section is demonstrably all air. */
    public static boolean destructionCubeIsAir(ServerLevel level, double x, double y, double z, double blockRange) {
        if (!Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z)
                || !Double.isFinite(blockRange)) return false;
        if (Math.abs(x) > 30_000_000 || Math.abs(z) > 30_000_000 || Math.abs(y) > 30_000_000) return false;
        long side = Math.round(blockRange >= 1D ? blockRange * 2D : 1D);
        // Avoid extra work for unusual modded sizes; the native procedure handles them.
        if (side < 1 || side > 128) return false;
        int x0 = (int)Math.round(x - side * 0.5D);
        int y0 = (int)Math.round(y - side * 0.5D);
        int z0 = (int)Math.round(z - side * 0.5D);
        int x1 = x0 + (int)side - 1, z1 = z0 + (int)side - 1;
        int y1 = y0 + (int)side - 1;
        y0 = Math.max(y0, level.getMinBuildHeight());
        y1 = Math.min(y1, level.getMaxBuildHeight() - 1);
        if (y0 > y1) return true;
        for (int cx = x0 >> 4; cx <= (x1 >> 4); cx++) {
            for (int cz = z0 >> 4; cz <= (z1 >> 4); cz++) {
                ChunkAccess chunk = loadedChunk(level, cx, cz);
                if (chunk == null) return false;
                LevelChunkSection[] sections = chunk.getSections();
                int from = chunk.getSectionIndex(y0), to = chunk.getSectionIndex(y1);
                if (from < 0 || to >= sections.length) return false;
                for (int si = from; si <= to; si++) {
                    LevelChunkSection section = sections[si];
                    if (section == null || !section.hasOnlyAir()) return false;
                }
            }
        }
        return true;
    }

    /** A one-call probe caches only the last loaded section reference, not its air status.
     * In Cleave, setBlock can change that status during the very same call. */
    public static final class AirProbe {
        private final Level level;
        private int lastCx = Integer.MIN_VALUE, lastCz = Integer.MIN_VALUE;
        private int lastSy = Integer.MIN_VALUE;
        private ChunkAccess chunk;
        private LevelChunkSection section;

        public AirProbe(Level level) { this.level = level; }

        public boolean knownAir(int x, int y, int z) {
            if (level.isOutsideBuildHeight(y)) return true;
            int cx = x >> 4, cz = z >> 4, sy = y >> 4;
            if (cx != lastCx || cz != lastCz) {
                lastCx = cx;
                lastCz = cz;
                lastSy = Integer.MIN_VALUE;
                chunk = loadedChunk(level, cx, cz);
                section = null;
            }
            if (sy != lastSy) {
                lastSy = sy;
                section = null;
                if (chunk != null) {
                    int index = chunk.getSectionIndex(y);
                    LevelChunkSection[] sections = chunk.getSections();
                    if (index >= 0 && index < sections.length) section = sections[index];
                }
            }
            return section != null && section.hasOnlyAir();
        }
    }

    /** Null means use the original procedure. Keep its exact two rays and half-block samples. */
    public static Boolean insideWall(Level level, double x, double y, double z, Entity entity, boolean vertical) {
        if (!Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z)
                || Math.abs(x) > 30_000_000 || Math.abs(z) > 30_000_000 || Math.abs(y) > 30_000_000) return null;
        double size = Math.max(ReturnEntitySizeProcedure.execute(entity), 1D);
        if (!Double.isFinite(size)) return null;
        long samples = Math.max(Math.round(6D * size), 2L);
        if (samples > 8192) return null;
        AirProbe probe = new AirProbe(level);
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int ray = 0; ray < 2; ray++) {
            // Float additions intentionally match JC before conversion to radians.
            double yaw = Math.toRadians(vertical ? entity.getYRot() + 90F
                    : entity.getYRot() + (ray == 0 ? 0F : 180F));
            double pitch = Math.toRadians(vertical ? entity.getXRot() + (ray == 0 ? 90F : -90F) : 0D);
            double vx = Math.cos(yaw) * Math.cos(pitch);
            double vy = Math.sin(pitch) * -1D;
            double vz = Math.sin(yaw) * Math.cos(pitch);
            int px = 0, py = 0, pz = 0;
            boolean previous = false;
            for (int i = 1; i <= samples; i++) {
                double d = i * 0.5D;
                int bx = Mth.floor(x + vx * d), by = Mth.floor(y + vy * d), bz = Mth.floor(z + vz * d);
                if (previous && bx == px && by == py && bz == pz) continue;
                previous = true;
                px = bx; py = by; pz = bz;
                if (probe.knownAir(bx, by, bz)) continue;
                if (!level.isEmptyBlock(pos.set(bx, by, bz))) return true;
            }
        }
        return false;
    }
}
