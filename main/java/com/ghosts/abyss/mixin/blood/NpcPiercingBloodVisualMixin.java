package com.ghosts.abyss.mixin.blood;

import com.ghosts.abyss.blood.AbyssPiercingBlood;
import com.ghosts.abyss.entity.PiercingBloodEntity;
import net.mcreator.jujutsucraft.entity.ChosoEntity;
import net.mcreator.jujutsucraft.procedures.ParticleGeneratorProcedure;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Replace only Choso's firing trail; native charge, collision, damage and cooldown remain authoritative. */
@Mixin(targets = "net.mcreator.jujutsucraft.procedures.PiercingBloodProcedure", remap = false)
public abstract class NpcPiercingBloodVisualMixin {
    @Unique private static final String ABYSS_NPC_BEAM = "abyss_npc_piercing_blood_visual";

    // The only calls to this generator in the native procedure draw the final
    // red/blue firing trail. Retain all windup, impact and ring particles.
    @Redirect(method = "execute(Lnet/minecraft/world/level/LevelAccessor;DDDLnet/minecraft/world/entity/Entity;)V",
            at = @At(value = "INVOKE", target = "Lnet/mcreator/jujutsucraft/procedures/ParticleGeneratorProcedure;execute(Lnet/minecraft/world/level/LevelAccessor;DDDDDDDDDDLjava/lang/String;)V", remap = false),
            remap = false, require = 1)
    private static void abyss$replaceTrail(LevelAccessor particleWorld, double caliber, double count,
            double inaccuracy, double speed, double x1, double x2, double y1, double y2,
            double z1, double z2, String particle, LevelAccessor world, double x, double y, double z, Entity caster) {
        if (caster instanceof ChosoEntity && "jujutsucraft:particle_red".equals(particle)
                && caster.getPersistentData().getDouble("skill") == AbyssPiercingBlood.BLOOD_SKILL) return;
        ParticleGeneratorProcedure.execute(particleWorld, caliber, count, inaccuracy, speed, x1, x2, y1, y2, z1, z2, particle);
    }

    @Inject(method = "execute(Lnet/minecraft/world/level/LevelAccessor;DDDLnet/minecraft/world/entity/Entity;)V",
            at = @At("RETURN"), remap = false)
    private static void abyss$syncBeam(LevelAccessor world, double x, double y, double z, Entity caster, CallbackInfo ci) {
        if (!(caster instanceof ChosoEntity choso) || !(choso.level() instanceof ServerLevel level)
                || !choso.isAlive()) return;
        var data = choso.getPersistentData();
        if (data.getDouble("skill") != AbyssPiercingBlood.BLOOD_SKILL
                || data.getDouble("cnt1") <= 20D || data.getDouble("cnt2") < 2D) return;
        // JC caches the muzzle in cnt3/4/5 and the latest reached point in x/y/z_pos.
        Vec3 start = new Vec3(data.getDouble("cnt3"), data.getDouble("cnt4"), data.getDouble("cnt5"));
        Vec3 end = new Vec3(data.getDouble("x_pos"), data.getDouble("y_pos"), data.getDouble("z_pos"));
        double length = start.distanceTo(end);
        if (!Double.isFinite(length) || length < 1E-6 || !Double.isFinite(start.distanceToSqr(choso.position()))
                || start.distanceToSqr(choso.position()) > 128D * 128D) return;
        Entity old = data.hasUUID(ABYSS_NPC_BEAM) ? level.getEntity(data.getUUID(ABYSS_NPC_BEAM)) : null;
        if (old instanceof PiercingBloodEntity beam && beam.isNpcVisualFor(choso)) {
            beam.refreshNpcVisual(start, end);
            return;
        }
        PiercingBloodEntity beam = new PiercingBloodEntity(level, choso);
        beam.refreshNpcVisual(start, end);
        if (level.addFreshEntity(beam)) data.putUUID(ABYSS_NPC_BEAM, beam.getUUID());
    }
}
