package com.ghosts.abyss.ishigori.beam;

import net.minecraft.world.phys.Vec3;

/** Bounded, append-only history of a stream's actual server-side travel.
 * Coordinates are relative to the controller origin, not the current player. */
final class DischargeCurve {
    static final int COUNT = 7, FLIGHT_TICKS = 35, STEERING_TICKS = 20;
    static final double SPEED = 3.75D, STEERING = .20D;
    private final Vec3[] points = new Vec3[FLIGHT_TICKS + 1];
    private int size;

    void append(Vec3 p) {
        if (size < points.length) points[size++] = p;
    }
    int segments() { return Math.max(0, size - 1); }
    Vec3 last() { return size == 0 ? Vec3.ZERO : points[size - 1]; }
    Vec3 point(double progress) {
        if (size == 0) return Vec3.ZERO;
        double p = Math.max(0D, Math.min(segments(), progress));
        int i = (int)Math.floor(p);
        return i == size - 1 ? points[i] : points[i].lerp(points[i + 1], p - i);
    }
    int[] encode() {
        int[] packed = new int[size * 3];
        for (int i = 0; i < size; i++) {
            Vec3 p = points[i];
            packed[i * 3] = Float.floatToIntBits((float)p.x);
            packed[i * 3 + 1] = Float.floatToIntBits((float)p.y);
            packed[i * 3 + 2] = Float.floatToIntBits((float)p.z);
        }
        return packed;
    }
    static DischargeCurve decode(int[] packed) {
        DischargeCurve curve = new DischargeCurve();
        int count = Math.min(packed.length / 3, FLIGHT_TICKS + 1);
        for (int i = 0; i < count; i++) {
            float x = Float.intBitsToFloat(packed[i * 3]);
            float y = Float.intBitsToFloat(packed[i * 3 + 1]);
            float z = Float.intBitsToFloat(packed[i * 3 + 2]);
            if (!Float.isFinite(x) || !Float.isFinite(y) || !Float.isFinite(z)) break;
            curve.append(new Vec3(x,y,z));
        }
        return curve;
    }
    /** JC's GetPowerForward + AIEnergyBallWhite steering, without altering caster rotation. */
    static Vec3 steer(Vec3 position, Vec3 velocity, Vec3 destination, int age) {
        if (age >= STEERING_TICKS) return velocity;
        Vec3 offset = destination.subtract(position);
        if (offset.lengthSqr() < 1E-8) return velocity;
        Vec3 desired = offset.normalize().scale(SPEED);
        // Keep the original momentum-driven spread until the final approach.
        double distance = offset.length();
        if (distance <= SPEED) return desired;
        double approach = Math.max(0D, 1D - (distance - SPEED) / 12D);
        double steering = STEERING + (1D - STEERING) * approach * approach;
        Vec3 blended = velocity.lerp(desired, steering);
        return blended.lengthSqr() < 1E-8 ? velocity : blended.normalize().scale(SPEED);
    }
}
