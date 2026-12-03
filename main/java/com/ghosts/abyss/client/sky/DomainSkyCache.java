package com.ghosts.abyss.client.sky;

import com.ghosts.abyss.block.DomainSkyBlock;
import com.ghosts.abyss.block.DomainSkyBlock.SkyType;
import com.ghosts.abyss.block.ModBlocks;
import com.ghosts.abyss.domain.core.DomainDimension;
import com.mojang.blaze3d.vertex.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.block.state.BlockState;
import org.joml.Matrix4f;
import java.util.*;

/** Owns the single section scan queue and cached visible sky block faces. */
final class DomainSkyCache {
    private static final int HORIZONTAL_RANGE = 8;
    private static final int VERTICAL_RANGE = 8;
    private static final int INITIAL_CHECKS_PER_TICK = 24;
    private static final int NORMAL_CHECKS_PER_TICK = 8;

    private record SectionKey(int x, int y, int z) {}
    private static class CachedSection {
        long signature;
        EnumMap<SkyType, VertexBuffer> masks = new EnumMap<>(SkyType.class);
        CachedSection(long signature) { this.signature = signature; }
        void close() {
            for (VertexBuffer buffer : masks.values()) buffer.close();
            masks.clear();
        }
    }

    private static final Map<SectionKey, CachedSection> CACHE = new HashMap<>();
    private static final ArrayDeque<SectionKey> QUEUE = new ArrayDeque<>();
    private static ClientLevel lastLevel;
    private static SectionKey lastCenter;
    private static boolean initialScan = true;
    private static boolean boostedScan = false;
    private DomainSkyCache() {}

    static boolean isEmpty() { return CACHE.isEmpty(); }

    static boolean drawMasks(SkyType type, Matrix4f worldMatrix, Matrix4f projection) {
        boolean hasMasks = false;
        for (CachedSection section : CACHE.values()) {
            VertexBuffer mask = section.masks.get(type);
            if (mask == null) continue;
            hasMasks = true;
            mask.bind();
            mask.drawWithShader(worldMatrix, projection, GameRenderer.getPositionColorShader());
        }
        return hasMasks;
    }

    static void requestBoost() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        if (!mc.level.dimension().equals(DomainDimension.ID)) return;
        BlockPos playerPos = mc.player.blockPosition();
        SectionKey center = new SectionKey(playerPos.getX() >> 4, playerPos.getY() >> 4, playerPos.getZ() >> 4);
        lastCenter = center;
        // Restart from nearby sections without deleting existing masks.
        rebuildQueue(center);
        boostedScan = true;
    }

    static void tick(Minecraft mc) {
        if (mc.level == null || mc.player == null) {
            if (lastLevel != null) clearAll();
            return;
        }
        ClientLevel level = mc.level;
        if (lastLevel != level) {
            clearAll();
            lastLevel = level;
        }
        BlockPos playerPos = mc.player.blockPosition();
        SectionKey center = new SectionKey(playerPos.getX() >> 4, playerPos.getY() >> 4, playerPos.getZ() >> 4);
        if (!center.equals(lastCenter)) {
            lastCenter = center;
            updateQueue(center);
            removeDistantSections(center);
        }
        if (QUEUE.isEmpty()) {
            initialScan = false;
            boostedScan = false;
            rebuildQueue(center);
        }
        int checks = (initialScan || boostedScan) ? INITIAL_CHECKS_PER_TICK : NORMAL_CHECKS_PER_TICK;
        for (int i = 0; i < checks; i++) {
            SectionKey key = QUEUE.poll();
            if (key == null) break;
            checkSection(level, key);
        }
        if (QUEUE.isEmpty()) {
            initialScan = false;
            boostedScan = false;
        }
    }

    private static boolean shouldScanSection(SectionKey key, SectionKey playerCenter) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || !mc.level.dimension().equals(DomainDimension.ID)) return true;
        int playerX = playerCenter.x() * 16;
        int playerZ = playerCenter.z() * 16;
        int slot = (int) Math.round((double) playerX / DomainDimension.SLOT_SPACING);
        if (slot < 0 || slot >= DomainDimension.MAX_SLOTS) return true;
        int arenaX = slot * DomainDimension.SLOT_SPACING;
        int arenaY = DomainDimension.CENTER_Y;
        int arenaZ = 0;
        int safeRange = DomainDimension.OUTER_RADIUS + 32;
        if (Math.abs(playerX - arenaX) > safeRange || Math.abs(playerZ - arenaZ) > safeRange) return true;
        int minX = key.x() * 16;
        int minY = key.y() * 16;
        int minZ = key.z() * 16;
        int maxX = minX + 15;
        int maxY = minY + 15;
        int maxZ = minZ + 15;
        // Domain skies occupy the upper hemisphere, with a small floor margin.
        if (maxY < arenaY - 1) return false;
        int dx = Math.max(0, Math.max(minX - arenaX, arenaX - maxX));
        int dy = Math.max(0, Math.max(minY - arenaY, arenaY - maxY));
        int dz = Math.max(0, Math.max(minZ - arenaZ, arenaZ - maxZ));
        double radius = DomainDimension.OUTER_RADIUS + 1.0;
        return (double) dx * dx + (double) dy * dy + (double) dz * dz <= radius * radius;
    }

    private static void updateQueue(SectionKey center) {
        QUEUE.removeIf(key -> Math.abs(key.x() - center.x()) > HORIZONTAL_RANGE
                || Math.abs(key.y() - center.y()) > VERTICAL_RANGE
                || Math.abs(key.z() - center.z()) > HORIZONTAL_RANGE);
        Set<SectionKey> queued = new HashSet<>(QUEUE);
        List<SectionKey> additions = new ArrayList<>();
        for (int x = -HORIZONTAL_RANGE; x <= HORIZONTAL_RANGE; x++) {
            for (int y = -VERTICAL_RANGE; y <= VERTICAL_RANGE; y++) {
                for (int z = -HORIZONTAL_RANGE; z <= HORIZONTAL_RANGE; z++) {
                    SectionKey key = new SectionKey(center.x() + x, center.y() + y, center.z() + z);
                    if (!queued.contains(key) && !CACHE.containsKey(key) && shouldScanSection(key, center)) {
                        additions.add(key);
                    }
                }
            }
        }
        additions.sort(Comparator.comparingInt(key -> {
            int dx = key.x() - center.x();
            int dy = key.y() - center.y();
            int dz = key.z() - center.z();
            return dx * dx + dy * dy + dz * dz;
        }));
        for (int i = additions.size() - 1; i >= 0; i--) QUEUE.addFirst(additions.get(i));
    }

    private static void rebuildQueue(SectionKey center) {
        QUEUE.clear();
        List<SectionKey> keys = new ArrayList<>();
        for (int x = -HORIZONTAL_RANGE; x <= HORIZONTAL_RANGE; x++) {
            for (int y = -VERTICAL_RANGE; y <= VERTICAL_RANGE; y++) {
                for (int z = -HORIZONTAL_RANGE; z <= HORIZONTAL_RANGE; z++) {
                    SectionKey key = new SectionKey(center.x() + x, center.y() + y, center.z() + z);
                    if (shouldScanSection(key, center)) keys.add(key);
                }
            }
        }
        keys.sort(Comparator.comparingInt(key -> {
            int dx = key.x() - center.x();
            int dy = key.y() - center.y();
            int dz = key.z() - center.z();
            return dx * dx + dy * dy + dz * dz;
        }));
        QUEUE.addAll(keys);
    }

    private static void removeDistantSections(SectionKey center) {
        Iterator<Map.Entry<SectionKey, CachedSection>> it = CACHE.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<SectionKey, CachedSection> entry = it.next();
            SectionKey key = entry.getKey();
            if (Math.abs(key.x() - center.x()) > HORIZONTAL_RANGE
                    || Math.abs(key.y() - center.y()) > VERTICAL_RANGE
                    || Math.abs(key.z() - center.z()) > HORIZONTAL_RANGE) {
                entry.getValue().close();
                it.remove();
            }
        }
    }

    private static void checkSection(ClientLevel level, SectionKey key) {
        if (!level.hasChunk(key.x(), key.z())) {
            CachedSection old = CACHE.remove(key);
            if (old != null) old.close();
            return;
        }
        long signature = calculateSignature(level, key);
        CachedSection existing = CACHE.get(key);
        if (existing != null && existing.signature == signature) return;
        if (existing != null) existing.close();
        CachedSection replacement = new CachedSection(signature);
        for (SkyType type : SkyType.values()) {
            VertexBuffer buffer = buildSectionMask(level, key, type);
            if (buffer != null) replacement.masks.put(type, buffer);
        }
        CACHE.put(key, replacement);
    }

    private static boolean isSkyFaceExposed(BlockState neighbor) {
        if (neighbor.isAir()) return true;
        if (neighbor.is(ModBlocks.DOMAIN_SHORT_GRASS.get())) return true;
        if (neighbor.getFluidState().is(FluidTags.WATER)) return true;
        return false;
    }

    private static long calculateSignature(ClientLevel level, SectionKey key) {
        long hash = 1469598103934665603L;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        int baseX = key.x() << 4;
        int baseY = key.y() << 4;
        int baseZ = key.z() << 4;
        for (int x = 0; x < 16; x++) {
            for (int y = 0; y < 16; y++) {
                for (int z = 0; z < 16; z++) {
                    pos.set(baseX + x, baseY + y, baseZ + z);
                    BlockState state = level.getBlockState(pos);
                    if (!(state.getBlock() instanceof DomainSkyBlock sky)) continue;
                    long value = ((long) sky.getSkyType().ordinal() + 1L);
                    value = value * 4099L + (x << 8) + (y << 4) + z;
                    for (Direction direction : Direction.values()) {
                        if (isSkyFaceExposed(level.getBlockState(pos.relative(direction)))) {
                            value = value * 31L + direction.ordinal() + 1;
                        }
                    }
                    hash ^= value;
                    hash *= 1099511628211L;
                }
            }
        }
        return hash;
    }

    private static VertexBuffer buildSectionMask(ClientLevel level, SectionKey key, SkyType type) {
        BufferBuilder builder = Tesselator.getInstance().getBuilder();
        builder.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        int faces = 0;
        int baseX = key.x() << 4;
        int baseY = key.y() << 4;
        int baseZ = key.z() << 4;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int x = 0; x < 16; x++) {
            for (int y = 0; y < 16; y++) {
                for (int z = 0; z < 16; z++) {
                    pos.set(baseX + x, baseY + y, baseZ + z);
                    BlockState state = level.getBlockState(pos);
                    if (!(state.getBlock() instanceof DomainSkyBlock sky)) continue;
                    if (sky.getSkyType() != type) continue;
                    for (Direction direction : Direction.values()) {
                        BlockState neighbor = level.getBlockState(pos.relative(direction));
                        if (!isSkyFaceExposed(neighbor)) continue;
                        addFace(builder, pos, direction);
                        faces++;
                    }
                }
            }
        }
        var built = builder.end();
        if (faces == 0) return null;
        VertexBuffer buffer = new VertexBuffer(VertexBuffer.Usage.STATIC);
        buffer.bind();
        buffer.upload(built);
        VertexBuffer.unbind();
        return buffer;
    }

    private static void addFace(BufferBuilder builder, BlockPos pos, Direction direction) {
        float x = pos.getX();
        float y = pos.getY();
        float z = pos.getZ();
        float[][] vertices = switch (direction) {
            case UP -> new float[][]{{0,1,0},{0,1,1},{1,1,1},{1,1,0}};
            case DOWN -> new float[][]{{0,0,0},{1,0,0},{1,0,1},{0,0,1}};
            case NORTH -> new float[][]{{0,0,0},{0,1,0},{1,1,0},{1,0,0}};
            case SOUTH -> new float[][]{{1,0,1},{1,1,1},{0,1,1},{0,0,1}};
            case WEST -> new float[][]{{0,0,1},{0,1,1},{0,1,0},{0,0,0}};
            case EAST -> new float[][]{{1,0,0},{1,1,0},{1,1,1},{1,0,1}};
        };
        for (float[] v : vertices) {
            builder.vertex(x + v[0], y + v[1], z + v[2]).color(255, 255, 255, 255).endVertex();
        }
    }

    private static void clearAll() {
        for (CachedSection section : CACHE.values()) section.close();
        DomainSkyGeometry.clear();
        CACHE.clear();
        QUEUE.clear();
        lastLevel = null;
        lastCenter = null;
        initialScan = true;
        boostedScan = false;
    }
}
