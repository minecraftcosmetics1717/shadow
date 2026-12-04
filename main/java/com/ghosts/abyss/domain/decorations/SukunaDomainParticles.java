
package com.ghosts.abyss.domain.decorations;

import net.mcreator.jujutsucraft.init.JujutsucraftModParticleTypes;
import net.mcreator.jujutsucraft.procedures.CanSeeSukunaSlashProcedure;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

public final class SukunaDomainParticles {

    private static final int INTERVAL = 4;
    private static final int PARTICLE_COUNT = 32;
    private static final double SPREAD = 12.0D;

    private SukunaDomainParticles() {}

    public static void tick(
            ServerLevel level,
            LivingEntity owner,
            Vec3 center,
            double radius) {
        if (level.getGameTime() % INTERVAL != 0) return;

        for (ServerPlayer viewer : level.players()) {

            double dx = viewer.getX() - center.x;
            double dz = viewer.getZ() - center.z;
            double dy = viewer.getY() - center.y;

            if (dx * dx + dz * dz > radius * radius) {
                continue;
            }

            if (dy < -15.0D || dy > radius) {
                continue;
            }

            if (!CanSeeSukunaSlashProcedure.execute(
                    level, owner, viewer)) {
                continue;
            }

            level.sendParticles(
                    viewer,
                    JujutsucraftModParticleTypes
                            .PARTICLE_SLASH_LARGE.get(),
                    false,
                    viewer.getX(),
                    viewer.getY() + 4.0D,
                    viewer.getZ(),
                    PARTICLE_COUNT,
                    SPREAD,
                    6.0D,
                    SPREAD,
                    0.01D);
        }
    }
}
