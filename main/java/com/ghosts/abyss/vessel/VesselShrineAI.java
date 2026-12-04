package com.ghosts.abyss.vessel;

import com.ghosts.abyss.entity.VesselBodyEntity;
import com.ghosts.abyss.domain.open.OpenDomainLifecycle;
import com.ghosts.abyss.domain.core.AbyssDomainCast;
import com.ghosts.abyss.domain.arena.DomainArenaService;
import com.ghosts.abyss.domain.clash.DomainClash;
import com.ghosts.abyss.domain.core.DomainCooldown;
import com.ghosts.abyss.domain.core.DomainDimension;
import com.ghosts.abyss.domain.core.DomainInstance;
import com.ghosts.abyss.technique.TechniqueCooldownManager;
import net.mcreator.jujutsucraft.entity.FlameArrowEntity;
import net.mcreator.jujutsucraft.entity.GojoSatoruEntity;
import net.mcreator.jujutsucraft.entity.JogoEntity;
import net.mcreator.jujutsucraft.entity.EightHandledSwordDivergentSilaDivineGeneralMahoragaEntity;
import net.mcreator.jujutsucraft.init.JujutsucraftModMobEffects;
import net.mcreator.jujutsucraft.network.JujutsucraftModVariables;
import net.mcreator.jujutsucraft.procedures.ResetCounterProcedure;
import net.mcreator.jujutsucraft.procedures.LogicStartProcedure;
import net.mcreator.jujutsucraft.procedures.LogicStartPassiveProcedure;
import net.mcreator.jujutsucraft.procedures.LogicCooldownCombatProcedure;
import net.mcreator.jujutsucraft.procedures.LogicConfilmDomainProcedure;
import net.mcreator.jujutsucraft.procedures.GetDistanceProcedure;
import net.mcreator.jujutsucraft.procedures.RotateEntityProcedure;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;

/** Regular Sukuna combat selection with possession-specific resources. */
public final class VesselShrineAI {
    private static final int SHRINE_COOLDOWN = 50;
    public static final int DIVINE_FLAME = 107;
    public static final int MALEVOLENT_SHRINE = 120;
    private static final int FLAME_COOLDOWN = 250;
    private static final int FLAME_TARGET_TICKS = 1200;
    private static final int FLAME_CAST_TIME_BUDGET = 100;
    private static final int MAX_CAST_TICKS = Integer.MAX_VALUE;
    private static final String JOGO_METEOR_TARGET = "abyss_vessel_jogo_meteor_target";
    private static final String DOMAIN_TARGET = "abyss_vessel_domain_target";
    private static final String DOMAIN_TARGET_TICKS = "abyss_vessel_domain_target_ticks";
    private static final String DOMAIN_REQUEST = "abyss_vessel_domain_requested";
    private static final int MAHORAGA_DOMAIN_TICKS = 20 * 30;
    private static final float MAHORAGA_DOMAIN_HEALTH = 0.5F;
    private static final int RCT_RESTART_TICKS = 101;
    private static final float RCT_PRIORITY_HEALTH = 0.5F;
    private static final float RCT_EMERGENCY_HEALTH = 0.25F;

    private VesselShrineAI() {}

    public static boolean isShrineSkill(int skill) {
        return skill == 105 || skill == 106 || skill == DIVINE_FLAME
                || skill == 111 || skill == 112 || skill == 113;
    }

    public static int baseCost(int skill) {
        if (skill == MALEVOLENT_SHRINE) return (int) AbyssDomainCast.DOMAIN_ACTIVATION_COST;
        if (skill == DIVINE_FLAME) return 500;
        return skill == 106 ? 200 : isShrineSkill(skill) ? 100 : 0;
    }

    public static boolean isCombo(int skill) {
        return skill >= 111 && skill <= 113;
    }

    static ServerPlayer ownerOf(VesselBodyEntity body) {
        if (!(body.level() instanceof ServerLevel level)) return null;
        ServerPlayer owner = body.vesselOwner().map(level.getServer().getPlayerList()::getPlayer).orElse(null);
        return owner != null && owner.isAlive() && VesselPossession.ownsBody(owner, body)
                && owner.level() == body.level() && VesselPossession.isActive(owner) ? owner : null;
    }

    static boolean spend(ServerPlayer owner, double amount) {
        var vars = owner.getCapability(JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY).orElse(null);
        if (vars == null) return false;
        // Match JC's 50% Sukuna reduction without attaching its native effect to the spectator.
        if (vars.PlayerCursePower + Math.min(0.0D, vars.PlayerCursePowerChange) < amount) return false;
        vars.PlayerCursePower = Math.max(0.0D, vars.PlayerCursePower - amount);
        vars.syncPlayerVariables(owner);
        return true;
    }

    private static boolean canUse(VesselBodyEntity body, ServerPlayer owner, int skill) {
        if (TechniqueCooldownManager.isOnCooldown(owner, skill)) return false;
        var vars = owner.getCapability(JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY).orElse(null);
        double cost = actualBaseCost(body, skill) * (skill == MALEVOLENT_SHRINE ? 1.0D : 0.5D);
        if (vars == null || vars.PlayerCursePower + Math.min(0.0D, vars.PlayerCursePowerChange) < cost) return false;
        if (isCombo(skill)) {
            var cooldown = body.getEffect(JujutsucraftModMobEffects.COOLDOWN_TIME_COMBAT.get());
            if (cooldown != null) return false;
        } else if (body.hasEffect(JujutsucraftModMobEffects.COOLDOWN_TIME.get())
                || TechniqueCooldownManager.getPostDomainRemainingTicks(owner) > 0
                || owner.hasEffect(JujutsucraftModMobEffects.UNSTABLE.get())
                || owner.hasEffect(JujutsucraftModMobEffects.BRAIN_DAMAGE.get())) return false;
        if (body.hasEffect(JujutsucraftModMobEffects.UNSTABLE.get())
                || body.hasEffect(JujutsucraftModMobEffects.BRAIN_DAMAGE.get())
                || body.hasEffect(JujutsucraftModMobEffects.DOMAIN_AMPLIFICATION.get())) return false;
        return true;
    }

    /** The actual CE cost, including native domain-enhanced Furnace. */
    public static int actualBaseCost(VesselBodyEntity body, int skill) {
        if (skill == DIVINE_FLAME && body.hasEffect(JujutsucraftModMobEffects.DOMAIN_EXPANSION.get())) return 1000;
        return baseCost(skill);
    }

    private static void clearDomainRequest(CompoundTag data) {
        data.remove(DOMAIN_REQUEST);
        data.remove(DOMAIN_TARGET);
        data.remove(DOMAIN_TARGET_TICKS);
    }

    private static boolean canAffordDomain(ServerPlayer owner) {
        if (owner == null) return false;
        var vars = owner.getCapability(JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY).orElse(null);
        return vars != null && vars.PlayerCursePower + Math.min(0.0D, vars.PlayerCursePowerChange)
                >= AbyssDomainCast.DOMAIN_ACTIVATION_COST;
    }

    private static boolean domainSessionAvailable(VesselBodyEntity body, ServerPlayer owner) {
        return owner != null && body.isAlive()
                && !body.getPersistentData().getBoolean("abyss_vessel_domain_used")
                && VesselPossession.remainingTicks(body) >= 60
                && !body.hasEffect(JujutsucraftModMobEffects.DOMAIN_EXPANSION.get())
                && !OpenDomainLifecycle.isActive(body.getUUID())
                && !DomainCooldown.cannotExpand(body) && !DomainCooldown.cannotExpand(owner)
                && TechniqueCooldownManager.getPostDomainRemainingTicks(owner) == 0
                && canAffordDomain(owner);
    }

    private static boolean withinNativeDomainRange(VesselBodyEntity body) {
        return GetDistanceProcedure.execute(body)
                <= JujutsucraftModVariables.MapVariables.get(body.level()).DomainExpansionRadius - 4.0D;
    }

    private static boolean canPrepareOpen(VesselBodyEntity body, ServerPlayer owner, LivingEntity target) {
        return target != null && target.isAlive() && body.getTarget() == target
                && domainSessionAvailable(body, owner)
                && !VesselDefenseAI.isBasketActive(body)
                && withinNativeDomainRange(body)
                && OpenDomainLifecycle.canStartVessel(body);
    }

    /** Track the engagement independently of JC counters and observe requests even during attacks. */
    static void observeDomainRequest(VesselBodyEntity body, ServerPlayer owner, LivingEntity target) {
        var data = body.getPersistentData();
        if (target == null || !target.isAlive() || data.getBoolean("abyss_vessel_domain_used")) {
            clearDomainRequest(data);
            return;
        }
        if (!data.hasUUID(DOMAIN_TARGET) || !data.getUUID(DOMAIN_TARGET).equals(target.getUUID())) {
            clearDomainRequest(data);
            data.putUUID(DOMAIN_TARGET, target.getUUID());
        }
        int ticks = Math.min(MAHORAGA_DOMAIN_TICKS, data.getInt(DOMAIN_TARGET_TICKS) + 1);
        data.putInt(DOMAIN_TARGET_TICKS, ticks);
        if (target instanceof EightHandledSwordDivergentSilaDivineGeneralMahoragaEntity
                && (ticks >= MAHORAGA_DOMAIN_TICKS || healthRatio(body) <= MAHORAGA_DOMAIN_HEALTH)) {
            data.putBoolean(DOMAIN_REQUEST, true);
        }
        // Enemy domain casting is also a native reason to request an expansion.
        double targetSkill = target.getPersistentData().getDouble("skill");
        if (target.getPersistentData().getDouble("select") != 0.0D || targetSkill % 100.0D == 20.0D
                || target.hasEffect(JujutsucraftModMobEffects.DOMAIN_EXPANSION.get())
                || body.hasEffect(JujutsucraftModMobEffects.NEUTRALIZATION.get())) {
            // Confirm with native logic so special effects alone do not invent an activation.
            if (canPrepareOpen(body, owner, target)
                    && LogicConfilmDomainProcedure.execute(body.level(), body.getX(), body.getY(), body.getZ(), body)) {
                data.putBoolean(DOMAIN_REQUEST, true);
            }
        }
    }

    /** Latch ordinary native approval as soon as the vessel is idle, even during its cooldown. */
    static void observeIdleDomainRequest(VesselBodyEntity body, ServerPlayer owner, LivingEntity target) {
        var data = body.getPersistentData();
        if (!data.getBoolean(DOMAIN_REQUEST) && data.getDouble("skill") == 0.0D
                && !body.hasEffect(JujutsucraftModMobEffects.CURSED_TECHNIQUE.get())
                && canPrepareOpen(body, owner, target)
                && LogicConfilmDomainProcedure.execute(body.level(), body.getX(), body.getY(), body.getZ(), body)) {
            data.putBoolean(DOMAIN_REQUEST, true);
        }
    }

    /** Same durable gates as VesselDomainClash; its existing tick still owns the actual challenge. */
    private static boolean canPrepareClosedClash(VesselBodyEntity body, ServerPlayer owner) {
        if (!(body.level() instanceof ServerLevel level) || !level.dimension().equals(DomainDimension.ID)
                || !domainSessionAvailable(body, owner)) return false;
        DomainInstance arena = DomainClash.findInstanceContaining(body.position());
        if (arena == null || arena.ownerId.equals(body.getUUID()) || arena.participants.size() >= 4
                || arena.participants.contains(body.getUUID()) || !arena.ownerEntryConfirmed) return false;
        LivingEntity opponent = DomainArenaService.findLivingIn(level, arena.ownerId);
        return opponent != null && opponent.isAlive() && VesselCombatAI.permitsDomainTarget(body, opponent);
    }

    /** Only reserve a cast while it is feasible; otherwise resume ordinary combat/pursuit. */
    static boolean isPreparingDomain(VesselBodyEntity body, ServerPlayer owner) {
        var data = body.getPersistentData();
        LivingEntity target = body.getTarget();
        return canPrepareClosedClash(body, owner)
                || (target != null && data.getBoolean(DOMAIN_REQUEST) && data.hasUUID(DOMAIN_TARGET)
                && data.getUUID(DOMAIN_TARGET).equals(target.getUUID()) && canPrepareOpen(body, owner, target));
    }

    /** Do not begin non-emergency RCT on the exact tick an available domain could start. */
    private static boolean domainTakesHealingPriority(VesselBodyEntity body, ServerPlayer owner) {
        if (healthRatio(body) <= RCT_EMERGENCY_HEALTH || !isPreparingDomain(body, owner)
                || body.hasEffect(JujutsucraftModMobEffects.COOLDOWN_TIME.get())
                || body.hasEffect(JujutsucraftModMobEffects.STUN.get())) return false;
        return body.level().dimension().equals(DomainDimension.ID)
                || !TechniqueCooldownManager.isOnCooldown(owner, MALEVOLENT_SHRINE);
    }

    /** Use native domain confirmation, but retain Abyss's open-only lifecycle. */
    public static boolean tryOpenDomain(VesselBodyEntity body, LivingEntity target, double distance) {
        ServerPlayer owner = ownerOf(body);
        if (owner == null || target == null || !target.isAlive()
                || body.getTarget() != target
                || body.getPersistentData().getBoolean("abyss_vessel_domain_used")
                || VesselPossession.remainingTicks(body) < 60
                || body.getPersistentData().getDouble("skill") != 0.0D
                || body.hasEffect(JujutsucraftModMobEffects.CURSED_TECHNIQUE.get())
                || body.hasEffect(JujutsucraftModMobEffects.STUN.get())
                || !canUse(body, owner, MALEVOLENT_SHRINE)
                || body.hasEffect(JujutsucraftModMobEffects.REVERSE_CURSED_TECHNIQUE.get())
                || VesselDefenseAI.isBasketActive(body)
                || !OpenDomainLifecycle.canStartVessel(body)) return false;
        var data = body.getPersistentData();
        // Translate our persistent, target-bound request into JC's one-shot flag only for this check.
        boolean requested = data.getBoolean(DOMAIN_REQUEST) && data.hasUUID(DOMAIN_TARGET)
                && data.getUUID(DOMAIN_TARGET).equals(target.getUUID());
        if (requested) data.putBoolean("flag_domain", true);
        boolean confirmed = LogicConfilmDomainProcedure.execute(body.level(), body.getX(), body.getY(), body.getZ(), body);
        if (requested) data.putBoolean("flag_domain", false);
        if (!confirmed) return false;
        var vars = owner.getCapability(JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY).orElse(null);
        double cost = AbyssDomainCast.DOMAIN_ACTIVATION_COST;
        if (vars == null || vars.PlayerCursePower + Math.min(0.0D, vars.PlayerCursePowerChange) < cost) return false;
        if (!OpenDomainLifecycle.startVessel(body)) return false;
        if (!spend(owner, cost)) { OpenDomainLifecycle.end(body); return false; }
        body.getPersistentData().putBoolean("abyss_vessel_domain_used", true);
        clearDomainRequest(data);
        body.getPersistentData().putBoolean("abyss_vessel_domain_flame_used", false);
        body.setPossessionSkill(MALEVOLENT_SHRINE);
        body.getNavigation().stop();
        body.setSprinting(false);
        return true;
    }

    private static boolean domainFlameReady(VesselBodyEntity body, LivingEntity target) {
        var effect = body.getEffect(JujutsucraftModMobEffects.DOMAIN_EXPANSION.get());
        var data = body.getPersistentData();
        return OpenDomainLifecycle.isActive(body.getUUID()) && effect != null
                && effect.getAmplifier() > 0 && data.getDouble("dust_amount") > 100.0D
                && !data.getBoolean("Failed") && !data.getBoolean("abyss_vessel_domain_flame_used")
                && (effect.getDuration() < 1200 || target instanceof EightHandledSwordDivergentSilaDivineGeneralMahoragaEntity)
                && VesselPossession.remainingTicks(body) >= FLAME_CAST_TIME_BUDGET;
    }

    private static boolean normalFlameReady(VesselBodyEntity body, LivingEntity target, double distance) {
        return !(target instanceof JogoEntity)
                && (!(target instanceof EightHandledSwordDivergentSilaDivineGeneralMahoragaEntity)
                    || body.getPersistentData().getBoolean("abyss_vessel_domain_flame_used"))
                && distance >= 8.0D
                && body.getPersistentData().getDouble("cnt_target") > FLAME_TARGET_TICKS
                && VesselPossession.remainingTicks(body) >= FLAME_CAST_TIME_BUDGET;
    }

    /** Remember Meteor only for the current Jogo; never carry a scripted response to another target. */
    static void observeJogoMeteor(VesselBodyEntity body, LivingEntity target) {
        var data = body.getPersistentData();
        if (!(target instanceof JogoEntity) || !target.isAlive()) {
            data.remove(JOGO_METEOR_TARGET);
            return;
        }
        if (data.hasUUID(JOGO_METEOR_TARGET) && !data.getUUID(JOGO_METEOR_TARGET).equals(target.getUUID())) {
            data.remove(JOGO_METEOR_TARGET);
        }
        if (target.getPersistentData().getDouble("skill") == 415.0D) {
            data.putUUID(JOGO_METEOR_TARGET, target.getUUID());
        }
    }

    static boolean hasJogoResponse(VesselBodyEntity body, LivingEntity target) {
        var data = body.getPersistentData();
        return target instanceof JogoEntity && target.isAlive() && data.hasUUID(JOGO_METEOR_TARGET)
                && data.getUUID(JOGO_METEOR_TARGET).equals(target.getUUID());
    }

    private static boolean jogoFlameReady(VesselBodyEntity body, LivingEntity target, double distance) {
        if (!hasJogoResponse(body, target) || distance >= 32.0D
                || target.getPersistentData().getDouble("skill") == 415.0D
                || VesselPossession.remainingTicks(body) < FLAME_CAST_TIME_BUDGET) return false;
        var cooldown = target.getEffect(JujutsucraftModMobEffects.COOLDOWN_TIME.get());
        var unstable = target.getEffect(JujutsucraftModMobEffects.UNSTABLE.get());
        return (cooldown == null || cooldown.getDuration() <= 20)
                && (unstable == null || unstable.getDuration() <= 20);
    }

    /** Regular Sukuna's technique branches, with owner CE/cooldown and open-domain integration. */
    public static boolean tryCast(VesselBodyEntity body, LivingEntity target, double distance) {
        ServerPlayer owner = ownerOf(body);
        if (owner == null || target == null || !target.isAlive()
                || body.getPersistentData().getDouble("skill") != 0.0D
                || body.hasEffect(JujutsucraftModMobEffects.CURSED_TECHNIQUE.get())
                || body.hasEffect(JujutsucraftModMobEffects.REVERSE_CURSED_TECHNIQUE.get())) return false;

        boolean infinity = target.hasEffect(JujutsucraftModMobEffects.INFINITY_EFFECT.get());
        boolean magic = LogicStartProcedure.execute(body)
                && TechniqueCooldownManager.getPostDomainRemainingTicks(owner) == 0
                && !owner.hasEffect(JujutsucraftModMobEffects.UNSTABLE.get())
                && !owner.hasEffect(JujutsucraftModMobEffects.BRAIN_DAMAGE.get())
                && distance < 48.0D
                && (!infinity || body.getRandom().nextFloat() > 0.75F);
        int choice = 0;
        if (hasJogoResponse(body, target)) {
            if (!magic || !jogoFlameReady(body, target, distance) || !canUse(body, owner, DIVINE_FLAME)) return false;
            choice = DIVINE_FLAME;
        } else if (!magic) {
            // Native physical branch: combo selection precedes CalculateAttack.
            if (!infinity && !LogicCooldownCombatProcedure.execute(body)) {
                body.removeEffect(JujutsucraftModMobEffects.DOMAIN_AMPLIFICATION.get());
                if (LogicStartPassiveProcedure.execute(body)) {
                    if (distance < 16.0D && body.getRandom().nextFloat() < 0.5F && canUse(body, owner, 111)) choice = 111;
                    if (distance < 10.0D && body.getRandom().nextFloat() < 0.75F && canUse(body, owner, 112)) choice = 112;
                    if (distance < 48.0D && body.getRandom().nextFloat() < 0.25F && canUse(body, owner, 113)) choice = 113;
                }
            }
        } else if (domainFlameReady(body, target) && canUse(body, owner, DIVINE_FLAME)) {
            choice = DIVINE_FLAME;
        } else if (!infinity) {
            // JC rerolls slots 5..8, rejecting moves whose context does not fit.
            // Unlike NPCs, the vessel must also respect the owner's individual timers.
            boolean mahoraga = target instanceof EightHandledSwordDivergentSilaDivineGeneralMahoragaEntity;
            boolean flameReady = normalFlameReady(body, target, distance);
            boolean cleaveReady = !mahoraga && !(target instanceof GojoSatoruEntity) && distance <= 5.0D;
            // Equivalent to JC's repeated random rolls, conditioned on an eligible result.
            // Native slots 5 and 6 have equal weight; slot 7 succeeds on 5% of its rolls.
            int dismantleWeight = canUse(body, owner, 105) ? 20 : 0;
            int cleaveWeight = cleaveReady && canUse(body, owner, 106) ? 20 : 0;
            int flameWeight = flameReady && canUse(body, owner, DIVINE_FLAME) ? 1 : 0;
            int total = dismantleWeight + cleaveWeight + flameWeight;
            if (total > 0) {
                int roll = body.getRandom().nextInt(total);
                if (roll < dismantleWeight) choice = 105;
                else if (roll < dismantleWeight + cleaveWeight) choice = 106;
                else choice = DIVINE_FLAME;
            }
        }
        if (choice == 0 || !spend(owner, actualBaseCost(body, choice) * 0.5D)) return false;
        if (choice == DIVINE_FLAME && hasJogoResponse(body, target)) {
            body.getPersistentData().remove(JOGO_METEOR_TARGET);
        }
        if (choice == DIVINE_FLAME && OpenDomainLifecycle.isActive(body.getUUID())) {
            body.getPersistentData().putBoolean("abyss_vessel_domain_flame_used", true);
        }
        int cooldown = choice == DIVINE_FLAME ? FLAME_COOLDOWN : choice == 106 ? 100 : SHRINE_COOLDOWN;

        RotateEntityProcedure.execute(target.getX(), target.getY() + target.getBbHeight() * 0.5D,
                target.getZ(), body);
        ResetCounterProcedure.execute(body);
        CompoundTag data = body.getPersistentData();
        data.putDouble("skill", choice);
        data.putDouble("COOLDOWN_TICKS", cooldown);
        data.putBoolean("PRESS_Z", false);
        data.putBoolean("flag_dismantle", false);
        body.setPossessionSkill(choice);
        body.addEffect(new MobEffectInstance(isCombo(choice)
                ? JujutsucraftModMobEffects.COOLDOWN_TIME_COMBAT.get()
                : JujutsucraftModMobEffects.COOLDOWN_TIME.get(), cooldown, 0, false, false));
        body.addEffect(new MobEffectInstance(JujutsucraftModMobEffects.CURSED_TECHNIQUE.get(),
                MAX_CAST_TICKS, 0, false, false));
        TechniqueCooldownManager.startCooldown(owner, choice, cooldown);
        return true;
    }

    /** A cancelled charge must not release its held arrow when the caster disappears. */
    public static void discardHeldFlame(VesselBodyEntity body) {
        if (!(body.level() instanceof ServerLevel level)) return;
        String ownerId = body.getUUID().toString();
        for (FlameArrowEntity arrow : level.getEntitiesOfClass(FlameArrowEntity.class,
                body.getBoundingBox().inflate(16.0D), e ->
                        ownerId.equals(e.getPersistentData().getString("OWNER_UUID"))
                        && !e.getEntityData().get(FlameArrowEntity.DATA_sync))) {
            arrow.discard();
        }
    }

    private static float healthRatio(VesselBodyEntity body) {
        return body.getHealth() / Math.max(1.0F, body.getMaxHealth());
    }

    private static double healingCost(VesselBodyEntity body) {
        // Preserve JC fatigue and Sukuna's 50% reduction.
        var fatigue = body.getEffect(JujutsucraftModMobEffects.FATIGUE.get());
        int fatigueTicks = fatigue == null ? 0 : fatigue.getDuration();
        double factor = 1.0D + Math.min(Math.max(fatigueTicks, 0) / 600, 10) * 0.4D;
        return 5.0D / factor;
    }

    private static boolean canPayHealing(VesselBodyEntity body, ServerPlayer owner) {
        if (owner == null) return false;
        var vars = owner.getCapability(JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY).orElse(null);
        return vars != null && vars.PlayerCursePower + Math.min(0.0D, vars.PlayerCursePowerChange)
                >= healingCost(body);
    }

    private static boolean healingEligible(VesselBodyEntity body, ServerPlayer owner) {
        return owner != null && body.isAlive() && healthRatio(body) < 1.0F
                && body.getPersistentData().getDouble("skill") == 0.0D
                && !body.hasEffect(JujutsucraftModMobEffects.CURSED_TECHNIQUE.get())
                && !VesselDefenseAI.isBasketActive(body)
                && !body.hasEffect(JujutsucraftModMobEffects.STUN.get());
    }

    private static boolean wantsToStartHealing(VesselBodyEntity body, double wait) {
        float ratio = healthRatio(body);
        if (ratio <= RCT_EMERGENCY_HEALTH) return true;
        if (wait < RCT_RESTART_TICKS) return false;
        if (ratio <= RCT_PRIORITY_HEALTH) return true;
        LivingEntity target = body.getTarget();
        boolean close = target != null && target.isAlive() && GetDistanceProcedure.execute(body) < 8.0D;
        var neutral = body.getEffect(JujutsucraftModMobEffects.NEUTRALIZATION.get());
        boolean exposed = neutral != null && neutral.getAmplifier() >= 1
                && !body.hasEffect(JujutsucraftModMobEffects.DOMAIN_EXPANSION.get());
        return !close || exposed;
    }

    /** Read-only prediction of the next pre-effect healing tick; does not spend CE. */
    static boolean willStartHealing(VesselBodyEntity body, ServerPlayer owner) {
        return !body.hasEffect(JujutsucraftModMobEffects.REVERSE_CURSED_TECHNIQUE.get())
                && healingEligible(body, owner) && canPayHealing(body, owner)
                && !domainTakesHealingPriority(body, owner)
                && wantsToStartHealing(body, body.getPersistentData().getDouble("cnt_reverse_test") + 1.0D);
    }

    /** Do not queue another attack just as a low-health vessel becomes ready to heal. */
    static boolean prioritizeHealing(VesselBodyEntity body, ServerPlayer owner) {
        return healthRatio(body) <= RCT_PRIORITY_HEALTH && willStartHealing(body, owner);
    }

    /** Called before native entity effect ticking so RCT cannot heal without paying CE. */
    public static void tickHealing(VesselBodyEntity body) {
        ServerPlayer owner = ownerOf(body);
        var rct = JujutsucraftModMobEffects.REVERSE_CURSED_TECHNIQUE.get();
        boolean healing = body.hasEffect(rct);
        var data = body.getPersistentData();
        double wait = Math.min(RCT_RESTART_TICKS, data.getDouble("cnt_reverse_test") + 1.0D);
        data.putDouble("cnt_reverse_test", wait);
        // No NPC lifetime healing budget: the owner's CE is the vessel's limit.
        if (!healingEligible(body, owner) || (!healing && (!wantsToStartHealing(body, wait)
                || domainTakesHealingPriority(body, owner))) || !spend(owner, healingCost(body))) {
            if (healing) body.removeEffect(rct);
            data.putBoolean("PRESS_M", false);
            return;
        }
        // Switch only after a successful payment; failed RCT attempts leave DA available.
        VesselDefenseAI.stopAmplification(body);
        data.putBoolean("PRESS_M", true);
        if (!healing) {
            data.putDouble("cnt_reverse_test", 0.0D);
            body.removeEffect(JujutsucraftModMobEffects.GUARD.get());
            // Sukuna has advanced RCT (amplifier 1); native effect performs healing and particles.
            body.addEffect(new MobEffectInstance(rct, -1, 1, false, false));
        }
        body.getNavigation().stop();
        body.setSprinting(false);
    }

    /** Native procedures can refresh their own cooldown during execution. Mirror the real duration. */
    public static void syncCooldown(VesselBodyEntity body) {
        ServerPlayer owner = ownerOf(body);
        int skill = body.possessionSkill();
        if (owner == null || !isShrineSkill(skill)
                || (int) body.getPersistentData().getDouble("skill") != skill) return;
        var cooldown = body.getEffect(isCombo(skill) ? JujutsucraftModMobEffects.COOLDOWN_TIME_COMBAT.get()
                : JujutsucraftModMobEffects.COOLDOWN_TIME.get());
        if (cooldown != null && cooldown.getDuration() > 0) {
            TechniqueCooldownManager.startCooldown(owner, skill, cooldown.getDuration());
        }
    }
}
