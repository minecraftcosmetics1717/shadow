package com.ghosts.abyss.domain.decorations;

import com.ghosts.abyss.domain.clash.DomainClashParticipants;
import com.ghosts.abyss.domain.core.DomainInstance;
import net.minecraft.server.level.ServerLevel;
import net.mcreator.jujutsucraft.init.JujutsucraftModParticleTypes;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.RandomSource;

final class GojoDecorations {
    private GojoDecorations() {}

    private static final double DISTANCE = 56.0;
    private static final double HEIGHT = 2.0;
    private static final float SCALE = 3.0F;

    static void spawn(ServerLevel level, DomainInstance inst,
                      DomainClashParticipants.Participant participant) {
        DecorationHelper.spawnOnSide(level, inst, participant, "jujutsucraft:entity_unlimited_void",
                DISTANCE, HEIGHT, SCALE);
    }

    static void spawnGojoParticles(ServerLevel level, DomainInstance inst) {
        RandomSource random = level.random;
        double cx = inst.arenaCenter.getX() + 0.5;
        double cy = inst.arenaCenter.getY() + 1.5;
        double cz = inst.arenaCenter.getZ() + 0.5;

        // End Rod particles near the outer edge.
        for (int i = 0; i < 12; i++) {
            double angle = random.nextDouble() * Math.PI * 2.0;
            double radius = 52.0 + random.nextDouble() * 8.0;
            double x = cx + Math.cos(angle) * radius;
            double z = cz + Math.sin(angle) * radius;
            double y = cy + 0.5 + random.nextDouble() * 4.0;
            level.sendParticles(ParticleTypes.END_ROD, x, y, z, 1, 0.0, 0.0, 0.0, 0.0);
        }

        // Sparse End Rod particles floating throughout the air.
        for (int i = 0; i < 3; i++) {
            double angle = random.nextDouble() * Math.PI * 2.0;
            double radius = Math.sqrt(random.nextDouble()) * 45.0;
            double x = cx + Math.cos(angle) * radius;
            double z = cz + Math.sin(angle) * radius;
            double y = cy + 5.0 + random.nextDouble() * 30.0;
            level.sendParticles(ParticleTypes.END_ROD, x, y, z, 1, 0.0, 0.0, 0.0, 0.0);
        }

        // Larger Unlimited Void splashes throughout the sphere.
        for (int i = 0; i < 3; i++) {
            double yDir = random.nextDouble() * 2.0 - 1.0;
            double angle = random.nextDouble() * Math.PI * 2.0;
            double horizontal = Math.sqrt(1.0 - yDir * yDir);
            double radius = 35.0 + random.nextDouble() * 23.0;
            double x = cx + Math.cos(angle) * horizontal * radius;
            double y = cy + yDir * radius;
            double z = cz + Math.sin(angle) * horizontal * radius;
            level.sendParticles(JujutsucraftModParticleTypes.PARTICLE_UNLIMITED_VOID.get(),
                    x, y, z, 1, 0.0, 0.0, 0.0, 0.0);
        }

        // Additional white splashes near the outer arena.
        if (random.nextFloat() < 0.35F) {
            double angle = random.nextDouble() * Math.PI * 2.0;
            double radius = 40.0 + random.nextDouble() * 12.0;
            double x = cx + Math.cos(angle) * radius;
            double y = cy + 4.0 + random.nextDouble() * 35.0;
            double z = cz + Math.sin(angle) * radius;
            level.sendParticles(JujutsucraftModParticleTypes.PARTICLE_UNLIMITED_VOID.get(),
                    x, y, z, 1, 0.0, 0.0, 0.0, 0.0);
        }
    }
}
