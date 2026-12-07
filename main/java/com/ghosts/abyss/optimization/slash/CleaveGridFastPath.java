package com.ghosts.abyss.optimization.slash;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/** JC-S Cleave, with the same visit order and exact cutting planes but fewer queries. */
public final class CleaveGridFastPath {
    private static final int HR = 49, VR = 50;
    private static final double[] H_NORM = new double[HR * 2 + 1];
    private static final double[] V_NORM = new double[VR];
    private static final boolean[] H_PLANE = new boolean[HR * 2 + 1];
    private static final boolean[] V_PLANE = new boolean[VR];

    static {
        for (int n = -HR; n <= HR; n++) {
            H_NORM[n + HR] = (double)(n * n) / (double)(HR * HR);
            H_PLANE[n + HR] = Math.floorMod(n + 2, 4) == 0;
        }
        for (int n = 0; n < VR; n++) {
            V_NORM[n] = (double)(n * n) / (double)(VR * VR);
            V_PLANE[n] = Math.floorMod(n + 2, 4) == 0;
        }
    }

    private CleaveGridFastPath() {}

    public static boolean execute(ServerLevel level, Entity entity) {
        long tick = entity.getPersistentData().getLong("cnt1");
        double x = entity.getPersistentData().getDouble("x_pos");
        double y = entity.getPersistentData().getDouble("y_pos");
        double z = entity.getPersistentData().getDouble("z_pos");
        if (!Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z)
                || Math.abs(x) > 30_000_000 || Math.abs(z) > 30_000_000 || Math.abs(y) > 30_000_000) return false;
        // JC-S processes the last band for cnt1=25, then the first and middle bands.
        int yStart = tick == 26L ? 0 : tick == 27L ? 17 : 34;
        int yEnd = tick == 26L ? 16 : tick == 27L ? 33 : VR - 1;
        BlockState air = Blocks.AIR.defaultBlockState();
        SlashBlockQueries.AirProbe probe = new SlashBlockQueries.AirProbe(level);
        BlockPos.MutableBlockPos query = new BlockPos.MutableBlockPos();
        for (int i = yStart; i <= yEnd; i++) {
            int by = (int)(y + i); // Native Java truncation, not floor.
            if (level.isOutsideBuildHeight(by)) continue;
            double iNorm = V_NORM[i];
            boolean yPlane = V_PLANE[i];
            for (int xi = -HR; xi <= HR; xi++) {
                double xiNorm = H_NORM[xi + HR];
                if (xiNorm + iNorm > 1D) continue;
                int bx = (int)(x + xi);
                boolean allZ = yPlane || H_PLANE[xi + HR];
                // If neither X nor Y is on a cutting plane, visit only native Z planes.
                // The first integer >= -49 with floorMod(z+2,4)==0 is -46.
                for (int zi = allZ ? -HR : -46; zi <= HR; zi += allZ ? 1 : 4) {
                    if (xiNorm + iNorm + H_NORM[zi + HR] > 1D) continue;
                    int bz = (int)(z + zi);
                    if (probe.knownAir(bx, by, bz)) continue;
                    BlockState state = level.getBlockState(query.set(bx, by, bz));
                    if (state.isAir()) continue;
                    BlockPos pos = query.immutable();
                    if (state.getCollisionShape(level, pos).isEmpty()) continue;
                    float hardness = state.getDestroySpeed(level, pos);
                    if (hardness < 0F || hardness >= 100F) continue;
                    if (Math.random() < 5.0E-4D) {
                        level.playSound((Player)null, pos, state.getSoundType().getBreakSound(), SoundSource.BLOCKS, 10F, 1F);
                    }
                    // Keep flags and route through Level.setBlock, including Abyss's existing block guards.
                    level.setBlock(pos, air, 2);
                }
            }
        }
        return true;
    }
}
