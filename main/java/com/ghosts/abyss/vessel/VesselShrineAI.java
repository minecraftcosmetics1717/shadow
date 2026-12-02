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
    private static final int MAX_CAST_TICKS = 240;
    private static final int RCT_LIMIT = 150; // regular NPC Sukuna has 800 HP in JC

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

    /** Use native domain confirmation, but retain Abyss's open-only lifecycle. */
    public static boolean tryOpenDomain(VesselBodyEntity body, LivingEntity target, double distance) {
        ServerPlayer owner = ownerOf(body);
        if (owner == null || target == null || !target.isAlive()
                || body.getTarget() != target
                || VesselPossession.remainingTicks(body) < 20
                || !canUse(body, owner, MALEVOLENT_SHRINE)
                || body.hasEffect(JujutsucraftModMobEffects.REVERSE_CURSED_TECHNIQUE.get())
                || VesselDefenseAI.isBasketActive(body)
                || !OpenDomainLifecycle.canStartVessel(body)) return false;
        var data = body.getPersistentData();
        double combatTicks = data.getDouble("cnt_target");
        if (target instanceof EightHandledSwordDivergentSilaDivineGeneralMahoragaEntity
                && combatTicks >= 2400.0D && combatTicks <= 3600.0D) {
            data.putBoolean("flag_domain", true);
        }
        if (!LogicConfilmDomainProcedure.execute(body.level(), body.getX(), body.getY(), body.getZ(), body)) return false;
        var vars = owner.getCapability(JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY).orElse(null);
        double cost = AbyssDomainCast.DOMAIN_ACTIVATION_COST;
        if (vars == null || vars.PlayerCursePower + Math.min(0.0D, vars.PlayerCursePowerChange) < cost) return false;
        if (!OpenDomainLifecycle.startVessel(body)) return false;
        if (!spend(owner, cost)) { OpenDomainLifecycle.end(body); return false; }
        body.getPersistentData().putBoolean("abyss_vessel_domain_used", true);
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
        if (!magic) {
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
            for (int i = 0; i < 256 && choice == 0; i++) {
                int slot = 5 + body.getRandom().nextInt(4);
                if (slot == 5 && canUse(body, owner, 105)) choice = 105;
                else if (slot == 6 && cleaveReady && canUse(body, owner, 106)) choice = 106;
                else if (slot == 7 && flameReady && body.getRandom().nextFloat() < 0.05F
                        && canUse(body, owner, DIVINE_FLAME)) choice = DIVINE_FLAME;
            }
        }
        if (choice == 0 || !spend(owner, actualBaseCost(body, choice) * 0.5D)) return false;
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

    /** Called before native entity effect ticking so RCT cannot heal without paying CE. */
    public static void tickHealing(VesselBodyEntity body) {
        ServerPlayer owner = ownerOf(body);
        var rct = JujutsucraftModMobEffects.REVERSE_CURSED_TECHNIQUE.get();
        boolean healing = body.hasEffect(rct);
        var data = body.getPersistentData();
        float ratio = body.getHealth() / Math.max(1.0F, body.getMaxHealth());
        boolean idle = data.getDouble("skill") == 0.0D
                && !body.hasEffect(JujutsucraftModMobEffects.CURSED_TECHNIQUE.get());
        LivingEntity target = body.getTarget();
        boolean hasTarget = target != null && target.isAlive();
        boolean close = hasTarget && GetDistanceProcedure.execute(body) < 8.0D;
        var neutral = body.getEffect(JujutsucraftModMobEffects.NEUTRALIZATION.get());
        boolean exposed = neutral != null && neutral.getAmplifier() >= 1
                && !body.hasEffect(JujutsucraftModMobEffects.DOMAIN_EXPANSION.get());
        double used = data.getDouble("cnt_reverse_lim");
        if (!hasTarget && !healing) {
            used = Math.max(0.0D, used - 0.1D);
            data.putDouble("cnt_reverse_lim", used);
        }
        double wait = Math.min(101.0D, data.getDouble("cnt_reverse_test") + 1.0D);
        data.putDouble("cnt_reverse_test", wait);
        boolean shouldHeal = ratio < 1.0F && (!close || ratio <= 0.5F || exposed);
        if (owner == null || !body.isAlive() || !idle || !shouldHeal || used >= RCT_LIMIT
                || VesselDefenseAI.isBasketActive(body)
                || body.hasEffect(JujutsucraftModMobEffects.DOMAIN_AMPLIFICATION.get())
                || body.hasEffect(JujutsucraftModMobEffects.STUN.get())
                || (!healing && wait <= 100.0D)) {
            if (healing) body.removeEffect(rct);
            data.putBoolean("PRESS_M", false);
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
            data.putDouble("cnt_reverse_test", 0.0D);
            body.removeEffect(JujutsucraftModMobEffects.GUARD.get());
            // Sukuna has advanced RCT (amplifier 1); native effect performs healing and particles.
            body.addEffect(new MobEffectInstance(rct, -1, 1, false, false));
        }
        data.putDouble("cnt_reverse_lim", used + 1.0D);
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
