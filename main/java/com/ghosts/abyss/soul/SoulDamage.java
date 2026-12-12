package com.ghosts.abyss.soul;

import com.ghosts.abyss.mixin.SoulDamageCooldownAccess;
import com.ghosts.abyss.vessel.VesselGhostState;
import net.mcreator.jujutsucraft.init.JujutsucraftModMobEffects;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

/** Shared server-side entry point for already-authorized soul hits. */
public final class SoulDamage {
    public static final ResourceKey<DamageType> TYPE = ResourceKey.create(
            Registries.DAMAGE_TYPE, new ResourceLocation("abyss", "soul_damage"));

    private SoulDamage() {}

    public static boolean isSoulDamage(DamageSource source) {
        return source.is(TYPE);
    }

    public static float calculate(LivingEntity attacker, LivingEntity target, float multiplier) {
        return SoulAwareness.calculateDamage(attacker, target) * multiplier;
    }

    /** The caller still owns its move-specific targeting, DA and domain checks. */
    public static boolean applyAwarenessDamage(LivingEntity attacker, LivingEntity target,
                                               float multiplier) {
        return apply(attacker, target, calculate(attacker, target, multiplier));
    }

    /** A separate soul component of an already accepted native hit. Preserve the
     *  original hit's vanilla cooldown and damage comparison state, so the bonus
     *  neither gets swallowed by that hit nor opens a window for ordinary attacks. */
    public static boolean applyBonus(LivingEntity attacker, LivingEntity target, float multiplier) {
        if (attacker.level().isClientSide() || target.level().isClientSide()
                || !attacker.isAlive() || !target.isAlive() || attacker.level() != target.level()) return false;
        float damage = calculate(attacker, target, multiplier);
        if (!Float.isFinite(damage) || damage <= 0F) return false;
        SoulDamageCooldownAccess access = (SoulDamageCooldownAccess) target;
        int previousTime = target.invulnerableTime;
        float previousHurt = access.abyss$getLastHurt();
        try {
            target.invulnerableTime = 0;
            return apply(attacker, target, damage);
        } finally {
            target.invulnerableTime = previousTime;
            access.abyss$setLastHurt(previousHurt);
        }
    }

    public static boolean apply(LivingEntity attacker, LivingEntity target, float damage) {
        if (attacker.level().isClientSide() || target.level().isClientSide()
                || attacker.level() != target.level() || !attacker.isAlive() || !target.isAlive()
                || VesselGhostState.hidden(attacker) || VesselGhostState.hidden(target)
                || !Float.isFinite(damage) || damage <= 0.0F) return false;
        if (target instanceof Player player && (player.isCreative() || player.isSpectator())) return false;
        if (target.hasEffect(JujutsucraftModMobEffects.INFINITY_EFFECT.get())
                && !target.hasEffect(JujutsucraftModMobEffects.NEUTRALIZATION.get())) return false;

        DamageSource source = new DamageSource(target.level().registryAccess()
                .registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(TYPE), attacker);
        return target.hurt(source, damage);
    }
}
