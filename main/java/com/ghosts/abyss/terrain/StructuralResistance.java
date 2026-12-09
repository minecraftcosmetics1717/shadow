package com.ghosts.abyss.terrain;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.state.BlockState;

/** Read-only terrain policy. No block writes, cached states, or chunk loads.
 * The support score uses the same 2-horizontal/1-vertical weights as JC slashes.
 * Callers choose how much resistance their particular attack can overcome. */
public final class StructuralResistance {
    private static final Direction[] NEIGHBORS = Direction.values();
    private StructuralResistance() {}

    public static int support(ServerLevel level, BlockPos pos, BlockPos.MutableBlockPos probe) {
        int score = 0;
        for (Direction face : NEIGHBORS) {
            probe.set(pos.getX() + face.getStepX(), pos.getY() + face.getStepY(), pos.getZ() + face.getStepZ());
            if (level.isOutsideBuildHeight(probe.getY())) continue;
            boolean closed;
            if (level.getChunkSource().getChunkNow(probe.getX() >> 4, probe.getZ() >> 4) == null) {
                closed = true; // unknown neighbors are conservatively solid
            } else {
                BlockState neighbor = level.getBlockState(probe);
                closed = neighbor.canOcclude() || neighbor.getFluidState().isSource();
            }
            if (closed) score += face.getAxis() == Direction.Axis.Y ? 1 : 2;
        }
        return score;
    }

    public static double materialHardness(ServerLevel level, BlockPos pos, BlockState state) {
        double hardness = state.getDestroySpeed(level, pos);
        if (state.is(BlockTags.LOGS) || state.is(BlockTags.PLANKS)) hardness *= .5D;
        return hardness;
    }

    /** Enclosed or unbreakable material is never a valid surface. Even soft
     * blocks gain resistance when backed by a large solid structure. */
    public static double effective(double hardness, int support) {
        if (!Double.isFinite(hardness) || hardness < 0D || support >= 10) return Double.POSITIVE_INFINITY;
        int score = Math.max(0, support);
        return Math.max(.25D, hardness) * (1D + .16D * score) + .35D * score;
    }
}
