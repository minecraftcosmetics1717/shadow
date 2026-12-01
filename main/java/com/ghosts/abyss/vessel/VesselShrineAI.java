package com.ghosts.abyss.vessel;

import com.ghosts.abyss.entity.VesselBodyEntity;
import com.ghosts.abyss.domain.OpenDomainLifecycle;
import com.ghosts.abyss.domain.AbyssDomainCast;
import com.ghosts.abyss.technique.TechniqueCooldownManager;
import net.mcreator.jujutsucraft.entity.FlameArrowEntity;
import net.mcreator.jujutsucraft.entity.GojoSatoruEntity;
import net.mcreator.jujutsucraft.entity.JogoEntity;
import net.mcreator.jujutsucraft.entity.EightHandledSwordDivergentSilaDivineGeneralMahoragaEntity;
import net.mcreator.jujutsucraft.init.JujutsucraftModMobEffects;
import net.mcreator.jujutsucraft.network.JujutsucraftModVariables;
import net.mcreator.jujutsucraft.procedures.ResetCounterProcedure;
import net.mcreator.jujutsucraft.procedures.RotateEntityProcedure;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;

/** Stage 5B: native Shrine and Divine Flame execution with shared player resources. */
public final class VesselShrineAI {
    private static final int SHRINE_COOLDOWN = 50;
    public static final int DIVINE_FLAME = 107;
    public static final int MALEVOLENT_SHRINE = 120;
    private static final int FLAME_COOLDOWN = 250;
    // Native AI waits >1200 combat ticks. Shorten that for our 400-tick test session.
    // Restore the native long-fight threshold when final possession durations are balanced.
    private static final int FLAME_TEST_TARGET_TICKS = 60;
    private static final int FLAME_CAST_TIME_BUDGET = 100;
    private static final float FLAME_TEST_CHANCE = 0.25F;
    private static final int MAX_CAST_TICKS = 240;
    private static final float HEAL_START = 0.65F;
    private static final float HEAL_STOP = 0.95F;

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
        return owner != null && owner.isAlive() && owner.isSpectator()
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

    /** Temporary test AI: attempt one open domain against a durable enemy. */
    public static boolean tryOpenDomain(VesselBodyEntity body, LivingEntity target, double distance) {
        ServerPlayer owner = ownerOf(body);
        if (owner == null || target == null || !target.isAlive() || target.getMaxHealth() < 100.0F
                || body.getPersistentData().getDouble("cnt_target") < 60.0D
                || VesselPossession.remainingTicks(body) < 180
                || body.getPersistentData().getBoolean("abyss_vessel_domain_used")
                || distance > 24.0D || !canUse(body, owner, MALEVOLENT_SHRINE)
                || body.hasEffect(JujutsucraftModMobEffects.REVERSE_CURSED_TECHNIQUE.get())
                || VesselDefenseAI.isBasketActive(body)
                || !OpenDomainLifecycle.canStartVessel(body)) return false;
        var vars = owner.getCapability(JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY).orElse(null);
        double cost = AbyssDomainCast.DOMAIN_ACTIVATION_COST;
        if (vars == null || vars.PlayerCursePower + Math.min(0.0D, vars.PlayerCursePowerChange) < cost) return false;
        if (!OpenDomainLifecycle.startVessel(body)) return false;
        if (!spend(owner, cost)) { OpenDomainLifecycle.end(body); return false; }
        body.getPersistentData().putBoolean("abyss_vessel_domain_used", true);
        body.setPossessionSkill(MALEVOLENT_SHRINE);
        body.getNavigation().stop();
        body.setSprinting(false);
        return true;
    }

    private static boolean shouldCastFlame(VesselBodyEntity body, LivingEntity target,
                                           double distance) {
        if (OpenDomainLifecycle.isActive(body.getUUID())) {
            // Native Fuga consumes accumulated Shrine dust and ends the domain on impact.
            return body.getPersistentData().getDouble("dust_amount") > 100.0D
                    && !body.getPersistentData().getBoolean("Failed")
                    && !body.getPersistentData().getBoolean("abyss_vessel_domain_flame_used")
                    && VesselPossession.remainingTicks(body) >= FLAME_CAST_TIME_BUDGET;
        }
        if (target instanceof GojoSatoruEntity || target instanceof JogoEntity
                || target instanceof EightHandledSwordDivergentSilaDivineGeneralMahoragaEntity) return false;
        if (distance < 8.0D || distance >= 48.0D) return false;
        if (body.getPersistentData().getDouble("cnt_target") < FLAME_TEST_TARGET_TICKS) return false;
        // Leave time for the native charge and release before the temporary body disappears.
        if (VesselPossession.remainingTicks(body) < FLAME_CAST_TIME_BUDGET) return false;
        return body.getRandom().nextFloat() < FLAME_TEST_CHANCE;
    }

    /** Adapt native Sukuna's Shrine choices, including ordinary Divine Flame. */
    public static boolean tryCast(VesselBodyEntity body, LivingEntity target, double distance) {
        ServerPlayer owner = ownerOf(body);
        if (owner == null || target == null || !target.isAlive() || distance > 48.0D
                || (target.hasEffect(JujutsucraftModMobEffects.INFINITY_EFFECT.get())
                    && !target.hasEffect(JujutsucraftModMobEffects.NEUTRALIZATION.get()))
                || body.getPersistentData().getDouble("skill") != 0.0D
                || body.hasEffect(JujutsucraftModMobEffects.CURSED_TECHNIQUE.get())
                || body.hasEffect(JujutsucraftModMobEffects.REVERSE_CURSED_TECHNIQUE.get())) return false;

        int choice = 0;
        // Give Furnace priority on an eligible long-range combat decision.
        if (canUse(body, owner, DIVINE_FLAME) && shouldCastFlame(body, target, distance)) {
            choice = DIVINE_FLAME;
        }
        if (choice == 0) {
            // The native AI favors 111/112/113 at their respective distances when using combat skills.
            if (distance < 16.0D && body.getRandom().nextFloat() < 0.5F && canUse(body, owner, 111)) choice = 111;
            if (distance < 10.0D && body.getRandom().nextFloat() < 0.75F && canUse(body, owner, 112)) choice = 112;
            if (distance < 48.0D && body.getRandom().nextFloat() < 0.25F && canUse(body, owner, 113)) choice = 113;
            // Mix regular Shrine slashes into the physical/combination decisions.
            if (body.getRandom().nextFloat() < 0.6F) {
                if (distance <= 5.0D && body.getRandom().nextBoolean() && canUse(body, owner, 106)) choice = 106;
                else if (canUse(body, owner, 105)) choice = 105;
            }
        }
        if (choice == 0 || !spend(owner, actualBaseCost(body, choice) * 0.5D)) return false;
        if (choice == DIVINE_FLAME && OpenDomainLifecycle.isActive(body.getUUID())) {
            body.getPersistentData().putBoolean("abyss_vessel_domain_flame_used", true);
        }
        int cooldown = choice == DIVINE_FLAME ? FLAME_COOLDOWN : SHRINE_COOLDOWN;

        RotateEntityProcedure.execute(target.getX(), target.getY() + target.getBbHeight() * 0.5D,
                target.getZ(), body);
        ResetCounterProcedure.execute(body);
        CompoundTag data = body.getPersistentData();
        data.putDouble("skill", choice);
        data.putDouble("COOLDOWN_TICKS", cooldown);
        data.putBoolean("PRESS_Z", false);
        data.putBoolean("flag_dismantle", false);
        body.setPossessionSkill(choice);
        body.getNavigation().stop();
        body.setSprinting(false);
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

    /** Called before native entity effect ticking so RCT cannot heal without paying CE. */
    public static void tickHealing(VesselBodyEntity body) {
        ServerPlayer owner = ownerOf(body);
        var rct = JujutsucraftModMobEffects.REVERSE_CURSED_TECHNIQUE.get();
        boolean healing = body.hasEffect(rct);
        float ratio = body.getHealth() / Math.max(1.0F, body.getMaxHealth());
        boolean idle = body.getPersistentData().getDouble("skill") == 0.0D
                && !body.hasEffect(JujutsucraftModMobEffects.CURSED_TECHNIQUE.get());
        if (owner == null || !body.isAlive() || !idle || ratio >= HEAL_STOP
                || VesselDefenseAI.isBasketActive(body)
                || body.hasEffect(JujutsucraftModMobEffects.DOMAIN_AMPLIFICATION.get())
                || (!healing && ratio > HEAL_START)) {
            if (healing) body.removeEffect(rct);
            body.getPersistentData().putBoolean("PRESS_M", false);
            return;
        }
        // Native JC RCT charges 10 CE per tick before Sukuna's reduction and fatigue.
        var fatigue = body.getEffect(JujutsucraftModMobEffects.FATIGUE.get());
        int fatigueTicks = fatigue == null ? 0 : fatigue.getDuration();
        double factor = 1.0D + Math.min(Math.max(fatigueTicks, 0) / 600, 10) * 0.4D;
        if (!spend(owner, 5.0D / factor)) {
            if (healing) body.removeEffect(rct);
            body.getPersistentData().putBoolean("PRESS_M", false);
            return;
        }
        body.getPersistentData().putBoolean("PRESS_M", true);
        if (!healing) {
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
        if (owner == null || !isShrineSkill(skill)) return;
        var cooldown = body.getEffect(isCombo(skill) ? JujutsucraftModMobEffects.COOLDOWN_TIME_COMBAT.get()
                : JujutsucraftModMobEffects.COOLDOWN_TIME.get());
        if (cooldown != null && cooldown.getDuration() > 0) {
            TechniqueCooldownManager.startCooldown(owner, skill, cooldown.getDuration());
        }
    }
}
