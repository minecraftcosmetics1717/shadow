package com.ghosts.abyss.vessel;

import com.ghosts.abyss.AbyssGamerules;
import com.ghosts.abyss.entity.VesselBodyEntity;
import net.mcreator.jujutsucraft.init.JujutsucraftModMobEffects;
import net.mcreator.jujutsucraft.procedures.DetectEnemyProjectileProcedure;
import net.mcreator.jujutsucraft.procedures.KeySpaceOnKeyPressedProcedure;
import net.mcreator.jujutsucraft.procedures.LogicAttackProcedure;
import net.mcreator.jujutsucraft.procedures.RotateEntityProcedure;
import net.mcreator.jujutsucraft.procedures.StartGuardProcedure;
import net.mcreator.jujutsucraft.procedures.WhenBackStepProcedure;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Native JC defensive actions, with explicit possession and CE restrictions. */
@Mod.EventBusSubscriber(modid = "abyss", bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class VesselDefenseAI {
    private static final String BASKET = "hwb_active";
    private static final String BASKET_UNTIL = "abyss_vessel_hwb_seen_until";
    private static final String BASKET_COOLDOWN = "jslop_hwb_cooldown_until";
    private static final String DA_REQUEST = "abyss_vessel_da_request_until";
    private static final String DA_PAYMENT = "abyss_vessel_da_next_payment";
    private static final String NEXT_GUARD = "abyss_vessel_next_guard";
    private static final String NEXT_DODGE = "abyss_vessel_next_dodge";
    private static final String DODGE_UNTIL = "abyss_vessel_dodge_until";
    private static final String NEXT_JUMP = "abyss_vessel_next_jump";

    private VesselDefenseAI() {}

    private static boolean idle(VesselBodyEntity body) {
        return body.getPersistentData().getDouble("skill") == 0.0D
                && !body.hasEffect(JujutsucraftModMobEffects.CURSED_TECHNIQUE.get());
    }

    private static boolean healing(VesselBodyEntity body) {
        return body.hasEffect(JujutsucraftModMobEffects.REVERSE_CURSED_TECHNIQUE.get());
    }

    private static boolean stunned(VesselBodyEntity body) {
        return body.hasEffect(JujutsucraftModMobEffects.STUN.get());
    }

    private static int strength(VesselBodyEntity body) {
        var effect = body.getEffect(MobEffects.DAMAGE_BOOST);
        return effect == null ? 0 : effect.getAmplifier();
    }

    public static boolean isBasketActive(VesselBodyEntity body) {
        var simple = body.getEffect(JujutsucraftModMobEffects.SIMPLE_DOMAIN.get());
        return body.getPersistentData().getBoolean(BASKET)
                && simple != null && simple.getAmplifier() > 0;
    }

    /** Runs before effect ticking, even when the vessel has no combat target. */
    public static void tickBeforeEffects(VesselBodyEntity body) {
        ServerPlayer owner = VesselShrineAI.ownerOf(body);
        if (owner == null || !body.isAlive()) {
            stopBasket(body, false);
            stopAmplification(body);
            return;
        }
        tickBasket(body, owner);
        tickAmplification(body, owner);
    }

    public static void releaseBasketForDomain(VesselBodyEntity body) {
        stopBasket(body, false);
        stopAmplification(body);
    }

    private static void tickBasket(VesselBodyEntity body, ServerPlayer owner) {
        // A caster's own active domain replaces its anti-domain stance.
        if (body.hasEffect(JujutsucraftModMobEffects.DOMAIN_EXPANSION.get())) {
            stopBasket(body, false);
            return;
        }
        CompoundTag data = body.getPersistentData();
        long now = body.level().getGameTime();
        var neutral = body.getEffect(JujutsucraftModMobEffects.NEUTRALIZATION.get());
        // Abyss's DomainNeutralization refreshes amplifier zero; native domains
        // may use other amplifiers. 37 is a special native disabled-AI state.
        boolean exposed = neutral != null && neutral.getAmplifier() != 37;
        boolean enabled = AbyssGamerules.isEnabled(owner, AbyssGamerules.HOLLOW_WICKER_BASKET);
        if (exposed) data.putLong(BASKET_UNTIL, now + 15L);

        if (data.getBoolean(BASKET)) {
            if (!enabled || !isBasketActive(body) || now > data.getLong(BASKET_UNTIL)
                    || !idle(body) || stunned(body)) {
                stopBasket(body, true);
                return;
            }
            // Match Abyss's existing HWB action lock and status-effect protection.
            body.removeEffect(JujutsucraftModMobEffects.NEUTRALIZATION.get());
            body.removeEffect(JujutsucraftModMobEffects.BRAIN_DAMAGE.get());
            body.getNavigation().stop();
            body.setSprinting(false);
            return;
        }

        if (!enabled || !exposed || !idle(body) || stunned(body)
                || healing(body) || now < data.getLong(BASKET_COOLDOWN)
                || body.hasEffect(JujutsucraftModMobEffects.BRAIN_DAMAGE.get())
                || body.hasEffect(JujutsucraftModMobEffects.SIMPLE_DOMAIN.get())
                || body.hasEffect(JujutsucraftModMobEffects.COOLDOWN_TIME_SIMPLE_DOMAIN.get())) return;

        // Native KeySimpleDomain gives a strength-dependent positive amplifier.
        // Sukuna's effect selects the native Hollow Wicker Basket particles.
        if (!VesselShrineAI.spend(owner, 25.0D)) return;
        stopAmplification(body);
        int amp = Math.min(50, strength(body) + 2);
        body.addEffect(new MobEffectInstance(JujutsucraftModMobEffects.SIMPLE_DOMAIN.get(),
                100 + amp * 20, amp, false, true));
        if (!body.hasEffect(JujutsucraftModMobEffects.SIMPLE_DOMAIN.get())) return;
        data.putBoolean(BASKET, true);
        data.putLong(BASKET_UNTIL, now + 15L);
        body.removeEffect(JujutsucraftModMobEffects.GUARD.get());
        body.removeEffect(JujutsucraftModMobEffects.NEUTRALIZATION.get());
        body.getNavigation().stop();
        body.setSprinting(false);
    }

    private static void stopBasket(VesselBodyEntity body, boolean cooldown) {
        CompoundTag data = body.getPersistentData();
        if (!data.getBoolean(BASKET)) return;
        data.putBoolean(BASKET, false);
        data.remove(BASKET_UNTIL);
        body.removeEffect(JujutsucraftModMobEffects.SIMPLE_DOMAIN.get());
        if (cooldown) data.putLong(BASKET_COOLDOWN,
                Math.max(data.getLong(BASKET_COOLDOWN), body.level().getGameTime() + 60L));
    }

    /** Same interruption threshold as Abyss's player HWB implementation. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onHurt(LivingHurtEvent event) {
        if (!(event.getEntity() instanceof VesselBodyEntity body)
                || body.level().isClientSide() || !isBasketActive(body)) return;
        float max = body.getMaxHealth();
        if (max > 0.0F && (event.getAmount() / max >= 0.30F
                || (body.getHealth() - event.getAmount()) / max < 0.35F)) {
            stopBasket(body, true);
            body.getPersistentData().putLong(BASKET_COOLDOWN, body.level().getGameTime() + 200L);
        }
    }

    private static void tickAmplification(VesselBodyEntity body, ServerPlayer owner) {
        CompoundTag data = body.getPersistentData();
        var effect = JujutsucraftModMobEffects.DOMAIN_AMPLIFICATION.get();
        int skill = (int) data.getDouble("skill");
        boolean physical = skill >= 4200 && skill <= 4206;
        LivingEntity target = body.getTarget();
        boolean infinity = target != null && target.isAlive()
                && target.hasEffect(JujutsucraftModMobEffects.INFINITY_EFFECT.get())
                && !target.hasEffect(JujutsucraftModMobEffects.NEUTRALIZATION.get())
                && body.distanceToSqr(target) <= 12.0D * 12.0D;
        boolean requested = body.tickCount < data.getInt(DA_REQUEST);
        // Do not activate DA while Shrine/RCT/HWB is executing. If badly hurt,
        // allow Stage 4's RCT to take priority once the current attack finishes.
        boolean needsHealing = body.getHealth() <= body.getMaxHealth() * 0.65F;
        if (body.getPersistentData().getBoolean("abyss_vessel_open_challenger")
                || isBasketActive(body) || healing(body) || stunned(body) || needsHealing
                || (!idle(body) && !physical) || (!infinity && !requested)) {
            stopAmplification(body);
            return;
        }
        if (body.tickCount >= data.getInt(DA_PAYMENT) || !body.hasEffect(effect)) {
            // JC charges 10 CE every five ticks; Sukuna's reduction makes this 5.
            if (!VesselShrineAI.spend(owner, 5.0D)) {
                stopAmplification(body);
                return;
            }
            data.putInt(DA_PAYMENT, body.tickCount + 5);
            body.addEffect(new MobEffectInstance(effect, 12, strength(body), false, true));
        }
    }

    private static void stopAmplification(VesselBodyEntity body) {
        body.removeEffect(JujutsucraftModMobEffects.DOMAIN_AMPLIFICATION.get());
        body.getPersistentData().remove(DA_PAYMENT);
    }

    /** Adapt AIActive2's threat checks and call its native defensive actions. */
    public static boolean handleCombat(VesselBodyEntity body, LivingEntity target,
                                       double distance, boolean visible) {
        if (!idle(body) || healing(body) || stunned(body)) return false;
        if (isBasketActive(body)) return holdPosition(body);
        CompoundTag data = body.getPersistentData();
        int now = body.tickCount;
        if (now < data.getInt(DODGE_UNTIL)) return holdPosition(body);
        if (body.hasEffect(JujutsucraftModMobEffects.GUARD.get())) return holdPosition(body);
        if (!visible) return false;

        if (now % 5 == 0) {
            boolean attack = target.getPersistentData().getDouble("skill") != 0.0D
                    && (target.getPersistentData().getDouble("Damage") > 0.0D
                        || target.getPersistentData().getBoolean("PRESS_Z"));
            boolean rangedThreat = false;
            // Native Sukuna scans an 18-block half-width for enemy projectiles.
            for (Entity other : body.level().getEntities(body, body.getBoundingBox().inflate(18.0D))) {
                if (other instanceof Projectile) {
                    if (DetectEnemyProjectileProcedure.execute(body, other)) {
                        rangedThreat = true;
                        break;
                    }
                } else if (other.getPersistentData().getDouble("Damage") > 0.0D
                        && (other.getPersistentData().getDouble("skill") != 0.0D
                            || other.getType().is(net.minecraft.tags.TagKey.create(
                                net.minecraft.core.registries.Registries.ENTITY_TYPE,
                                new net.minecraft.resources.ResourceLocation("forge", "ranged_ammo"))))
                        && LogicAttackProcedure.execute(body.level(), body, other)) {
                    rangedThreat = true;
                    break;
                }
            }
            boolean threat = rangedThreat || (attack && distance <= 8.0D);
            if (threat) {
                if (rangedThreat || (attack && target.getPersistentData().getDouble("skill") % 100.0D > 2.0D)) {
                    data.putInt(DA_REQUEST, now + 20);
                }
                if (body.onGround() && now >= data.getInt(NEXT_DODGE)
                        && (rangedThreat || body.getRandom().nextFloat() < 0.25F)) {
                    RotateEntityProcedure.execute(target.getX(), target.getY() + target.getBbHeight() * 0.5D,
                            target.getZ(), body);
                    body.getNavigation().stop();
                    data.putBoolean("PRESS_S", true);
                    try { WhenBackStepProcedure.execute(body.level(), body); }
                    finally { data.putBoolean("PRESS_S", false); }
                    data.putInt(NEXT_DODGE, now + 20);
                    data.putInt(DODGE_UNTIL, now + 8);
                    return holdPosition(body);
                }
                if (now >= data.getInt(NEXT_GUARD)
                        && !body.hasEffect(JujutsucraftModMobEffects.COOLDOWN_TIME_GUARD.get())) {
                    StartGuardProcedure.execute(body.level(), body);
                    data.putInt(NEXT_GUARD, now + 20);
                    if (body.hasEffect(JujutsucraftModMobEffects.GUARD.get())) return holdPosition(body);
                }
            }
        }

        if (!body.onGround() && distance > 8.0D && now >= data.getInt(NEXT_JUMP)
                && body.hasEffect(JujutsucraftModMobEffects.DOUBLE_JUMP_EFFECT.get())
                && body.getRandom().nextFloat() < 0.2F) {
            RotateEntityProcedure.execute(target.getX(), target.getY() + target.getBbHeight() * 0.5D,
                    target.getZ(), body);
            try { KeySpaceOnKeyPressedProcedure.execute(body.level(), body.getX(), body.getY(), body.getZ(), body); }
            finally { data.putBoolean("PRESS_SPACE", false); }
            data.putInt(NEXT_JUMP, now + 10);
            return holdPosition(body);
        }
        return false;
    }

    private static boolean holdPosition(VesselBodyEntity body) {
        body.getNavigation().stop();
        body.setSprinting(false);
        return true;
    }
}
