package com.ghosts.abyss.vessel;

import com.ghosts.abyss.domain.core.AbyssDomainCast;
import com.ghosts.abyss.domain.arena.DomainArenaService;
import com.ghosts.abyss.domain.clash.DomainClash;
import com.ghosts.abyss.domain.core.DomainCooldown;
import com.ghosts.abyss.domain.core.DomainDimension;
import com.ghosts.abyss.domain.core.DomainInstance;
import com.ghosts.abyss.domain.core.DomainInstanceManager;
import com.ghosts.abyss.domain.core.DomainLifecycle;
import com.ghosts.abyss.domain.open.OpenDomainLifecycle;
import com.ghosts.abyss.entity.VesselBodyEntity;
import com.ghosts.abyss.technique.TechniqueCooldownManager;
import net.mcreator.jujutsucraft.init.JujutsucraftModMobEffects;
import net.mcreator.jujutsucraft.network.JujutsucraftModVariables;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;

/** The open Shrine challenges the existing closed arena, never claims a new closed arena. */
public final class VesselDomainClash {
    private static final String CHALLENGER = "abyss_vessel_open_challenger";
    private static final String CONVERTING = "abyss_vessel_open_conversion";
    private static final String PREVIOUS_UNSTABLE = "abyss_vessel_conversion_had_unstable";
    private static final String USED = "abyss_vessel_domain_used";

    private VesselDomainClash() {}

    public static void tick(ServerPlayer owner, VesselBodyEntity body) {
        if (!(body.level() instanceof ServerLevel level) || owner.level() != level
                || !VesselPossession.ownsBody(owner, body) || !body.isAlive()) return;
        var data = body.getPersistentData();
        boolean inside = level.dimension().equals(DomainDimension.ID);
        if (data.getBoolean(CONVERTING)) {
            // DomainLifecycle evacuates the arena (and may recreate this body).
            // Wait until its normal teardown has released the arena before opening Shrine.
            if (DomainInstanceManager.getByOwner(body.getUUID()) != null) return;
            data.putBoolean(CONVERTING, false);
            data.putBoolean(CHALLENGER, false);
            if (!data.getBoolean(PREVIOUS_UNSTABLE)) {
                body.removeEffect(JujutsucraftModMobEffects.UNSTABLE.get());
            }
            data.remove(PREVIOUS_UNSTABLE);
            if (level.dimension().equals(Level.OVERWORLD)
                    && OpenDomainLifecycle.startVessel(body)) {
                body.setPossessionSkill(VesselShrineAI.MALEVOLENT_SHRINE);
                return;
            }
            applyLoss(owner, body);
            return;
        }

        DomainInstance arena = inside ? DomainClash.findInstanceContaining(body.position()) : null;
        if (data.getBoolean(CHALLENGER)) {
            boolean stillParticipating = arena != null && arena.participants.contains(body.getUUID())
                    && body.hasEffect(JujutsucraftModMobEffects.DOMAIN_EXPANSION.get());
            if (!stillParticipating) {
                data.putBoolean(CHALLENGER, false);
                applyLoss(owner, body);
                return;
            }
            if (arena.ownerId.equals(body.getUUID()) && arena.participants.size() == 1) {
                // A sole surviving open caster must not keep the closed barrier.
                data.putBoolean(CONVERTING, true);
                data.putBoolean(PREVIOUS_UNSTABLE, body.hasEffect(JujutsucraftModMobEffects.UNSTABLE.get()));
                VesselShrineAI.discardHeldFlame(body);
                DomainLifecycle.end(body);
            }
            return;
        }

        if (arena == null || arena.ownerId.equals(body.getUUID()) || arena.participants.size() >= 4
                || arena.participants.contains(body.getUUID()) || data.getBoolean(USED)
                || VesselPossession.remainingTicks(body) < 60
                || !arena.ownerEntryConfirmed || DomainCooldown.cannotExpand(body)
                || DomainCooldown.cannotExpand(owner)
                || TechniqueCooldownManager.getPostDomainRemainingTicks(owner) > 0
                || OpenDomainLifecycle.isActive(body.getUUID())
                || body.hasEffect(JujutsucraftModMobEffects.DOMAIN_EXPANSION.get())
                || body.hasEffect(JujutsucraftModMobEffects.CURSED_TECHNIQUE.get())
                || body.hasEffect(JujutsucraftModMobEffects.COOLDOWN_TIME.get())
                || body.hasEffect(JujutsucraftModMobEffects.STUN.get())
                || body.hasEffect(JujutsucraftModMobEffects.REVERSE_CURSED_TECHNIQUE.get())
                || body.hasEffect(JujutsucraftModMobEffects.DOMAIN_AMPLIFICATION.get())
                || data.getDouble("skill") != 0.0D) return;
        LivingEntity opponent = DomainArenaService.findLivingIn(level, arena.ownerId);
        if (opponent == null || !opponent.isAlive()
                || !VesselCombatAI.permitsDomainTarget(body, opponent)) return;
        var vars = owner.getCapability(JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY).orElse(null);
        double cost = AbyssDomainCast.DOMAIN_ACTIVATION_COST;
        if (vars == null || vars.PlayerCursePower + Math.min(0.0D, vars.PlayerCursePowerChange) < cost) return;
        // HWB is a fallback when a domain cannot be cast. Release it only when ready to challenge.
        VesselDefenseAI.releaseBasketForDomain(body);
        data.putDouble("skill_domain", 1.0D);
        data.putBoolean(CHALLENGER, true);
        DomainClash.tryStartClashInDimension(body);
        if (!arena.participants.contains(body.getUUID())
                || !body.hasEffect(JujutsucraftModMobEffects.DOMAIN_EXPANSION.get())) {
            data.putBoolean(CHALLENGER, false);
            return;
        }
        if (!VesselShrineAI.spend(owner, cost)) {
            DomainLifecycle.end(body);
            data.putBoolean(CHALLENGER, false);
            return;
        }
        data.putBoolean(USED, true);
        body.setPossessionSkill(VesselShrineAI.MALEVOLENT_SHRINE);
        body.getNavigation().stop();
        body.setSprinting(false);
    }

    private static void applyLoss(ServerPlayer owner, VesselBodyEntity body) {
        TechniqueCooldownManager.startPostDomainCooldown(owner);
        if (owner.isAlive()) DomainCooldown.apply(owner);
        if (body.isAlive()) DomainCooldown.apply(body);
        if (body.possessionSkill() == VesselShrineAI.MALEVOLENT_SHRINE) body.setPossessionSkill(105);
    }

    /** Called before the body is discarded, including when possession expires during a clash. */
    public static void cancel(ServerPlayer owner, VesselBodyEntity body) {
        var data = body.getPersistentData();
        if (!data.getBoolean(CHALLENGER) && !data.getBoolean(CONVERTING)) return;
        data.putBoolean(CHALLENGER, false);
        data.putBoolean(CONVERTING, false);
        if (!body.isRemoved() && body.level().dimension().equals(DomainDimension.ID)) {
            DomainInstance arena = DomainClash.findInstanceContaining(body.position());
            if (arena != null && arena.participants.contains(body.getUUID())) DomainLifecycle.end(body);
        }
        applyLoss(owner, body);
    }
}
