package com.ghosts.abyss.technique.shrine.slash;

import com.ghosts.abyss.optimization.slash.SlashBlockQueries;
import com.mojang.logging.LogUtils;
import it.unimi.dsi.fastutil.longs.LongIterator;
import net.mcreator.jujutsucraft.procedures.BlockDestroyAllDirectionProcedure;
import net.mcreator.jujutsucraft.procedures.ParticleGeneratorProcedure;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.registries.ForgeRegistries;
import org.slf4j.Logger;

/** Synchronous terrain-only engine. JC/JC-S still own movement, lifetime, entity damage and animation.
 * Execute one terrain pass per native call, in native center and pass order.
 * Reuse geometry only; never cache block states or queue future destruction. */
public final class SlashTerrainEngine {
    private static final Logger LOGGER = LogUtils.getLogger();
    public static final boolean PROFILE = true;
    // A level-wide budget for custom slash terrain particles, shared by combo/waffle projectiles.
    public static final int TERRAIN_PARTICLES_PER_LEVEL_TICK = 128;
    private static final ThreadLocal<Frame> CURRENT = new ThreadLocal<>();
    private static final java.util.Map<ServerLevel, Budget> BUDGETS = new java.util.WeakHashMap<>();

    private SlashTerrainEngine() {}

    public static void begin(LevelAccessor world, Entity entity) {
        if (!(world instanceof ServerLevel level) || !level.getServer().isSameThread() || !SlashBlockQueries.isSlash(entity)) return;
        CURRENT.set(new Frame(CURRENT.get(), level, entity));
    }

    public static void end(LevelAccessor world, Entity entity) {
        Frame f = CURRENT.get();
        if (f == null || f.entity != entity || f.level != world) return;
        if (f.parent == null) CURRENT.remove(); else CURRENT.set(f.parent);
        if (PROFILE && f.calls > 0 && (f.writes > 0 || f.nanos >= 1_000_000L)) LOGGER.info("[Abyss Slash Engine] mode={} id={} tick={} nativeCalls={} sweeps={} candidates={} checks={} writes={} particles={} terrainMs={} aiMs={}",
                f.world ? "WCS" : "Dismantle", entity.getId(), f.level.getGameTime(), f.calls, f.sweeps,
                f.candidates, f.checks, f.writes, f.particles, ms(f.nanos), ms(System.nanoTime() - f.start));
    }

    public static void destroy(LevelAccessor world, double x, double y, double z, Entity entity) {
        Frame f = CURRENT.get();
        if (f == null || f.entity != entity || f.level != world) {
            BlockDestroyAllDirectionProcedure.execute(world, x, y, z, entity);
            return;
        }
        f.calls++;
        CompoundTag data = entity.getPersistentData();
        if (SlashBlockQueries.protectedWorld(f.level) || SlashBlockQueries.protectedWorld(entity.level())) return;
        try {
            if (!active(f) || !f.level.getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING)) return;
            double range = data.getDouble("BlockRange"), damage = data.getDouble("BlockDamage");
            // A stopped or deleted projectile cannot leave queued terrain writes behind.
            if (!Double.isFinite(range) || range < 1D || range > 32D || !Double.isFinite(damage)
                    || !Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z)
                    || Math.abs(x) > 30_000_000D || Math.abs(y) > 30_000_000D || Math.abs(z) > 30_000_000D) return;
            long start = System.nanoTime();
            try {
                // Preserve JC's actual center/pass order. Skip only a demonstrably empty cube.
                if (SlashBlockQueries.destructionCubeIsAir(f.level, x, y, z, range)) return;
                f.sweeps++;
                SlashCutVolume volume = f.volume;
                if (volume == null || f.centerX != x || f.centerY != y || f.centerZ != z || f.range != range) {
                    volume = SlashCutVolume.collect(f.level, x, y, z, range);
                    f.volume = volume;
                    f.centerX = x; f.centerY = y; f.centerZ = z; f.range = range;
                }
                f.candidates += volume.blocks.size();
                process(f, volume, damage, data.getDouble("knockback"), !data.getBoolean("noEffect"));
            } finally { f.nanos += System.nanoTime() - start; }
        } finally {
            // Same scratch fields JC normally clears on the server-side return.
            data.putDouble("BlockRange", 0D);
            data.putDouble("BlockDamage", 0D);
            data.putDouble("effect", 0D);
            data.putBoolean("noParticle", false);
            data.putBoolean("noEffect", false);
            data.putBoolean("ExtinctionBlock", false);
        }
    }

    private static boolean active(Frame f) {
        return f.entity.isAlive() && !f.entity.isRemoved() && f.entity.level() == f.level
                && (f.world || (!f.stoppedAtStart && !f.entity.getPersistentData().getBoolean("Stop")));
    }

    private static void process(Frame f, SlashCutVolume volume, double damage, double knockback, boolean sound) {
        if (volume.blocks.isEmpty() || !active(f)) return;
        ServerLevel level = f.level;
        boolean water = SlashTerrainRules.removesWater(f.entity);
        boolean barrierAllowed = SlashTerrainRules.mayCutBarrier(level, f.entity);
        // Iterate in the native x/y/z order, reading each candidate's live state.
        // No neighbor requeue: JC's next actual pass decides whether to revisit it.
        SlashBlockQueries.AirProbe air = new SlashBlockQueries.AirProbe(level);
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos(), neighbor = new BlockPos.MutableBlockPos();
        boolean rock = false, wood = false, glass = false, splash = false;
        // JC suppresses drops while writing blocks. Do so once per native pass, and restore in finally.
        GameRules.BooleanValue drops = level.getGameRules().getRule(GameRules.RULE_DOBLOCKDROPS);
        boolean hadDrops = drops.get();
        boolean dropsSuppressed = false;
        try {
            for (LongIterator it = volume.blocks.keySet().iterator(); it.hasNext() && active(f);) {
                long packed = it.nextLong();
                pos.set(BlockPos.getX(packed), BlockPos.getY(packed), BlockPos.getZ(packed));
                if (level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4) == null) continue;
                if (air.knownAir(pos.getX(), pos.getY(), pos.getZ())) continue;
                f.checks++;
                BlockState state = level.getBlockState(pos);
                if (!SlashTerrainRules.eligible(level, pos, state, water, barrierAllowed, damage)) continue;
                boolean vegetation = SlashTerrainRules.isVegetation(state);
                // Preserve native exposure for all candidates, including vegetation.
                if (SlashTerrainRules.exposure(level, pos, state, neighbor) >= 8) continue;
                if (!active(f)) break;
                boolean barrier = state.is(SlashTerrainRules.BARRIER);
                boolean isWater = state.getFluidState().is(net.minecraft.tags.FluidTags.WATER);
                boolean changed;
                if (barrier) {
                    Block hole = ForgeRegistries.BLOCKS.getValue(SlashTerrainRules.HOLE_ID);
                    if (hole == null || hole == Blocks.AIR) continue;
                    BlockEntity old = level.getBlockEntity(pos);
                    String oldBlock = old == null ? "" : old.getPersistentData().getString("old_block");
                    if (hadDrops && !dropsSuppressed) { drops.set(false, level.getServer()); dropsSuppressed = true; }
                    changed = level.setBlock(pos, hole.defaultBlockState(), Block.UPDATE_ALL);
                    if (changed) {
                        BlockEntity be = level.getBlockEntity(pos);
                        if (be != null) {
                            be.getPersistentData().putString("old_block", oldBlock);
                            be.getPersistentData().putString("old_barrier", String.valueOf(state).replace("}", "").replace("Block{", ""));
                            be.getPersistentData().putDouble("delay_time", volume.blocks.get(packed));
                            be.setChanged();
                        }
                    }
                } else {
                    BlockState replacement = SlashTerrainRules.replacement(state, water);
                    if (state == replacement) continue;
                    if (hadDrops && !dropsSuppressed) { drops.set(false, level.getServer()); dropsSuppressed = true; }
                    changed = level.setBlock(pos, replacement, Block.UPDATE_ALL);
                }
                if (!changed) continue;
                f.writes++;
                // Only cosmetic debris is limited. Writes, motion, damage and lifetime are not budgeted.
                if (!vegetation) {
                    if (water && isWater) {
                        splash = true; particle(f, pos, 4, "jujutsucraft:particle_water", knockback);
                    } else if (state.is(SlashTerrainRules.PICKAXE)) {
                        rock = true; particle(f, pos, 1, "jujutsucraft:particle_big_smoke", knockback * .2D);
                    } else if (state.is(SlashTerrainRules.AXE)) wood = true;
                    else if (barrier || state.is(SlashTerrainRules.GLASS)) {
                        glass = true; particle(f, pos, 4, "jujutsucraft:particle_broken_glass_small", knockback);
                    }
                }
            }
        } finally { if (dropsSuppressed) drops.set(true, level.getServer()); }
        if (sound && f.entity.isAlive()) {
            if (rock) play(f, "jujutsucraft:stone_crash");
            if (wood) play(f, "minecraft:entity.zombie.break_wooden_door");
            if (glass) play(f, "jujutsucraft:glass_crash");
            if (splash) play(f, "jujutsucraft:water_splash");
        }
    }

    private static void particle(Frame f, BlockPos pos, int count, String id, double speed) {
        if (!active(f)) return;
        Budget budget = BUDGETS.computeIfAbsent(f.level, unused -> new Budget());
        long tick = f.level.getGameTime();
        if (budget.tick != tick) { budget.tick = tick; budget.used = 0; }
        int allowed = Math.min(count, TERRAIN_PARTICLES_PER_LEVEL_TICK - budget.used);
        if (allowed <= 0) return;
        budget.used += allowed; f.particles += allowed;
        double x = pos.getX() + .5, y = pos.getY() + .5, z = pos.getZ() + .5;
        double velocity = (Double.isFinite(speed) ? Math.abs(speed) : 0D) * (.15 + f.level.random.nextDouble() * .35);
        ParticleGeneratorProcedure.execute(f.level, 1D, allowed, 10D, velocity,
                x, x + f.entity.getLookAngle().x, y, y + .25, z, z + f.entity.getLookAngle().z, id);
    }

    private static void play(Frame f, String id) {
        var event = ForgeRegistries.SOUND_EVENTS.getValue(new ResourceLocation(id));
        if (event != null) f.level.playSound(null, f.entity.blockPosition(), event, SoundSource.NEUTRAL, 1F, .9F + f.level.random.nextFloat() * .2F);
    }

    private static double ms(long nanos) { return Math.round(nanos / 1000D) / 1000D; }
    private static final class Budget { long tick = Long.MIN_VALUE; int used; }
    private static final class Frame {
        final Frame parent; final ServerLevel level; final Entity entity;
        final boolean world, stoppedAtStart; final long start = System.nanoTime();
        long calls, sweeps, candidates, checks, writes, particles, nanos;
        SlashCutVolume volume;
        double centerX, centerY, centerZ, range;
        Frame(Frame parent, ServerLevel level, Entity entity) {
            this.parent = parent; this.level = level; this.entity = entity;
            this.world = SlashTerrainRules.worldSlash(entity);
            this.stoppedAtStart = entity.getPersistentData().getBoolean("Stop");
        }
    }
}
