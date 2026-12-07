package com.ghosts.abyss.optimization.slash;

import com.mojang.logging.LogUtils;
import net.mcreator.jujutsucraft.entity.ProjectileSlashEntity;
import net.mcreator.jujutsucraft.procedures.BlockDestroyAllDirectionProcedure;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.LevelAccessor;
import org.slf4j.Logger;

/** Retains JC's movement loop and all useful destruction passes. Memoizes only
 * a consecutive identical, silent, no-write pass within one native AI invocation. */
public final class SlashDestructionPasses {
    private static final Logger LOGGER = LogUtils.getLogger();
    // Temporary diagnostics. Disable after comparing fully charged normal and world slashes.
    public static final boolean PROFILE = true;
    public static final boolean SKIP_REDUNDANT_WCS_PASSES = true;
    private static final ThreadLocal<Frame> CURRENT = new ThreadLocal<>();

    private SlashDestructionPasses() {}

    public static void begin(LevelAccessor world, Entity entity) {
        if (!(world instanceof ServerLevel level) || !level.getServer().isSameThread()
                || !(entity instanceof ProjectileSlashEntity slash)) return;
        boolean worldCut = slash.getEntityData().get(ProjectileSlashEntity.DATA_mode) == 1;
        double charge = entity.getPersistentData().getDouble("cnt6");
        if (!worldCut && (!PROFILE || charge < 3D)) return;
        // Do not interfere with Abyss's protected-dimension destruction guard.
        if (SlashBlockQueries.protectedWorld(level) || SlashBlockQueries.protectedWorld(entity.level())) return;
        CURRENT.set(new Frame(CURRENT.get(), level, slash, worldCut, charge));
    }

    public static void end(LevelAccessor world, Entity entity) {
        Frame frame = CURRENT.get();
        if (frame == null || frame.entity != entity || frame.level != world) return;
        if (frame.parent == null) CURRENT.remove(); else CURRENT.set(frame.parent);
        if (PROFILE && frame.calls > 0) {
            LOGGER.info("[Abyss Slash] mode={} id={} tick={} charge={} calls={} executed={} skipped={} blockWriteAttempts={} sectionWrites={} terrainParticleCalls={} destructionMs={} aiMs={}",
                    frame.worldCut ? "WCS" : "Dismantle", entity.getId(), frame.gameTime, frame.charge,
                    frame.calls, frame.executed, frame.skipped, frame.writeAttempts, frame.sectionWrites,
                    frame.particleCalls, millis(frame.destructionNanos), millis(System.nanoTime() - frame.startNanos));
        }
    }

    /** Level#setBlock hook. Invalidate even failed/protected write attempts. */
    public static void blockWriteAttempt() {
        Frame frame = CURRENT.get();
        for (Frame f = frame; f != null; f = f.parent) {
            f.lastStable = null;
            f.revision++;
            if (f.inPass) f.writeAttempts++;
        }
    }

    /** Also catch direct section writes and neighbor-triggered writes on this thread. */
    public static void sectionWrite() {
        Frame frame = CURRENT.get();
        for (Frame f = frame; f != null; f = f.parent) {
            f.lastStable = null;
            f.revision++;
            if (f.inPass) f.sectionWrites++;
        }
    }

    public static void terrainParticles() {
        for (Frame f = CURRENT.get(); f != null; f = f.parent) {
            if (f.inPass) f.particleCalls++;
        }
    }

    /** The only replacement call site is the existing JC projectile destruction call. */
    public static void destroy(LevelAccessor world, double x, double y, double z, Entity entity) {
        Frame frame = CURRENT.get();
        if (frame == null || frame.entity != entity || frame.level != world
                || frame.gameTime != frame.level.getGameTime() || frame.inPass) {
            BlockDestroyAllDirectionProcedure.execute(world, x, y, z, entity);
            return;
        }
        long start = System.nanoTime();
        frame.calls++;
        CompoundTag data = entity.getPersistentData();
        PassKey key = eligible(frame, data, x, y, z) ? PassKey.of(frame.level, data, x, y, z) : null;
        // Same exact coordinates and native inputs, immediately preceding pass was
        // silent and did not write any blocks. No reuse between ticks or projectiles.
        if (key != null && key.equals(frame.lastStable)) {
            resetNativeFields(data);
            frame.skipped++;
            frame.destructionNanos += System.nanoTime() - start;
            return;
        }
        frame.lastStable = null;
        long revision = frame.revision;
        long particles = frame.particleCalls;
        frame.executed++;
        frame.inPass = true;
        try {
            BlockDestroyAllDirectionProcedure.execute(world, x, y, z, entity);
            // The prior empty-section patch may also have returned early: it has
            // the same cleanup and does not write blocks or emit particles.
            if (key != null && frame.revision == revision && frame.particleCalls == particles
                    && nativeFieldsReset(data)
                    && frame.level.getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING)
                    && frame.level.getGameRules().getBoolean(GameRules.RULE_DOBLOCKDROPS) == key.blockDrops()) {
                frame.lastStable = key;
            }
        } finally {
            frame.inPass = false;
            frame.destructionNanos += System.nanoTime() - start;
        }
    }

    private static boolean eligible(Frame frame, CompoundTag data, double x, double y, double z) {
        return SKIP_REDUNDANT_WCS_PASSES && frame.worldCut
                && frame.entity.getEntityData().get(ProjectileSlashEntity.DATA_mode) == 1
                && data.getBoolean("noEffect") && data.getBoolean("noParticle")
                && data.getBoolean("ExtinctionBlock")
                && Double.isFinite(x) && Double.isFinite(y) && Double.isFinite(z)
                && Double.isFinite(data.getDouble("BlockRange"))
                && Double.isFinite(data.getDouble("BlockDamage"))
                && Double.isFinite(data.getDouble("knockback"))
                && Double.isFinite(data.getDouble("effect"))
                && frame.level.getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING);
    }

    private static void resetNativeFields(CompoundTag data) {
        data.putDouble("BlockRange", 0D);
        data.putDouble("BlockDamage", 0D);
        data.putDouble("effect", 0D);
        data.putBoolean("noParticle", false);
        data.putBoolean("noEffect", false);
        data.putBoolean("ExtinctionBlock", false);
    }

    private static boolean nativeFieldsReset(CompoundTag data) {
        return data.getDouble("BlockRange") == 0D && data.getDouble("BlockDamage") == 0D
                && data.getDouble("effect") == 0D && !data.getBoolean("noParticle")
                && !data.getBoolean("noEffect") && !data.getBoolean("ExtinctionBlock");
    }

    private static double millis(long nanos) { return Math.round(nanos / 1000D) / 1000D; }

    private record PassKey(double x, double y, double z, double range, double damage,
                           double knockback, double effect, boolean blockDrops) {
        static PassKey of(ServerLevel level, CompoundTag data, double x, double y, double z) {
            return new PassKey(x, y, z, data.getDouble("BlockRange"), data.getDouble("BlockDamage"),
                    data.getDouble("knockback"), data.getDouble("effect"),
                    level.getGameRules().getBoolean(GameRules.RULE_DOBLOCKDROPS));
        }
    }

    private static final class Frame {
        final Frame parent;
        final ServerLevel level;
        final ProjectileSlashEntity entity;
        final boolean worldCut;
        final double charge;
        final long gameTime, startNanos;
        PassKey lastStable;
        boolean inPass;
        long revision, calls, executed, skipped, writeAttempts, sectionWrites, particleCalls, destructionNanos;
        Frame(Frame parent, ServerLevel level, ProjectileSlashEntity entity, boolean worldCut, double charge) {
            this.parent = parent; this.level = level; this.entity = entity; this.worldCut = worldCut;
            this.charge = charge; this.gameTime = level.getGameTime(); this.startNanos = System.nanoTime();
        }
    }
}
