package com.ghosts.abyss.technique.shrine.slash;

import it.unimi.dsi.fastutil.longs.Long2DoubleLinkedOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;

/** One native destruction sphere, in original x/y/z traversal order.
 * Geometry only: no block state or chunk availability is cached here.
 * Reusable for identical consecutive calls, even when blocks change. */
final class SlashCutVolume {
    final Long2DoubleLinkedOpenHashMap blocks = new Long2DoubleLinkedOpenHashMap();

    static SlashCutVolume collect(ServerLevel level, double x, double y, double z, double range) {
        SlashCutVolume volume = new SlashCutVolume();
        int side = (int)Math.round(range >= 1D ? range * 2D : 1D);
        double half = side * .5D;
        double radius2 = Math.max(half * half, 1D);
        int x0 = (int)Math.round(x - half), y0 = (int)Math.round(y - half), z0 = (int)Math.round(z - half);
        int minY = Math.max(y0, level.getMinBuildHeight());
        int maxY = Math.min(y0 + side, level.getMaxBuildHeight());
        for (int bx = x0; bx < x0 + side; bx++) {
            double dx = bx - x, dx2 = dx * dx;
            if (dx2 > radius2) continue;
            for (int by = minY; by < maxY; by++) {
                double dy = by - y, dxy = dx2 + dy * dy;
                if (dxy > radius2) continue;
                for (int bz = z0; bz < z0 + side; bz++) {
                    double dz = bz - z, d2 = dxy + dz * dz;
                    if (d2 <= radius2) volume.blocks.put(BlockPos.asLong(bx, by, bz), Math.sqrt(d2));
                }
            }
        }
        return volume;
    }
}
