package com.ghosts.abyss.domain.clash;

import com.ghosts.abyss.domain.DomainDecorations;
import com.ghosts.abyss.domain.arena.DomainArenaBuilder;
import com.ghosts.abyss.domain.arena.DomainArenaService;
import com.ghosts.abyss.domain.core.DomainCooldown;
import com.ghosts.abyss.domain.core.DomainDimension;
import com.ghosts.abyss.domain.core.DomainEvents;
import com.ghosts.abyss.domain.core.DomainInstance;
import com.ghosts.abyss.domain.core.DomainInstanceManager;
import com.ghosts.abyss.domain.core.DomainLifecycle;
import com.ghosts.abyss.network.ModNetwork;
import com.ghosts.abyss.network.PacketBoostDomainSky;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public final class DomainClashController {
    private DomainClashController() {}

    public static void boostSkyForArena(ServerLevel level, DomainInstance inst) {
        if (level == null || inst == null) return;
        double radius = DomainDimension.OUTER_RADIUS + 32.0D;
        double radiusSq = radius * radius;
        double cx = inst.arenaCenter.getX() + 0.5D;
        double cy = inst.arenaCenter.getY();
        double cz = inst.arenaCenter.getZ() + 0.5D;
        for (ServerPlayer player : level.players()) {
            if (player.distanceToSqr(cx, cy, cz) > radiusSq) continue;
            ModNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new PacketBoostDomainSky());
        }
    }

    // Existing arena territory visuals and smoothing are unchanged.
    private static final double MAX_ADVANTAGE = .18D;
    private static final double SMOOTHING = .008D;
    private static final Map<Integer, ClashState> STATES = new HashMap<>();

    private static final class CasterState {
        final ClashIntegrity integrity = new ClashIntegrity();
        LivingEntity entity;
        long lastTick = Long.MIN_VALUE;
        void update(LivingEntity current, long tick) {
            if (entity != current || lastTick != tick - 1L) {
                integrity.rebaseline(current.getHealth());
            } else {
                integrity.sample(current.getHealth());
            }
            entity = current;
            lastTick = tick;
        }
    }

    private static final class ClashState {
        final DomainInstance instance;
        final Map<UUID, Double> influence = new HashMap<>();
        final Map<UUID, CasterState> damage = new HashMap<>();
        ClashState(DomainInstance instance) { this.instance = instance; }
    }

    public static void reset(int slot) {
        STATES.remove(slot);
        DomainClashVisuals.reset(slot);
    }

    public static void tick(ServerLevel level) {
        if (level == null) return;
        Set<Integer> present = new HashSet<>();
        long tick = level.getGameTime();
        MobEffect domainEffect = ForgeRegistries.MOB_EFFECTS.getValue(DomainEvents.DOMAIN_EFFECT_ID);
        if (domainEffect == null) return;

        for (int slot = 0; slot < DomainDimension.MAX_SLOTS; slot++) {
            DomainInstance inst = DomainInstanceManager.getBySlot(slot);
            if (inst == null) continue;
            present.add(slot);
            ClashState state = STATES.get(slot);
            if (state != null && state.instance != inst) {
                reset(slot);
                state = null;
            }

            List<DomainClashParticipants.Participant> active = new ArrayList<>();
            Map<UUID, LivingEntity> casters = new HashMap<>();
            List<UUID> inactiveIds = new ArrayList<>();
            boolean incomplete = !inst.ownerEntryConfirmed;

            for (DomainClashParticipants.Participant p : inst.participants.all()) {
                LivingEntity entity = DomainArenaService.findLivingIn(level, p.entityId);
                boolean owner = p.entityId.equals(inst.ownerId);
                // A participant in transit or temporarily unloaded is not a defeated caster.
                if (entity == null || entity.getPersistentData().getBoolean("abyss_domain_transferring")) {
                    incomplete = true;
                    continue;
                }
                if (owner) {
                    if (!entity.isAlive() || !entity.hasEffect(domainEffect)) {
                        incomplete = true;
                        continue;
                    }
                } else if (!entity.isAlive()
                        || entity.getPersistentData().getBoolean("DomainDefeated")
                        || !entity.getPersistentData().getBoolean("abyss_domain_clashing")
                        || !entity.hasEffect(domainEffect)) {
                    inactiveIds.add(p.entityId);
                    continue;
                }
                active.add(p);
                casters.put(p.entityId, entity);
            }

            for (UUID id : inactiveIds) inst.participants.remove(id);
            if (!inactiveIds.isEmpty()) DomainDecorations.sync(level, inst);
            if (state != null) {
                state.damage.keySet().removeIf(id -> !inst.participants.contains(id));
                state.influence.keySet().removeIf(id -> !inst.participants.contains(id));
            }

            if (inst.participants.size() < 2) {
                LivingEntity survivor = casters.get(inst.ownerId);
                if (survivor != null) survivor.getPersistentData().putBoolean("abyss_domain_clash_active", false);
                DomainClashTimer.resumeAfterClash(level, inst);
                // DomainLifecycle may already have rebuilt and reset this slot.
                if (state != null && inst.participants.size() == 1 && !incomplete) {
                    DomainClashVisuals.reset(slot);
                    DomainDecorations.clear(level, inst);
                    DomainArenaBuilder.rebuildAfterClash(level, inst.arenaCenter, inst.skillDomain);
                    DomainDecorations.spawn(level, inst);
                }
                STATES.remove(slot);
                continue;
            }

            if (active.size() >= 2 || inst.clashTimerPaused) {
                DomainClashTimer.pauseDuringClash(level, inst, casters);
            }
            if (active.size() < 2) {
                if (state != null) {
                    for (CasterState cs : state.damage.values()) cs.integrity.resetPressure();
                }
                continue;
            }
            if (state == null) {
                state = new ClashState(inst);
                STATES.put(slot, state);
                boostSkyForArena(level, inst);
            }

            Set<UUID> activeIds = new HashSet<>();
            Map<UUID, Double> powers = new HashMap<>();
            Map<UUID, Double> integrities = new HashMap<>();
            double totalPower = 0D;
            for (DomainClashParticipants.Participant p : active) {
                activeIds.add(p.entityId);
                LivingEntity entity = casters.get(p.entityId);
                CasterState cs = state.damage.computeIfAbsent(p.entityId, id -> new CasterState());
                cs.update(entity, tick);
                double integrity = cs.integrity.integrity(entity.getMaxHealth());
                double power = basePower(entity, p.skillDomain) * integrity;
                integrities.put(p.entityId, integrity);
                powers.put(p.entityId, power);
                totalPower += power;
                entity.getPersistentData().putBoolean("abyss_domain_clash_active", true);
            }
            // Do not accumulate a defeat timer while a caster is unavailable.
            if (incomplete || active.size() != inst.participants.size()) {
                for (CasterState cs : state.damage.values()) cs.integrity.resetPressure();
                continue;
            }

            // Evaluate every caster from the same snapshot before mutating the arena.
            List<UUID> losers = new ArrayList<>();
            for (DomainClashParticipants.Participant p : active) {
                double strongestOpponent = 0D;
                for (Map.Entry<UUID, Double> opponent : powers.entrySet()) {
                    if (!opponent.getKey().equals(p.entityId)) {
                        strongestOpponent = Math.max(strongestOpponent, opponent.getValue());
                    }
                }
                if (state.damage.get(p.entityId).integrity.shouldCollapse(
                        integrities.get(p.entityId), powers.get(p.entityId), strongestOpponent)) {
                    losers.add(p.entityId);
                }
            }

            if (!losers.isEmpty()) {
                // Remove defeated challengers first so ownership cannot pass to a
                // simultaneously defeated caster. If everyone loses, owner ends last.
                UUID previousOwner = inst.ownerId;
                losers.sort((a, b) -> Boolean.compare(a.equals(previousOwner), b.equals(previousOwner)));
                for (UUID id : losers) {
                    if (DomainInstanceManager.getBySlot(slot) != inst || !inst.participants.contains(id)) continue;
                    LivingEntity loser = casters.get(id);
                    if (loser == null || !loser.isAlive()) continue;
                    // Existing lifecycle handles effect removal, arena transfer,
                    // ownership, cooldowns, decorations, and final evacuation.
                    // No additional sound is played.
                    DomainLifecycle.end(loser);
                    DomainCooldown.apply(loser);
                    loser.getPersistentData().putBoolean("abyss_domain_clash_active", false);
                    state.damage.remove(id);
                    state.influence.remove(id);
                }
                if (DomainInstanceManager.getBySlot(slot) == inst && inst.participants.size() == 1) {
                    LivingEntity survivor = DomainArenaService.findLivingIn(level, inst.ownerId);
                    if (survivor != null) survivor.getPersistentData().putBoolean("abyss_domain_clash_active", false);
                    DomainClashTimer.resumeAfterClash(level, inst);
                    STATES.remove(slot);
                }
                continue;
            }

            state.influence.keySet().removeIf(id -> !activeIds.contains(id));
            double averagePower = totalPower / active.size();
            for (DomainClashParticipants.Participant p : active) {
                double power = powers.get(p.entityId);
                double advantage = (power - averagePower) / Math.max(10D, averagePower);
                double target = Math.max(-MAX_ADVANTAGE, Math.min(MAX_ADVANTAGE, advantage * .25D));
                double current = state.influence.getOrDefault(p.entityId, 0D);
                state.influence.put(p.entityId, current + (target - current) * SMOOTHING);
            }
            DomainClashVisuals.update(level, inst, active, state.influence);
        }
        STATES.keySet().removeIf(slot -> !present.contains(slot));
    }

    private static double basePower(LivingEntity entity, double skill) {
        MobEffect effect = ForgeRegistries.MOB_EFFECTS.getValue(DomainEvents.DOMAIN_EFFECT_ID);
        MobEffectInstance domain = effect == null ? null : entity.getEffect(effect);
        if (domain == null) return 0D;
        int strength = entity.hasEffect(MobEffects.DAMAGE_BOOST)
                ? entity.getEffect(MobEffects.DAMAGE_BOOST).getAmplifier() : 0;
        double power = strength + 10D;
        if (domain.getAmplifier() > 0) power *= 1.15D;
        if (skill == 27D) power *= 1.5D;
        else if (skill == 29D) power *= 2D;
        power *= ClashIntegrity.refinementMultiplier(entity.getPersistentData().getDouble("domain_refinement"));
        // Duration is deliberately absent: Abyss pauses duration during a clash.
        return power;
    }

    /** Retain the existing public API for any other callers. */
    public static double calculatePower(LivingEntity entity) {
        if (entity == null) return 0D;
        for (ClashState state : STATES.values()) {
            CasterState cs = state.damage.get(entity.getUUID());
            if (cs == null || cs.entity != entity) continue;
            DomainClashParticipants.Participant p = state.instance.participants.get(entity.getUUID());
            if (p != null) return basePower(entity, p.skillDomain) * cs.integrity.integrity(entity.getMaxHealth());
        }
        double skill = entity.getPersistentData().getDouble("skill_domain");
        if (skill == 0D) skill = entity.getPersistentData().getDouble("select");
        return basePower(entity, skill);
    }
}
