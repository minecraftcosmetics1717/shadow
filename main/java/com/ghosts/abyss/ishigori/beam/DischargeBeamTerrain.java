package com.ghosts.abyss.ishigori.beam;

import com.ghosts.abyss.domain.core.DomainDimension;
import com.ghosts.abyss.quest.QuestDimension;
import com.ghosts.abyss.terrain.StructuralResistance;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.registries.ForgeRegistries;

/** Charge-scaled terrain contact, with a circular body and live neighbor exposure. */
final class DischargeBeamTerrain {
    private static final TagKey<Block> JC_BARRIER = TagKey.create(Registries.BLOCK,
            new ResourceLocation("jujutsucraft", "barrier"));
    private static final double MIN_POWER = 2.5D, MAX_POWER = 10D;
    private static final double MIN_BUDGET = 5D, MAX_BUDGET = 240D;
    private static final int MIN_WRITES = 4, MAX_WRITES = 12;
    private static final double MUZZLE = .55D;
    private DischargeBeamTerrain() {}

    /** One budget per beam lifetime, not per tick or aim change. */
    static double initialBudget(float charge) {
        double fraction = fraction(charge);
        return MIN_BUDGET + (MAX_BUDGET - MIN_BUDGET) * fraction * fraction;
    }

    private static double fraction(float charge) {
        return Float.isFinite(charge) ? Math.max(0D, Math.min(1D, charge)) : 0D;
    }

    static double cut(ServerLevel level, ServerPlayer owner, Vec3 origin, Vec3 direction,
                    double length, float radius, float charge, double remainingBudget) {
        if (!Double.isFinite(remainingBudget) || remainingBudget < 1D
                || !level.getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING)
                || level.dimension().equals(DomainDimension.ID) || QuestDimension.isQuestWorld(level)
                || direction.lengthSqr() < .5D || !Double.isFinite(length) || length <= 0D
                || !Float.isFinite(radius) || radius <= 0F) return remainingBudget;
        direction = direction.normalize();
        length = Math.min(length, 48.55D);
        radius = Math.min(radius, 1.5F);
        double fraction = fraction(charge);
        double power = MIN_POWER + (MAX_POWER - MIN_POWER) * fraction;
        int passes = fraction >= .75D ? 2 : 1;
        int writeLimit = (int)Math.round(MIN_WRITES + (MAX_WRITES - MIN_WRITES) * fraction);
        Vec3 end = origin.add(direction.scale(length));
        Cut cut = new Cut(level, owner, origin, direction, radius, power, remainingBudget, writeLimit);

        // Resolve the leading solid block first. If the face is too strong,
        // do not clear its surrounding support blocks to circumvent that resistance.
        boolean resisted = false;
        for (int i = 0; i < passes && cut.canWrite(); i++) {
            BlockHitResult front = trace(level, owner, origin, end);
            if (front.getType() == HitResult.Type.MISS) break;
            double distance = Math.max(0D, Math.min(length, front.getLocation().subtract(origin).dot(direction)));
            if (!cut.tryBreak(front.getBlockPos())) {
                resisted = true;
                break;
            }
            double start = Math.max(Math.min(MUZZLE, distance), distance - 1D);
            cut.sweep(start, distance, true);
        }
        // Catch exposed contacts beside the visible beam. Do not remove the next
        // center block, or undermine a resistant face in the side-only sweep.
        if (cut.canWrite()) {
            BlockHitResult front = trace(level, owner, origin, end);
            double visible = front.getType() == HitResult.Type.MISS ? length
                    : Math.max(0D, Math.min(length, front.getLocation().subtract(origin).dot(direction)));
            cut.blockedCenter = front.getType() == HitResult.Type.BLOCK ? front.getBlockPos() : null;
            if (cut.blockedCenter != null) {
                // Also respect the next face if a tick ended at the pass limit.
                // One full voxel's axial extent keeps this sweep off its support ring.
                if (resisted || !cut.canBreak(cut.blockedCenter)) {
                    cut.protectSupport = true;
                    visible = Math.max(0D, visible - 2D * cut.axialHalf - .001D);
                } else visible = Math.max(0D, visible - .001D);
            }
            if (visible > MUZZLE) cut.sweep(MUZZLE, visible, false);
        }
        return cut.budget;
    }

    /** Shared per-stream budget, with a controller-wide write allowance. */
    record SegmentResult(double budget, int writes, BlockHitResult contact) {}

    static SegmentResult cutSegment(ServerLevel level, ServerPlayer owner, Vec3 from, Vec3 to,
                                    float radius, float charge, double budget, int allowance) {
        Vec3 delta = to.subtract(from);
        double length = delta.length();
        BlockHitResult hit = trace(level, owner, from, to);
        if (length < 1E-6 || allowance <= 0 || budget < 1D || !terrainAllowed(level))
            return new SegmentResult(budget, 0, hit);
        Vec3 dir = delta.scale(1D / length);
        Cut cut = new Cut(level, owner, from, dir, radius,
                MIN_POWER + (MAX_POWER - MIN_POWER) * fraction(charge), budget, allowance);
        // A stream moves only through a clear segment. Never skip a solid contact.
        for (int pass = 0; pass < 2 && cut.canWrite() && hit.getType() == HitResult.Type.BLOCK; pass++) {
            if (!cut.tryBreak(hit.getBlockPos())) break;
            hit = trace(level, owner, from, to);
        }
        double visible = hit.getType() == HitResult.Type.MISS ? length
                : Math.max(0D, hit.getLocation().subtract(from).dot(dir));
        if (hit.getType() == HitResult.Type.BLOCK) {
            cut.blockedCenter = hit.getBlockPos();
            cut.protectSupport = true;
            visible = Math.max(0D, visible - 2D * cut.axialHalf - .001D);
        }
        if (visible > .001D && cut.canWrite()) cut.sweep(0D, visible, false);
        return new SegmentResult(cut.budget, allowance - cut.writesLeft, trace(level, owner, from, to));
    }

    static boolean terrainAllowed(ServerLevel level) {
        return level.getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING)
                && !level.dimension().equals(DomainDimension.ID) && !QuestDimension.isQuestWorld(level);
    }

    /** Finite, nearest-first destruction work for one Multiple Granite Blast impact.
     * Candidate blocks are collected once; later ticks resume rather than rescan.
     * Flight and ordinary Granite Blast keep their existing power and budgets. */
    static final class ImpactWork {
        private static final int MAX_CHECKS_PER_TICK = 96;
        private final Vec3 center, direction;
        private final float radius;
        private final double power;
        private final java.util.List<BlockPos> candidates = new java.util.ArrayList<>();
        private double budget;
        private int next;

        ImpactWork(ServerLevel level, Vec3 center, Vec3 direction, float radius, float charge) {
            this.center = center;
            this.direction = direction;
            this.radius = radius;
            double f = fraction(charge);
            // A separate blast reserve lets a stopped stream actually crater its impact.
            this.budget = 24D + 36D * f * f;
            this.power = 7.5D + 4.5D * f;
            if (!terrainAllowed(level)) return;
            int r = (int)Math.ceil(radius + 1D);
            BlockPos base = BlockPos.containing(center);
            for (int x = -r; x <= r; x++) for (int y = -r; y <= r; y++) for (int z = -r; z <= r; z++) {
                BlockPos pos = base.offset(x, y, z);
                if (Vec3.atCenterOf(pos).distanceToSqr(center) > radius * radius) continue;
                if (!level.isInWorldBounds(pos) || !level.hasChunkAt(pos)) continue;
                if (level.getBlockState(pos).isAir()) continue;
                candidates.add(pos);
            }
            candidates.sort(java.util.Comparator.comparingDouble(pos -> Vec3.atCenterOf(pos).distanceToSqr(center)));
        }

        int tick(ServerLevel level, ServerPlayer owner, int allowance) {
            if (!terrainAllowed(level) || allowance <= 0 || budget < 1D || next >= candidates.size()) return 0;
            Cut cut = new Cut(level, owner, center, direction, radius, power, budget, allowance);
            int checked = 0;
            while (cut.canWrite() && next < candidates.size() && checked++ < MAX_CHECKS_PER_TICK) {
                BlockPos pos = candidates.get(next++);
                if (!cut.canBreak(pos)) continue;
                Vec3 target = Vec3.atCenterOf(pos);
                if (!MultipleDischargeEntity.loaded(level, center, target)) continue;
                BlockHitResult contact = trace(level, owner, center, target);
                // The struck face may break if the blast can overcome it. Other solid
                // blocks still shield the blocks behind them until actually removed.
                if (contact.getType() == HitResult.Type.BLOCK && !contact.getBlockPos().equals(pos)) continue;
                cut.tryBreak(pos);
            }
            budget = cut.budget;
            return allowance - cut.writesLeft;
        }
    }

    private static BlockHitResult trace(ServerLevel level, ServerPlayer owner, Vec3 from, Vec3 to) {
        return level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, owner));
    }

    private static final class Cut {
        final ServerLevel level;
        final ServerPlayer owner;
        final Vec3 origin, direction;
        final double radius, power, axialHalf;
        final LongOpenHashSet visited = new LongOpenHashSet();
        final BlockPos.MutableBlockPos neighbor = new BlockPos.MutableBlockPos();
        double budget;
        int writesLeft;
        BlockPos blockedCenter;
        boolean protectSupport;

        Cut(ServerLevel level, ServerPlayer owner, Vec3 origin, Vec3 direction, double radius, double power, double budget, int writeLimit) {
            this.level = level; this.owner = owner; this.origin = origin; this.direction = direction;
            this.radius = radius; this.power = power; this.budget = budget; this.writesLeft = writeLimit;
            axialHalf = .5D * (Math.abs(direction.x) + Math.abs(direction.y) + Math.abs(direction.z));
        }

        void sweep(double from, double to, boolean impact) {
            if (!canWrite() || to < from) return;
            visited.clear(); // previously enclosed blocks can become exposed on the next pass
            int steps = Math.max(1, (int)Math.ceil(to - from));
            double padding = radius + .5D;
            // Iterate local neighborhoods along the ray, not the large diagonal AABB
            // of the entire 48-block beam. Deduplicate blocks within each sweep.
            for (int i = 0; i <= steps && canWrite(); i++) {
                double t = from + (to - from) * i / steps;
                Vec3 sample = origin.add(direction.scale(t));
                int minX = (int)Math.floor(sample.x - padding), maxX = (int)Math.floor(sample.x + padding);
                int minY = (int)Math.floor(sample.y - padding), maxY = (int)Math.floor(sample.y + padding);
                int minZ = (int)Math.floor(sample.z - padding), maxZ = (int)Math.floor(sample.z + padding);
                for (int x = minX; x <= maxX && canWrite(); x++) {
                    for (int y = minY; y <= maxY && canWrite(); y++) {
                        for (int z = minZ; z <= maxZ && canWrite(); z++) {
                            if (!visited.add(BlockPos.asLong(x, y, z))) continue;
                            BlockPos pos = new BlockPos(x, y, z);
                            if (pos.equals(blockedCenter)) continue;
                            if (protectSupport && blockedCenter != null
                                    && Math.abs(x - blockedCenter.getX()) + Math.abs(y - blockedCenter.getY())
                                    + Math.abs(z - blockedCenter.getZ()) == 1) continue;
                            double projection = (x + .5D - origin.x) * direction.x
                                    + (y + .5D - origin.y) * direction.y + (z + .5D - origin.z) * direction.z;
                            // Flat axial bounds: don't use a spherical cap to cut
                            // an extra layer behind the impact or behind the caster.
                            if (projection + axialHalf <= from + 1E-7D && to > from) continue;
                            if (projection - axialHalf > to + 1E-7D) continue;
                            if (!level.isInWorldBounds(pos) || !level.hasChunkAt(pos)) continue;
                            BlockState state = level.getBlockState(pos);
                            if (!eligible(pos, state)) continue;
                            if (!intersects(x, y, z, from, to)) continue;
                            // A radial contact must be reachable from the visible axis;
                            // a protected side wall must not let the beam cut behind it.
                            double along = Math.max(from, Math.min(to, projection));
                            Vec3 axis = origin.add(direction.scale(along));
                            // Pull the ray start just in front of the hit face to avoid
                            // starting inside the surviving center block at the endpoint.
                            if (impact || along >= to - 1E-7D) axis = axis.subtract(direction.scale(.001D));
                            Vec3 center = Vec3.atCenterOf(pos);
                            BlockHitResult hit = trace(level, owner, axis, center);
                            if (hit.getType() == HitResult.Type.BLOCK && !hit.getBlockPos().equals(pos)) continue;
                            tryBreak(pos);
                        }
                    }
                }
            }
        }

        // Minimum distance from the actual beam segment to the voxel AABB.
        // The distance function is convex; its derivative is monotonic. This
        // includes corner contacts without treating the entire bounding cube as hit.
        boolean intersects(int x, int y, int z, double from, double to) {
            double lo = from, hi = to;
            for (int i = 0; i < 18; i++) {
                double mid = (lo + hi) * .5D;
                double dx = outside(origin.x + direction.x * mid, x);
                double dy = outside(origin.y + direction.y * mid, y);
                double dz = outside(origin.z + direction.z * mid, z);
                if (dx * direction.x + dy * direction.y + dz * direction.z < 0D) lo = mid;
                else hi = mid;
            }
            double t = (lo + hi) * .5D;
            double dx = outside(origin.x + direction.x * t, x);
            double dy = outside(origin.y + direction.y * t, y);
            double dz = outside(origin.z + direction.z * t, z);
            return dx * dx + dy * dy + dz * dz < radius * radius;
        }

        static double outside(double coord, int min) {
            return coord < min ? coord - min : coord > min + 1D ? coord - min - 1D : 0D;
        }

        boolean eligible(BlockPos pos, BlockState state) {
            if (state.isAir() || state.hasBlockEntity() || state.is(JC_BARRIER)
                    || state.getBlock() instanceof LiquidBlock) return false;
            ResourceLocation id = ForgeRegistries.BLOCKS.getKey(state.getBlock());
            if (id != null && id.getNamespace().equals("abyss") && id.getPath().startsWith("domain_")) return false;
            double hardness = StructuralResistance.materialHardness(level, pos, state);
            return Double.isFinite(hardness) && hardness >= 0D && hardness <= power;
        }

        boolean canWrite() { return writesLeft > 0 && budget >= 1D; }

        double resistance(BlockPos pos, BlockState state) {
            if (!eligible(pos, state)) return Double.POSITIVE_INFINITY;
            int support = StructuralResistance.support(level, pos, neighbor);
            return StructuralResistance.effective(StructuralResistance.materialHardness(level, pos, state), support);
        }

        boolean canBreak(BlockPos pos) {
            if (!canWrite() || !level.isInWorldBounds(pos) || !level.hasChunkAt(pos) || !level.mayInteract(owner, pos)) return false;
            double effective = resistance(pos, level.getBlockState(pos));
            return effective <= power && 1D + effective <= budget;
        }

        boolean tryBreak(BlockPos pos) {
            if (!canWrite() || !level.isInWorldBounds(pos) || !level.hasChunkAt(pos) || !level.mayInteract(owner, pos)) return false;
            BlockState state = level.getBlockState(pos);
            double effective = resistance(pos, state);
            double cost = 1D + effective;
            if (effective > power || cost > budget) return false;
            if (MinecraftForge.EVENT_BUS.post(new BlockEvent.BreakEvent(level, pos, state, owner))) return false;
            if (level.getBlockState(pos) != state) return false;
            if (!level.destroyBlock(pos, false, owner)) return false;
            budget = Math.max(0D, budget - cost);
            writesLeft--;
            return true;
        }
    }
}
