package com.ghosts.abyss.optimization.slash;

import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.LevelAccessor;

import java.util.concurrent.ThreadLocalRandom;

/** Direct equivalent of JC's `particle ... dx dy dz speed 0 force` for simple particles. */
public final class FastDirectionalParticles {
    private FastDirectionalParticles() {}

    public static boolean trySend(LevelAccessor world, double caliber, double count,
            double inaccuracy, double speed, double x1, double x2, double y1,
            double y2, double z1, double z2, String id) {
        if (!(world instanceof ServerLevel level) || id == null || id.isBlank()) return false;
        // Leave parameterized particles and unexpected arguments to JC's command parser.
        ResourceLocation key = ResourceLocation.tryParse(id);
        if (key == null) return false;
        ParticleType<?> type = BuiltInRegistries.PARTICLE_TYPE.getOptional(key).orElse(null);
        if (!(type instanceof SimpleParticleType particle)) return false;
        if (!Double.isFinite(caliber) || !Double.isFinite(count) || !Double.isFinite(inaccuracy)
                || !Double.isFinite(speed) || speed < 0 || count > Integer.MAX_VALUE
                || !Double.isFinite(x1) || !Double.isFinite(x2) || !Double.isFinite(y1)
                || !Double.isFinite(y2) || !Double.isFinite(z1) || !Double.isFinite(z2)) return false;
        double dx = x2 - x1, dy = y2 - y1, dz = z2 - z1;
        double length = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (!Double.isFinite(length)) return false;
        if (length != 0) { dx /= length; dy /= length; dz /= length; }
        double angle = Math.toRadians(inaccuracy * 0.5D);
        double cos = Math.cos(angle), sin = Math.sin(angle);
        double roundedSpeed = round4(speed);
        int samples = (int) Math.max(count, 1D);
        if (level.players().isEmpty()) return true;
        ThreadLocalRandom random = ThreadLocalRandom.current();
        for (int i = 0; i < samples; i++) {
            double vx = dx, vy = dy, vz = dz;
            if (inaccuracy != 0D) {
                double ax = random.nextDouble() - .5D;
                double ay = random.nextDouble() - .5D;
                double az = random.nextDouble() - .5D;
                double norm = Math.sqrt(ax * ax + ay * ay + az * az);
                if (norm != 0D) { ax /= norm; ay /= norm; az /= norm; }
                double dot = ax * dx + ay * dy + az * dz;
                vx = dx * cos + (ay * dz - az * dy) * sin + ax * dot * (1D - cos);
                vy = dy * cos + (az * dx - ax * dz) * sin + ay * dot * (1D - cos);
                vz = dz * cos + (ax * dy - ay * dx) * sin + az * dot * (1D - cos);
            }
            double x = x1 + caliber * (random.nextDouble() - .5D);
            double y = y1 + caliber * (random.nextDouble() - .5D);
            double z = z1 + caliber * (random.nextDouble() - .5D);
            double rx = round4(vx), ry = round4(vy), rz = round4(vz);
            // A zero count is intentional: vanilla interprets the offsets as a velocity.
            // Per-player forced send preserves the command's long-distance particle behavior.
            for (ServerPlayer player : level.players()) {
                level.sendParticles(player, particle, true, x, y, z, 0,
                        rx, ry, rz, roundedSpeed);
            }
        }
        return true;
    }

    private static double round4(double value) {
        return Math.copySign(Math.floor(Math.abs(value) * 10000D + .5D) / 10000D, value);
    }
}
