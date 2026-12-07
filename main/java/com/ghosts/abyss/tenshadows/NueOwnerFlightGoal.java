package com.ghosts.abyss.tenshadows;

import net.mcreator.jujutsucraft.entity.NueEntity;
import net.mcreator.jujutsucraft.init.JujutsucraftModMobEffects;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;

/** Low-cost owner-relative flight for idle, tamed Nue. Combat and native recall are retained. */
public final class NueOwnerFlightGoal extends Goal {
    private static final int UPDATE_INTERVAL = 10;
    private static final double FLIGHT_MODIFIER = 1.2D;
    public static final double GIANT_IDLE_RECALL = 48D;
    public static final double GIANT_COMBAT_RECALL = 96D;
    public static final double GIANT_ORBIT_RADIUS = 12D;
    public static final double GIANT_ORBIT_HEIGHT = 10D;
    private final NueEntity nue;
    private Vec3 destination;
    private boolean direct;
    private long nextUpdate;

    public NueOwnerFlightGoal(NueEntity nue) {
        this.nue = nue;
        setFlags(EnumSet.of(Flag.MOVE));
    }

    public static boolean shouldFollow(NueEntity nue) {
        var tag = nue.getPersistentData();
        return nue.level() instanceof ServerLevel level && nue.isAlive() && !nue.isRemoved()
                && tag.getBoolean("Ambush") && !tag.getBoolean("domain_entity")
                && !tag.getBoolean("Despawn") && !tag.getBoolean("flag_despawn")
                && !nue.isVehicle() && !nue.isPassenger() && nue.getTarget() == null
                && tag.getDouble("skill") == 0D
                && !nue.hasEffect(JujutsucraftModMobEffects.CURSED_TECHNIQUE.get())
                && !nue.hasEffect(JujutsucraftModMobEffects.STUN.get())
                && NueBehavior.resolveOwner(level, nue) instanceof LivingEntity owner
                && owner.isAlive() && !owner.isSpectator();
    }

    @Override public boolean canUse() { return shouldFollow(nue); }
    @Override public boolean canContinueToUse() { return shouldFollow(nue); }
    @Override public boolean requiresUpdateEveryTick() { return true; }
    @Override public void start() { nextUpdate = Long.MIN_VALUE; destination = null; }
    @Override public void stop() {
        nue.getNavigation().stop();
        destination = null;
        direct = false;
    }

    @Override public void tick() {
        if (!(nue.level() instanceof ServerLevel level)
                || !(NueBehavior.resolveOwner(level, nue) instanceof LivingEntity owner)) return;
        long now = level.getGameTime();
        if (now >= nextUpdate) {
            nextUpdate = now + UPDATE_INTERVAL;
            chooseDestination(level, owner, now);
        }
        if (direct && destination != null) {
            if (nue.position().distanceToSqr(destination) > .36D) {
                nue.getMoveControl().setWantedPosition(destination.x, destination.y, destination.z, FLIGHT_MODIFIER);
            } else {
                nue.getMoveControl().setWantedPosition(nue.getX(), nue.getY(), nue.getZ(), 0D);
                nue.setDeltaMovement(nue.getDeltaMovement().scale(.55D));
            }
        } else if (destination == null) {
            nue.getMoveControl().setWantedPosition(nue.getX(), nue.getY(), nue.getZ(), 0D);
            nue.setDeltaMovement(nue.getDeltaMovement().scale(.65D));
        }
    }

    private void chooseDestination(ServerLevel level, LivingEntity owner, long time) {
        boolean giant = nue.getPersistentData().getBoolean("Giant");
        double radius = giant ? GIANT_ORBIT_RADIUS : 4.5D;
        double height = giant ? GIANT_ORBIT_HEIGHT : 4.5D;
        double angle = time * .025D + (nue.getId() & 15) * .39D;
        // Native recall handles long distances. Giant Nue can return from farther away.
        double limit = giant ? GIANT_IDLE_RECALL : 20D;
        if (nue.distanceToSqr(owner) > limit * limit) {
            nue.getNavigation().stop();
            destination = null;
            direct = false;
            return;
        }
        Vec3 firstPath = null;
        // Four bounded alternatives, no terrain-wide scan. Avoid solid blocks and unloaded chunks.
        for (int i = 0; i < 4; i++) {
            double a = angle + i * Math.PI / 2D;
            Vec3 candidate = owner.position().add(Math.cos(a) * radius, height, Math.sin(a) * radius);
            BlockPos pos = BlockPos.containing(candidate);
            if (!level.hasChunkAt(pos) || !level.getWorldBorder().isWithinBounds(pos)
                    || candidate.y < level.getMinBuildHeight()
                    || candidate.y + nue.getBbHeight() >= level.getMaxBuildHeight()) continue;
            Vec3 delta = candidate.subtract(nue.position());
            AABB box = nue.getBoundingBox();
            if (!level.noCollision(nue, box.move(delta))) continue;
            // Do not sweep a large collision volume when returning from far away.
            if ((!giant || delta.lengthSqr() <= 20D * 20D)
                    && level.noCollision(nue, box.expandTowards(delta))) {
                nue.getNavigation().stop();
                destination = candidate;
                direct = true;
                return;
            }
            if (firstPath == null) firstPath = candidate;
        }
        direct = false;
        // Let JC's flying navigation route around obstacles instead of pushing into a wall.
        if (firstPath != null && nue.getNavigation().moveTo(firstPath.x, firstPath.y, firstPath.z, FLIGHT_MODIFIER)) {
            destination = firstPath;
        } else {
            nue.getNavigation().stop();
            destination = null;
        }
    }
}
