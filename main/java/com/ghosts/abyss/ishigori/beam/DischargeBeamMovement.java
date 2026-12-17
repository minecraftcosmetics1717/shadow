package com.ghosts.abyss.ishigori.beam;

import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.mcreator.jujutsucraft.entity.IshigoriRyuEntity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Restrict movement only while a live beam exists. Never set noGravity or pin Y. */
@Mod.EventBusSubscriber(modid = "abyss", bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class DischargeBeamMovement {
    private DischargeBeamMovement() {}
    public static boolean isFiring(LivingEntity caster) {
        return !caster.level().getEntitiesOfClass(DischargeBeamEntity.class,
                caster.getBoundingBox().inflate(3D), beam -> !beam.isRemoved()
                        && beam.isOwnedBy(caster)).isEmpty()
                || !caster.level().getEntitiesOfClass(MultipleDischargeEntity.class,
                caster.getBoundingBox().inflate(12D), beam -> !beam.isRemoved()
                        && beam.isOwnedBy(caster) && beam.isLaunching()).isEmpty();
    }
    public static void lock(LivingEntity caster) {
        caster.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 2, 10, false, false, false));
        caster.setSprinting(false);
        if (caster instanceof Mob mob) mob.getNavigation().stop();
        Vec3 motion = caster.getDeltaMovement();
        if (motion.x != 0D || motion.z != 0D) caster.setDeltaMovement(0D, motion.y, 0D);
    }
    @SubscribeEvent
    public static void onJump(LivingEvent.LivingJumpEvent event) {
        LivingEntity caster = event.getEntity();
        if (!(caster instanceof Player) && !(caster instanceof IshigoriRyuEntity)) return;
        if (!isFiring(caster)) return;
        Vec3 motion = caster.getDeltaMovement();
        caster.setDeltaMovement(0D, Math.min(0D, motion.y), 0D);
    }
}
