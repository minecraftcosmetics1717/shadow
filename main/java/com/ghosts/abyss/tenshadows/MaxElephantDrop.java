package com.ghosts.abyss.tenshadows;

import net.mcreator.jujutsucraft.entity.MaxElephantEntity;
import net.mcreator.jujutsucraft.init.JujutsucraftModEntities;
import net.mcreator.jujutsucraft.init.JujutsucraftModMobEffects;
import net.mcreator.jujutsucraft.procedures.SummonMaxElephantProcedure;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Change only the spawn point of an accepted Max Elephant summon. Native JC owns
 * summoning, ownership, CE, recall, taming state, fall impact and normal AI. */
public final class MaxElephantDrop {
    public static final double RANGE = 32D;
    public static final int HEIGHT = 8;
    private static final int MIN_HEIGHT = 3;
    private static final String TARGET = "abyss_elephant_drop_target";
    private static final String UNTIL = "abyss_elephant_drop_until";

    private MaxElephantDrop() {}

    public static void clear(ServerPlayer player) {
        player.getPersistentData().remove(TARGET);
    }

    /** Server-only crosshair target and clearance check before JC charges CE. */
    public static boolean prepare(ServerPlayer player) {
        clear(player);
        BlockPos pos = findSpawn(player);
        if (pos == null) return false;
        player.getPersistentData().putLong(TARGET, pos.asLong());
        return true;
    }

    private static BlockPos findSpawn(ServerPlayer p) {
        ServerLevel level = p.serverLevel();
        Vec3 eye = p.getEyePosition();
        Vec3 end = eye.add(p.getLookAngle().scale(RANGE));
        var blockHit = level.clip(new ClipContext(eye, end, ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, p));
        if (blockHit.getType() != HitResult.Type.MISS) end = blockHit.getLocation();
        Vec3 aim = end;
        double best = eye.distanceToSqr(end);
        LivingEntity aimedEntity = null;
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class,
                new AABB(eye, end).inflate(1D), e -> e != p && e.isAlive() && !e.isSpectator())) {
            var hit = e.getBoundingBox().inflate(.1D).clip(eye, end);
            if (hit.isPresent() && eye.distanceToSqr(hit.get()) < best) {
                best = eye.distanceToSqr(hit.get());
                aimedEntity = e;
            }
        }
        if (aimedEntity != null) {
            aim = aimedEntity.position().add(0, .1D, 0);
        } else if (blockHit.getType() != HitResult.Type.MISS) {
            // Nudge off the struck face so a hit on a wall doesn't start inside it.
            aim = end.add(p.getLookAngle().scale(-.15D)).add(0, .1D, 0);
        }
        BlockPos aimBlock = BlockPos.containing(aim);
        if (!level.hasChunkAt(aimBlock)) return null;
        // Find a landing surface below the crosshair; don't spawn over a void.
        Vec3 floorEnd = new Vec3(aim.x, Math.max(level.getMinBuildHeight(), aim.y - RANGE), aim.z);
        var floor = level.clip(new ClipContext(aim, floorEnd, ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, p));
        if (floor.getType() == HitResult.Type.MISS) return null;
        Vec3 surface = floor.getLocation();
        int feetY = (int)Math.ceil(surface.y - 1E-5);
        var dimensions = JujutsucraftModEntities.MAX_ELEPHANT.get().getDimensions();
        // Native spawn coordinates are BlockPos-based. Validate the same centered box.
        double centerX = aimBlock.getX() + .5D, centerZ = aimBlock.getZ() + .5D;
        for (int h = HEIGHT; h >= MIN_HEIGHT; h--) {
            BlockPos candidate = new BlockPos(aimBlock.getX(), feetY + h, aimBlock.getZ());
            if (!level.hasChunkAt(candidate)) continue;
            AABB spawnBox = dimensions.makeBoundingBox(centerX, candidate.getY(), centerZ);
            if (spawnBox.maxY >= level.getMaxBuildHeight() || !level.getWorldBorder().isWithinBounds(spawnBox)) continue;
            // Require a clear vertical descent, not just an empty spawn point above a roof.
            AABB descent = new AABB(spawnBox.minX, feetY + .01D, spawnBox.minZ,
                    spawnBox.maxX, spawnBox.maxY, spawnBox.maxZ);
            if (level.getBlockCollisions(p, descent).iterator().hasNext()) continue;
            if (!level.noCollision(p, spawnBox)) continue;
            return candidate;
        }
        return null;
    }

    public static void summon(ServerPlayer p, LevelAccessor world, double x, double y, double z) {
        var data = p.getPersistentData();
        if (!data.contains(TARGET)) {
            // An incomplete cast must never silently become a normal summon.
            data.putDouble("skill", 0D);
            p.removeEffect(JujutsucraftModMobEffects.CURSED_TECHNIQUE.get());
            return;
        }
        BlockPos pos = BlockPos.of(data.getLong(TARGET));
        int before = (int)data.getDouble("cnt1");
        if (before == 14) {
            // Geometry could have changed during the 15-tick summon animation.
            var box = JujutsucraftModEntities.MAX_ELEPHANT.get().getDimensions()
                    .makeBoundingBox(pos.getX() + .5D, pos.getY(), pos.getZ() + .5D);
            if (!p.serverLevel().hasChunkAt(pos) || !p.serverLevel().noCollision(p, box)) {
                clear(p);
                data.putDouble("skill", 0D);
                p.removeEffect(JujutsucraftModMobEffects.CURSED_TECHNIQUE.get());
                return;
            }
        }
        // Preserve JC's caster-centered initialization and existing despawn/capacity rules.
        SummonMaxElephantProcedure.execute(world, x, y, z, p);
        if (before == 0) {
            // Native tick 1 initializes these values and advances them once. Freeze
            // the aim point for all later native particles and the actual spawn.
            data.putDouble("x_pos", pos.getX() + .5D);
            data.putDouble("y_pos", pos.getY());
            data.putDouble("z_pos", pos.getZ() + .5D);
            data.putDouble("x_power", 0D);
            data.putDouble("y_power", 0D);
            data.putDouble("z_power", 0D);
        }
        if (before == 14) {
            // Tag the new native elephant after JC sets its owner and attributes.
            // A tight owner/age/location filter avoids affecting other summons.
            ServerLevel level = p.serverLevel();
            for (MaxElephantEntity elephant : level.getEntitiesOfClass(MaxElephantEntity.class,
                    new AABB(pos).inflate(3D), e -> e.tickCount <= 1 && e.isAlive()
                            && p.getStringUUID().equals(e.getPersistentData().getString("OWNER_UUID")))) {
                elephant.getNavigation().stop();
                elephant.setDeltaMovement(0D, -.35D, 0D);
                elephant.getPersistentData().putLong(UNTIL, level.getGameTime() + 120L);
            }
        }
        if (data.getDouble("skill") != TenShadowsAddonSkills.MAX_ELEPHANT) clear(p);
    }

    /** JC calls FollowEntity before MaxElephantFall; prevent follow teleport until
     * the first landing tick has had a chance to execute the native impact. */
    public static boolean pauseFollow(Entity entity) {
        if (!(entity instanceof MaxElephantEntity elephant) || !(elephant.level() instanceof ServerLevel level)) return false;
        var data = elephant.getPersistentData();
        if (!data.contains(UNTIL)) return false;
        if (level.getGameTime() >= data.getLong(UNTIL) || data.getBoolean("flag_despawn")
                || data.getBoolean("Despawn")) {
            data.remove(UNTIL);
            return false;
        }
        if (elephant.onGround()) data.remove(UNTIL);
        return true;
    }
}
