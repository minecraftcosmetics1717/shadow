package com.ghosts.abyss.combat;

import com.ghosts.abyss.blackflash.BlackFlashTiming;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Server-side ordinary guard and single-use timed parry. */
@Mod.EventBusSubscriber(modid = "abyss", bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class CombatBlocking {
    public static final float DAMAGE_MULTIPLIER = 0.50F;
    // A 180 degree frontal guard, rather than an omnidirectional shield.
    public static final double GUARD_ANGLE = 180.0D;
    private static final ResourceKey<DamageType> JC_CURSE = ResourceKey.create(Registries.DAMAGE_TYPE,
            new ResourceLocation("jujutsucraft", "damage_curse"));
    private static final ResourceKey<DamageType> JC_COMBAT = ResourceKey.create(Registries.DAMAGE_TYPE,
            new ResourceLocation("jujutsucraft", "damage_combat"));

    private CombatBlocking() {}

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onHurt(LivingHurtEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer defender) || event.getAmount() <= 0F) return;
        if (CombatManager.phase(defender) != CombatManager.Phase.BLOCKING
                || !CombatProfiles.canGuard(defender)) return;
        DamageSource source = event.getSource();
        if (!(source.getEntity() instanceof LivingEntity attacker) || attacker == defender
                || source.getDirectEntity() != attacker || !isBasicMelee(source, attacker)) return;
        if (!isFacing(defender, attacker)) return;

        // Keep native LivingAttack cancellation/reissue and Infinity checks upstream.
        if (CombatManager.consumeParry(defender)) {
            event.setAmount(0F);
            event.setCanceled(true);
            if (attacker instanceof ServerPlayer player) CombatManager.staggerFromParry(player);
            playParryFeedback(defender, attacker);
            return;
        }
        // Normal guard never reduces an eligible Black Flash or Hakari/Kashimo hit.
        // Perfect parry remains a distinct defense, evaluated above.
        if (CombatTraits.bypassesBlock(attacker)
                || (attacker instanceof ServerPlayer player
                && BlackFlashTiming.bypassesNormalBlock(player, defender, source))) return;
        event.setAmount(event.getAmount() * DAMAGE_MULTIPLIER);
        defender.level().playSound(null, defender.getX(), defender.getY(), defender.getZ(),
                SoundEvents.SHIELD_BLOCK, SoundSource.PLAYERS, 0.8F, 1.0F);
    }

    private static void playParryFeedback(ServerPlayer defender, LivingEntity attacker) {
        var level = defender.serverLevel();
        Vec3 toward = attacker.position().subtract(defender.position());
        Vec3 horizontal = new Vec3(toward.x, 0D, toward.z).normalize();
        Vec3 contact = defender.getEyePosition().add(0D, -0.30D, 0D).add(horizontal.scale(0.65D));
        level.playSound(null, contact.x, contact.y, contact.z,
                SoundEvents.SHIELD_BLOCK, SoundSource.PLAYERS, 0.85F, 1.65F);
        level.playSound(null, contact.x, contact.y, contact.z,
                SoundEvents.PLAYER_ATTACK_CRIT, SoundSource.PLAYERS, 0.75F, 1.30F);
        level.sendParticles(ParticleTypes.ELECTRIC_SPARK, contact.x, contact.y, contact.z,
                14, 0.18D, 0.18D, 0.18D, 0.16D);
        level.sendParticles(ParticleTypes.CRIT, contact.x, contact.y, contact.z,
                8, 0.12D, 0.12D, 0.12D, 0.12D);
    }

    private static boolean isBasicMelee(DamageSource source, LivingEntity attacker) {
        if (source.is(DamageTypes.PLAYER_ATTACK) || source.is(DamageTypes.MOB_ATTACK)
                || source.is(DamageTypes.MOB_ATTACK_NO_AGGRO)) return true;
        // JC uses these two damage types for many techniques. Only accept its
        // basic Attack slot (0) with the physical-attack flag, not every curse hit.
        if (!source.is(JC_CURSE) && !source.is(JC_COMBAT)) return false;
        var data = attacker.getPersistentData();
        double skill = data.getDouble("skill");
        return data.getBoolean("attack") && Double.isFinite(skill) && skill % 100.0D == 0.0D;
    }

    private static boolean isFacing(ServerPlayer defender, LivingEntity attacker) {
        Vec3 forward = Vec3.directionFromRotation(0F, defender.getYRot());
        Vec3 delta = attacker.position().subtract(defender.position());
        Vec3 horizontal = new Vec3(delta.x, 0D, delta.z);
        if (horizontal.lengthSqr() < 1.0E-8D) return false;
        return forward.dot(horizontal.normalize()) >= Math.cos(Math.toRadians(GUARD_ANGLE * 0.5D));
    }
}
