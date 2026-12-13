package com.ghosts.abyss.combat.chain;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.registries.ForgeRegistries;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Server-authoritative Minecraft chain pose. Movement and contact share the same server pose. */
public final class ChainController {
    public static final String CHAIN_ID = "chain_of_a_thousand_miles";
    public static final String COMBINED_ID = "combined_chain_of_a_thousand_miles_and_inverted_spear_of_heaven";
    public static final int SEGMENTS = 22;
    public static final double MAX_LENGTH = 22D;
    public static final double EXTEND_PER_TICK = 2.5D, RETRACT_PER_TICK = 3D;
    public static final float FOLLOW = .48F;
    // Sample the path of the curved chain between server ticks, not only its final ray.
    private static final double TERRAIN_SWEEP_STEP = .30D;
    private static final double MIN_TERRAIN_MOVEMENT = .008D;
    private static final int MAX_TERRAIN_SWEEP_STEPS = 32;
    // One short metallic rattle every few ticks while links are feeding out/in.
    public static final int RATTLE_INTERVAL_TICKS = 3;
    public static final float EXTEND_SOUND_VOLUME = .75F;
    public static final float RETRACT_SOUND_VOLUME = .65F;
    private static final Map<UUID, State> STATES = new HashMap<>();
    private ChainController() {}

    private static final class State {
        final ItemStack stack;
        final boolean combined;
        final ChainTerrain.Budget terrain;
        final float[] yaw = new float[SEGMENTS], pitch = new float[SEGMENTS];
        double length;
        Vec3[] previous;
        Vec3 previousGrip;
        final Map<UUID, Long> nextContact = new HashMap<>();
        boolean retracting;
        int nextRattleTick;
        State(ServerPlayer p) {
            stack = p.getMainHandItem(); combined = isCombined(stack);
            terrain = new ChainTerrain.Budget(combined);
            java.util.Arrays.fill(yaw, p.getYRot());
            java.util.Arrays.fill(pitch, p.getXRot());
        }
    }

    private static ResourceLocation id(ItemStack stack) {
        return ForgeRegistries.ITEMS.getKey(stack.getItem());
    }
    public static boolean isChain(ItemStack stack) {
        ResourceLocation id = id(stack);
        return id != null && "abyss".equals(id.getNamespace())
                && (CHAIN_ID.equals(id.getPath()) || COMBINED_ID.equals(id.getPath()));
    }
    public static boolean isCombined(ItemStack stack) {
        ResourceLocation id = id(stack);
        return id != null && "abyss".equals(id.getNamespace()) && COMBINED_ID.equals(id.getPath());
    }
    public static boolean active(ServerPlayer p) { return STATES.containsKey(p.getUUID()); }

    /** Called only from CombatManager after its eligibility, input timeout and stagger checks.
     * True consumes Attack for this tick, including while retracting. */
    public static boolean tick(ServerPlayer p, boolean held) {
        State s = STATES.get(p.getUUID());
        if (!isChain(p.getMainHandItem())) { cancel(p); return false; }
        if (s != null && s.stack != p.getMainHandItem()) { cancel(p); s = null; }
        if (s == null) {
            if (!held) return true; // A chain is a hold ability, never a fist combo.
            s = new State(p); STATES.put(p.getUUID(), s);
        }
        if (!held && !s.retracting) {
            s.retracting = true;
            s.nextRattleTick = p.tickCount;
        }
        if (s.retracting && s.length <= 0D) {
            cancel(p); return true;
        }
        double previousLength = s.length;
        s.length = s.retracting ? Math.max(0D, s.length - RETRACT_PER_TICK)
                : Math.min(MAX_LENGTH, s.length + EXTEND_PER_TICK);
        playMovementSound(p, s, previousLength);

        // The root responds quickly; farther links respond more slowly and partly
        // inherit the preceding link direction. All links still converge to aim.
        float[] oldYawAngles = s.yaw.clone(), oldPitchAngles = s.pitch.clone();
        float aimYaw = p.getYRot(), aimPitch = p.getXRot();
        float previousYaw = aimYaw, previousPitch = aimPitch;
        for (int i = 0; i < SEGMENTS; i++) {
            float oldYaw = s.yaw[i], oldPitch = s.pitch[i];
            float fraction = i / (float)(SEGMENTS - 1);
            float follow = FOLLOW * (1F - .48F * fraction);
            float desiredYaw = aimYaw + Mth.wrapDegrees(previousYaw - aimYaw) * .28F;
            float desiredPitch = aimPitch + (previousPitch - aimPitch) * .28F;
            s.yaw[i] = Mth.wrapDegrees(oldYaw + Mth.wrapDegrees(desiredYaw - oldYaw) * follow);
            s.pitch[i] += (desiredPitch - oldPitch) * follow;
            previousYaw = oldYaw; previousPitch = oldPitch;
        }
        Vec3[] nodes = movePose(p, s, previousLength, oldYawAngles, oldPitchAngles);
        if (!s.retracting) {
            Vec3[] previous = s.previous;
            if (previous == null) {
                previous = new Vec3[nodes.length];
                java.util.Arrays.fill(previous, nodes[0]);
            }
            ChainContacts.resolve(p, previous, nodes, s.combined, s.nextContact);
            // A damage callback may have parried/canceled the chain.
            if (STATES.get(p.getUUID()) != s) return true;
        }
        s.previous = nodes;
        ChainNetwork.broadcast(p, new ChainNetwork.Pose(p.getId(), p.getUUID(), true, s.combined, !s.retracting, nodes));
        return true;
    }

    private static void playMovementSound(ServerPlayer p, State s, double previousLength) {
        if (Math.abs(s.length - previousLength) < 1.0E-6D) return;
        int now = p.tickCount;
        if (s.retracting && s.length <= 0D) {
            // Final catch: a single short clink as the chain returns to the hand.
            p.level().playSound(null, p.getX(), p.getEyeY() - .38D, p.getZ(),
                    SoundEvents.CHAIN_HIT, SoundSource.PLAYERS, .65F, .85F);
            return;
        }
        if (now < s.nextRattleTick) return;
        s.nextRattleTick = now + RATTLE_INTERVAL_TICKS;
        float variation = (p.getRandom().nextFloat() - .5F) * .12F;
        p.level().playSound(null, p.getX(), p.getEyeY() - .38D, p.getZ(),
                SoundEvents.CHAIN_PLACE, SoundSource.PLAYERS,
                s.retracting ? RETRACT_SOUND_VOLUME : EXTEND_SOUND_VOLUME,
                (s.retracting ? 1.15F : .92F) + variation);
    }

    private static Vec3[] movePose(ServerPlayer p, State s, double previousLength,
                                   float[] oldYaw, float[] oldPitch) {
        Vec3 right = Vec3.directionFromRotation(0F, p.getYRot() + 90F)
                .scale(p.getMainArm() == net.minecraft.world.entity.HumanoidArm.RIGHT ? .30D : -.30D);
        Vec3 eye = p.getEyePosition();
        Vec3 grip = eye.add(right).add(0D, -.38D, 0D).add(p.getLookAngle().scale(.32D));
        Vec3 oldGrip = s.previousGrip == null ? grip : s.previousGrip;
        s.previousGrip = grip;

        // Compare the simulated angles (even for clipped/zero-length links).
        // A conservative bound on motion determines the interpolation resolution.
        double maxTurn = 0D;
        for (int i = 0; i < SEGMENTS; i++) {
            double yawChange = Math.abs(Mth.wrapDegrees(s.yaw[i] - oldYaw[i]));
            double pitchChange = Math.abs(s.pitch[i] - oldPitch[i]);
            maxTurn = Math.max(maxTurn, Math.toRadians(yawChange + pitchChange));
        }
        double travel = oldGrip.distanceTo(grip) + Math.abs(s.length - previousLength)
                + Math.max(s.length, previousLength) * maxTurn;
        boolean moving = !s.retracting && travel >= MIN_TERRAIN_MOVEMENT;
        s.terrain.beginTick(moving);
        // A stationary or retracting chain still clips to solid blocks, without destruction.
        if (!moving) return pose(p, s, eye, grip, s.length, oldYaw, oldPitch, 1F, false);

        int samples = Math.max(1, Math.min(MAX_TERRAIN_SWEEP_STEPS,
                (int)Math.ceil(travel / TERRAIN_SWEEP_STEP)));
        // Give the actual current chain priority before spending any allowance
        // on the intermediate trail; an old obstruction cannot starve the new aim.
        Vec3[] nodes = pose(p, s, eye, grip, s.length, oldYaw, oldPitch, 1F, true);
        if (samples == 1 || !s.terrain.canWrite()) return nodes;
        for (int i = samples - 1; i >= 1 && s.terrain.canWrite(); i--) {
            float t = i / (float)samples;
            double length = previousLength + (s.length - previousLength) * t;
            pose(p, s, eye, oldGrip.lerp(grip, t), length, oldYaw, oldPitch, t, true);
        }
        // Intermediate contacts may have opened the final pose's path as well.
        return pose(p, s, eye, grip, s.length, oldYaw, oldPitch, 1F, false);
    }

    /** Resolve every sample against live terrain. A surviving block clips all downstream
     * links for that sample, so a hard wall cannot be bypassed by another link. */
    private static Vec3[] pose(ServerPlayer p, State s, Vec3 eye, Vec3 grip, double length,
                               float[] oldYaw, float[] oldPitch, float t, boolean breakTerrain) {
        Vec3[] nodes = new Vec3[SEGMENTS + 1];
        var root = p.level().clip(new ClipContext(eye, grip, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
        boolean blocked = root.getType() != HitResult.Type.MISS;
        nodes[0] = blocked ? root.getLocation() : grip;
        double step = length / SEGMENTS;
        for (int i = 0; i < SEGMENTS; i++) {
            Vec3 a = nodes[i];
            if (blocked || step < 1.0E-6D) { nodes[i + 1] = a; continue; }
            float yaw = oldYaw[i] + Mth.wrapDegrees(s.yaw[i] - oldYaw[i]) * t;
            float pitch = oldPitch[i] + (s.pitch[i] - oldPitch[i]) * t;
            Vec3 b = a.add(Vec3.directionFromRotation(pitch, yaw).scale(step));
            var hit = p.level().clip(new ClipContext(a, b, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
            if (breakTerrain) {
                while (hit.getType() == HitResult.Type.BLOCK && s.terrain.tryBreak(p, hit.getBlockPos())) {
                    hit = p.level().clip(new ClipContext(a, b, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
                }
            }
            blocked = hit.getType() != HitResult.Type.MISS;
            nodes[i + 1] = blocked ? hit.getLocation() : b;
        }
        return nodes;
    }

    public static void cancel(ServerPlayer p) {
        State old = STATES.remove(p.getUUID());
        if (old != null) ChainNetwork.broadcast(p, new ChainNetwork.Pose(p.getId(), p.getUUID(), false, old.combined, false, new Vec3[0]));
    }
    public static void clear() { STATES.clear(); }
}
