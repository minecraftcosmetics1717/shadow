package com.ghosts.abyss.heavenlyrestriction;

import com.ghosts.abyss.combat.CombatProfiles;
import com.ghosts.abyss.combat.CombatManager;
import com.ghosts.abyss.technique.TechniqueCooldownManager;
import net.mcreator.jujutsucraft.init.JujutsucraftModMobEffects;
import net.mcreator.jujutsucraft.network.JujutsucraftModVariables;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Gojo-style aim ray, with safe, grounded endpoints instead of midair teleports. */
public final class FlashStep {
    public static final double RANGE = 16D;
    public static final int COOLDOWN_TICKS = 100;
    private static final double SAMPLE = .5D;
    private static final double PATH_SAMPLE = .25D;
    private static final double EPSILON = 1E-4D;
    private FlashStep() {}

    /** Return true when the native key/start procedure must be canceled. */
    public static boolean handleSelected(ServerPlayer p, boolean activate) {
        if (!HeavenlySkillSet.active(p) || CombatProfiles.nativeItemCast(p)) return false;
        var v = p.getCapability(JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY).orElse(null);
        if (v == null) return true;
        if (!HeavenlySkillSet.canonical(v)) {
            HeavenlySkillSet.describe(p, HeavenlySkillSet.ATTACK);
            return true;
        }
        if (v.PlayerSelectCurseTechnique != HeavenlySkillSet.FLASH) return false;
        if (activate) execute(p);
        return true;
    }
    /** Direct server action, like Mahito's form toggles. Never starts a JC cast. */
    public static boolean execute(ServerPlayer p) {
        if (!HeavenlySkillSet.active(p) || !CombatProfiles.canGuard(p) || CombatProfiles.nativeItemCast(p)
                || !p.onGround() || p.isInWater() || p.isFallFlying() || p.isSleeping()
                || p.hasEffect(JujutsucraftModMobEffects.STUN.get())
                || p.getPersistentData().getDouble("skill") != 0D
                || p.getPersistentData().getBoolean("PRESS_Z")
                || CombatManager.phase(p) != CombatManager.Phase.IDLE
                || TechniqueCooldownManager.isOnCooldown(p, HeavenlySkillSet.FLASH_ID)) return false;
        ServerLevel level = p.serverLevel();
        Vec3 from = p.position();
        Vec3 eyes = p.getEyePosition();
        Vec3 look = p.getViewVector(1F).normalize();
        Vec3 destination = findLanding(level, p, from, eyes, look);
        if (destination == null) return false;
        p.teleportTo(destination.x, destination.y, destination.z);
        p.setDeltaMovement(Vec3.ZERO);
        p.fallDistance = 0F;
        p.hurtMarked = true;
        Vec3 path = destination.subtract(from);
        int samples = Math.max(2, (int)Math.ceil(path.length() / 2D));
        for (int i = 0; i <= samples; i++) {
            Vec3 v = from.add(path.scale((double)i / samples));
            level.sendParticles(ParticleTypes.POOF, v.x, v.y + .2D, v.z, 2, .2D, .12D, .2D, .015D);
        }
        level.playSound(null, from.x, from.y, from.z, SoundEvents.PLAYER_ATTACK_SWEEP,
                SoundSource.PLAYERS, 1.15F, .65F);
        TechniqueCooldownManager.startCooldown(p, HeavenlySkillSet.FLASH_ID, COOLDOWN_TICKS);
        return true;
    }

    private static Vec3 findLanding(ServerLevel level, ServerPlayer p, Vec3 from, Vec3 eyes, Vec3 look) {
        if (look.lengthSqr() < EPSILON) return null;
        double reach = RANGE;
        // Keep the ray inside loaded chunks. Never load terrain just to find a landing.
        for (double t = SAMPLE; t <= RANGE; t += SAMPLE) {
            if (!level.hasChunkAt(BlockPos.containing(eyes.add(look.scale(t))))) {
                reach = t - SAMPLE;
                break;
            }
        }
        if (reach < SAMPLE) return null;
        BlockHitResult aimHit = level.clip(new ClipContext(eyes, eyes.add(look.scale(reach)),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
        if (aimHit.getType() == HitResult.Type.BLOCK) {
            reach = Math.min(reach, eyes.distanceTo(aimHit.getLocation()));
            // A directly aimed floor/ledge is the most natural landing, when the
            // player-sized box fits. Otherwise search toward the player.
            if (aimHit.getDirection() == Direction.UP) {
                Vec3 hit = aimHit.getLocation();
                if (validLanding(level, p, from, hit)) return hit;
            }
        }
        for (double t = reach; t >= SAMPLE; t -= SAMPLE) {
            Vec3 aim = eyes.add(look.scale(t));
            double horizontal2 = (aim.x-from.x)*(aim.x-from.x) + (aim.z-from.z)*(aim.z-from.z);
            if (horizontal2 > RANGE * RANGE + EPSILON) continue;
            double verticalBudget = Math.sqrt(Math.max(0D, RANGE * RANGE - horizontal2));
            double top = Math.min(Math.min(aim.y + EPSILON, from.y + verticalBudget + EPSILON), level.getMaxBuildHeight() - EPSILON);
            double bottom = Math.max(from.y - verticalBudget - EPSILON, level.getMinBuildHeight());
            if (top <= bottom || !level.hasChunkAt(BlockPos.containing(aim.x, top, aim.z))) continue;
            // Find actual collision-surface height (including slabs and stairs).
            // Intermediate water/gaps do not matter; the final position must be dry and grounded.
            BlockHitResult floor = level.clip(new ClipContext(new Vec3(aim.x, top, aim.z),
                    new Vec3(aim.x, bottom, aim.z), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
            if (floor.getType() != HitResult.Type.BLOCK || floor.getDirection() != Direction.UP) continue;
            Vec3 candidate = floor.getLocation();
            if (validLanding(level, p, from, candidate)) return candidate;
        }
        return null;
    }
    private static boolean validLanding(ServerLevel level, ServerPlayer p, Vec3 from, Vec3 to) {
        double distance2 = from.distanceToSqr(to);
        if (distance2 < SAMPLE * SAMPLE || distance2 > RANGE * RANGE + EPSILON) return false;
        AABB original = p.getBoundingBox();
        AABB box = original.move(to.subtract(from));
        if (!clear(level, p, box) || level.containsAnyLiquid(box)
                || level.noCollision(p, box.move(0D, -.04D, 0D))) return false;
        // Test the direct player-sized route first. An elevated landing can also
        // be reached by lifting to the higher endpoint, then traversing at that
        // height. Never traverse through solid walls or unloaded chunks.
        if (clearSegment(level, p, original, from, from, to)) return true;
        double high = Math.max(from.y, to.y);
        Vec3 aboveFrom = new Vec3(from.x, high, from.z);
        Vec3 aboveTo = new Vec3(to.x, high, to.z);
        return clearSegment(level, p, original, from, from, aboveFrom)
                && clearSegment(level, p, original, from, aboveFrom, aboveTo)
                && clearSegment(level, p, original, from, aboveTo, to);
    }
    private static boolean clearSegment(ServerLevel level, ServerPlayer p, AABB original,
                                        Vec3 origin, Vec3 start, Vec3 end) {
        int count = Math.max(1, (int)Math.ceil(start.distanceTo(end) / PATH_SAMPLE));
        Vec3 delta = end.subtract(start);
        for (int i = 0; i <= count; i++) {
            Vec3 point = start.add(delta.scale((double)i / count));
            if (!clear(level, p, original.move(point.subtract(origin)))) return false;
        }
        return true;
    }
    private static boolean clear(ServerLevel level, ServerPlayer p, AABB box) {
        if (box.minY < level.getMinBuildHeight() || box.maxY > level.getMaxBuildHeight()
                || !level.getWorldBorder().isWithinBounds(box)) return false;
        for (double x : new double[]{box.minX, box.maxX}) {
            for (double z : new double[]{box.minZ, box.maxZ}) {
                if (!level.hasChunkAt(BlockPos.containing(x, box.minY, z))) return false;
            }
        }
        return level.noCollision(p, box);
    }
}
