package com.ghosts.abyss.vessel;

import com.ghosts.abyss.domain.core.DomainDimension;
import com.ghosts.abyss.domain.core.DomainInstanceManager;
import com.ghosts.abyss.domain.open.OpenDomainLifecycle;
import com.ghosts.abyss.entity.VesselBodyEntity;
import com.ghosts.abyss.grab.GrabManager;
import com.ghosts.abyss.mixin.VesselPossessionAccess;
import com.ghosts.abyss.mixin.VesselPossessionSessionAccess;
import com.ghosts.abyss.quest.QuestDimension;
import net.mcreator.jujutsucraft.entity.FushiguroMegumiEntity;
import net.mcreator.jujutsucraft.entity.FushiguroMegumiShibuyaEntity;
import net.mcreator.jujutsucraft.entity.MahoragaDogEntity;
import net.mcreator.jujutsucraft.entity.MahoragaFrogEntity;
import net.mcreator.jujutsucraft.init.JujutsucraftModGameRules;
import net.mcreator.jujutsucraft.init.JujutsucraftModItems;
import net.mcreator.jujutsucraft.init.JujutsucraftModMobEffects;
import net.mcreator.jujutsucraft.init.JujutsucraftModParticleTypes;
import net.mcreator.jujutsucraft.network.JujutsucraftModVariables;
import net.mcreator.jujutsucraft.procedures.ResetCounterProcedure;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.EntityLeaveLevelEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Enchain ritual interruption and transactional transfer after a successful throw. */
@Mod.EventBusSubscriber(modid = "abyss", bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class EnchainSequence {
    private static final int REQUIRED_FINGERS = 15;
    private static final double RANGE = 12D;
    private static final long RETRY_TICKS = 200L;
    private static final String RETRY = "abyss_enchain_retry_until";
    private static final String ACTOR_OWNER = "abyss_mahoraga_ritual_owner";
    private static final ThreadLocal<LivingEntity> NATIVE_RITUAL = new ThreadLocal<>();

    private static final class Session {
        final ServerPlayer owner;
        final VesselBodyEntity body;
        final LivingEntity recipient;
        final ServerLevel level;
        final long deadline;
        boolean grabbed;
        boolean thrown;
        Session(ServerPlayer owner, VesselBodyEntity body, LivingEntity recipient) {
            this.owner = owner;
            this.body = body;
            this.recipient = recipient;
            this.level = owner.serverLevel();
            this.deadline = level.getGameTime() + 160L;
        }
    }
    private static final Map<UUID, Session> BY_TARGET = new HashMap<>();
    private static final Map<UUID, Session> BY_BODY = new HashMap<>();
    private static final Map<UUID, Session> BY_OWNER = new HashMap<>();
    private record PendingTransfer(Session session, long cleaveAt) {}
    private record Visual(ServerLevel level, UUID target, long at) {}
    private static final Map<UUID, PendingTransfer> TRANSFERS = new HashMap<>();
    private static final Map<UUID, Visual> VISUALS = new HashMap<>();
    private EnchainSequence() {}

    private static boolean pendingRecipient(LivingEntity target) {
        return TRANSFERS.values().stream().anyMatch(t -> t.session().recipient == target);
    }

    private static boolean eligibleRecipient(LivingEntity e) {
        if (!e.isAlive() || e.isRemoved() || e.isInvulnerable() || e.isPassenger()
                || VesselGhostState.hidden(e)
                || e.hasEffect(JujutsucraftModMobEffects.SUKUNA_EFFECT.get())
                || e.hasEffect(JujutsucraftModMobEffects.INFINITY_EFFECT.get())
                || e.hasEffect(JujutsucraftModMobEffects.DOMAIN_EXPANSION.get())
                || DomainInstanceManager.getByOwner(e.getUUID()) != null
                || OpenDomainLifecycle.isActive(e.getUUID())) return false;
        if (e instanceof ServerPlayer p) {
            if (p.isCreative() || p.isSpectator() || VesselPossession.isActive(p)) return false;
            var v = p.getCapability(JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY).orElse(null);
            // Never overwrite a third-party body item or another secondary CT.
            return v != null && v.PlayerCurseTechnique == 6D && !v.SecondTechnique
                    && (v.PlayerCurseTechnique2 == 0D || v.PlayerCurseTechnique2 == 6D)
                    && v.BodyItem.isEmpty() && !v.flag_sukuna;
        }
        return e instanceof FushiguroMegumiEntity || e instanceof FushiguroMegumiShibuyaEntity;
    }

    private static boolean isRitual(LivingEntity e) {
        var nbt = e.getPersistentData();
        return nbt.getDouble("skill") == 618D && nbt.getDouble("cnt1") < 70D
                && nbt.getDouble("cnt4") == 0D
                && !e.getItemBySlot(EquipmentSlot.HEAD).is(JujutsucraftModItems.MAHORAGA_WHEEL_HELMET.get());
    }

    private static boolean eligibleOwner(ServerPlayer p, LivingEntity target) {
        if (!p.isAlive() || p.isSpectator() || p.level() != target.level()
                || !VesselAwakening.isVessel(p) || VesselAwakening.fingerCount(p) < REQUIRED_FINGERS
                || VesselAwakening.isAwakening(p) || VesselPossession.isActive(p)
                || BY_OWNER.containsKey(p.getUUID()) || TRANSFERS.containsKey(p.getUUID()) || GrabManager.isGrabbed(p) || GrabManager.isGrabbing(p)
                || p.isPassenger() || p.isFallFlying() || p.isSleeping()
                || p.hasEffect(JujutsucraftModMobEffects.DOMAIN_EXPANSION.get())
                || DomainInstanceManager.getByOwner(p.getUUID()) != null
                || OpenDomainLifecycle.isActive(p.getUUID())
                || p.distanceToSqr(target) > RANGE * RANGE || !p.hasLineOfSight(target)) return false;
        if (target instanceof ServerPlayer other) {
            return p.serverLevel().getGameRules().getBoolean(JujutsucraftModGameRules.JUJUTSUPVP)
                    && p.canHarmPlayer(other) && !p.isAlliedTo(other);
        }
        return true;
    }

    /** True means hold the native ritual at its current tick while Rush approaches. */
    public static boolean beforeRitual(LivingEntity target) {
        if (!(target.level() instanceof ServerLevel level)) return false;
        if (pendingRecipient(target)) return true;
        Session pending = BY_TARGET.get(target.getUUID());
        if (pending != null) {
            if (!valid(pending)) { abort(pending); return false; }
            if (pending.grabbed) {
                // The target must not restart Mahoraga during the cinematic.
                if (target.getPersistentData().getDouble("skill") == 618D) cancelRitual(target);
                return true;
            }
            if (!isRitual(target)) { abort(pending); return false; }
            // Same short slowness used by JC's ritual, refreshed during the approach.
            target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 5, 9, false, false));
            return true;
        }
        if (!eligibleRecipient(target) || !isRitual(target) || GrabManager.isGrabbed(target)
                || level.dimension().equals(DomainDimension.ID) || QuestDimension.isQuestWorld(level)
                || target.getPersistentData().getLong(RETRY) > level.getGameTime()) return false;
        // Let JC begin its own animation before looking for Enchain.
        if (target.getPersistentData().getDouble("cnt1") < 1D) return false;
        List<ServerPlayer> candidates = level.players().stream()
                .filter(p -> eligibleOwner(p, target))
                .sorted(Comparator.comparingDouble(p -> p.distanceToSqr(target))).toList();
        for (ServerPlayer owner : candidates) {
            // Bypass only manual long-press and possession cooldown. Reuse native Abyss start guards.
            VesselPossessionAccess.abyss$start(owner);
            if (!VesselPossession.isActive(owner)) continue;
            VesselAwakening.clearCast(owner);
            VesselBodyEntity body = level.getEntitiesOfClass(VesselBodyEntity.class,
                    owner.getBoundingBox().inflate(4D), b -> VesselPossession.ownsBody(owner, b))
                    .stream().findFirst().orElse(null);
            if (body == null || !VesselRush.start(body, target, false)) {
                requestReturn(owner);
                continue;
            }
            Session s = new Session(owner, body, target);
            BY_TARGET.put(target.getUUID(), s);
            BY_BODY.put(body.getUUID(), s);
            BY_OWNER.put(owner.getUUID(), s);
            Component chant = Component.literal("Enchain").withStyle(ChatFormatting.BOLD, ChatFormatting.ITALIC);
            for (ServerPlayer nearby : level.players()) {
                if (nearby.distanceToSqr(body) <= 64D * 64D) nearby.sendSystemMessage(chant);
            }
            return true;
        }
        if (!candidates.isEmpty()) target.getPersistentData().putLong(RETRY, level.getGameTime() + RETRY_TICKS);
        return false;
    }

    /** Scope actor tagging to JC's native ritual call (its frogs/dogs have no owner UUID). */
    public static void beginNativeRitual(LivingEntity target) {
        if (isRitual(target) && eligibleRecipient(target)) NATIVE_RITUAL.set(target);
    }
    public static void endNativeRitual() { NATIVE_RITUAL.remove(); }

    @SubscribeEvent public static void onActorSpawn(EntityJoinLevelEvent event) {
        LivingEntity owner = NATIVE_RITUAL.get();
        if (owner == null || owner.level() != event.getLevel() || event.getLevel().isClientSide()) return;
        if (event.getEntity() instanceof MahoragaDogEntity || event.getEntity() instanceof MahoragaFrogEntity) {
            event.getEntity().getPersistentData().putUUID(ACTOR_OWNER, owner.getUUID());
        }
    }

    private static void cancelRitual(LivingEntity target) {
        if (!(target.level() instanceof ServerLevel level)) return;
        // Reset only a real ongoing Mahoraga cast. Never cancel another selected technique.
        if (target.getPersistentData().getDouble("skill") == 618D) {
            target.getPersistentData().putDouble("skill", 0D);
            target.getPersistentData().putBoolean("PRESS_Z", false);
            target.removeEffect(JujutsucraftModMobEffects.CURSED_TECHNIQUE.get());
            ResetCounterProcedure.execute(target);
        }
        if (target instanceof Mob mob) mob.getNavigation().stop();
        // Clear only actors actually spawned by this recipient's ritual.
        for (LivingEntity actor : level.getEntitiesOfClass(LivingEntity.class,
                target.getBoundingBox().inflate(32D), e -> (e instanceof MahoragaDogEntity || e instanceof MahoragaFrogEntity)
                        && e.getPersistentData().hasUUID(ACTOR_OWNER)
                        && e.getPersistentData().getUUID(ACTOR_OWNER).equals(target.getUUID()))) {
            actor.discard();
        }
    }

    /** Called at successful contact, never simply on entering range. */
    public static boolean onGrab(VesselBodyEntity body, LivingEntity target) {
        Session s = BY_BODY.get(body.getUUID());
        if (s == null) return true; // regular operator Rush is unchanged
        if (s.recipient != target || !valid(s) || !isRitual(target)) return false;
        s.grabbed = true;
        cancelRitual(target);
        return true;
    }
    public static void onThrow(VesselBodyEntity body, LivingEntity target) {
        Session s = BY_BODY.get(body.getUUID());
        if (s == null || s.recipient != target || !s.grabbed || s.thrown || !valid(s)) return;
        s.thrown = true;
        // End possession through its normal health/CE/camera recovery before changing BodyItem.
        // Never call the private finish routine inside a body tick or grab callback.
        TRANSFERS.put(s.owner.getUUID(), new PendingTransfer(s, s.level.getGameTime() + 20L));
        requestReturn(s.owner);
    }
    public static void onDelayedVisual(VesselBodyEntity body, LivingEntity target) {
        Session s = BY_BODY.get(body.getUUID());
        if (s == null || s.recipient != target || !s.thrown || !valid(s)
                || TRANSFERS.containsKey(s.owner.getUUID())) return;
        s.level.sendParticles(JujutsucraftModParticleTypes.PARTICLE_SLASH.get(),
                target.getX(), target.getY() + target.getBbHeight() * .5D, target.getZ(),
                8, .35D, .45D, .35D, 0D);
        s.level.playSound(null, target.blockPosition(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 1F, .8F);
    }
    public static void onRushEnd(VesselBodyEntity body) {
        Session s = BY_BODY.get(body.getUUID());
        if (s != null) clear(s);
    }

    /** Avoid restarting Mahoraga or using another NPC attack while physically held. */
    public static boolean suppressHeldActions(LivingEntity target) {
        Session s = BY_TARGET.get(target.getUUID());
        return pendingRecipient(target) || (s != null && s.grabbed && !s.thrown);
    }

    private static boolean valid(Session s) {
        return s.owner.isAlive() && s.owner.level() == s.level && s.body.isAlive() && !s.body.isRemoved()
                && s.body.level() == s.level && s.recipient.level() == s.level && s.recipient.isAlive()
                && !s.recipient.isRemoved() && VesselPossession.ownsBody(s.owner, s.body)
                && VesselAwakening.isVessel(s.owner)
                && VesselAwakening.fingerCount(s.owner) >= REQUIRED_FINGERS
                && eligibleRecipient(s.recipient) && s.level.getGameTime() < s.deadline;
    }
    private static void requestReturn(ServerPlayer player) {
        Object session = VesselPossessionAccess.abyss$sessions().get(player.getUUID());
        if (session instanceof VesselPossessionSessionAccess access) {
            access.abyss$setElapsed(VesselPossession.TEST_DURATION_TICKS - 1);
        }
    }
    private static void clear(Session s) {
        if (!BY_BODY.remove(s.body.getUUID(), s)) return;
        BY_TARGET.remove(s.recipient.getUUID(), s);
        BY_OWNER.remove(s.owner.getUUID(), s);
        s.recipient.getPersistentData().putLong(RETRY, s.level.getGameTime() + RETRY_TICKS);
        if (VesselPossession.ownsBody(s.owner, s.body)) requestReturn(s.owner);
    }
    private static void abort(Session s) {
        VesselRush.cancel(s.body);
        clear(s);
    }
    @SubscribeEvent public static void tick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        for (Session s : List.copyOf(BY_BODY.values())) {
            if (!valid(s) || !VesselRush.active(s.body)
                    || (!s.grabbed && !isRitual(s.recipient))) abort(s);
        }
        for (PendingTransfer pending : List.copyOf(TRANSFERS.values())) {
            Session s = pending.session();
            long now = s.level.getGameTime();
            if (!s.owner.isAlive() || s.level.getServer().getPlayerList().getPlayer(s.owner.getUUID()) != s.owner || s.owner.level() != s.level
                    || s.owner.isSpectator() || !eligibleRecipient(s.recipient)
                    || s.recipient.level() != s.level || !VesselAwakening.isVessel(s.owner)
                    || VesselAwakening.fingerCount(s.owner) < REQUIRED_FINGERS
                    || now >= pending.cleaveAt() + 40L) {
                TRANSFERS.remove(s.owner.getUUID(), pending);
                continue;
            }
            if (VesselPossession.isActive(s.owner)) continue;
            TRANSFERS.remove(s.owner.getUUID(), pending);
            // An abnormal recovery must not consume the source's fingers.
            if (VesselAwakening.saved(s.owner).contains("abyss_possession_recovery", 10)
                    || VesselGhostState.hidden(s.owner)) continue;
            LivingEntity result = MegumiTransfer.commit(s.owner, s.recipient);
            if (result != null) {
                VISUALS.put(result.getUUID(), new Visual(s.level, result.getUUID(), pending.cleaveAt()));
            } else {
                s.owner.displayClientMessage(Component.literal("Sukuna's transfer was interrupted."), true);
            }
        }
        for (Visual visual : List.copyOf(VISUALS.values())) {
            if (visual.level().getGameTime() < visual.at()) continue;
            VISUALS.remove(visual.target(), visual);
            if (visual.level().getEntity(visual.target()) instanceof LivingEntity target && target.isAlive()) {
                visual.level().sendParticles(JujutsucraftModParticleTypes.PARTICLE_SLASH.get(),
                        target.getX(), target.getY() + target.getBbHeight() * .5D, target.getZ(),
                        8, .35D, .45D, .35D, 0D);
                visual.level().playSound(null, target.blockPosition(), SoundEvents.PLAYER_ATTACK_SWEEP,
                        SoundSource.PLAYERS, 1F, .8F);
            }
        }
    }
    @SubscribeEvent public static void onLeave(EntityLeaveLevelEvent event) {
        if (event.getLevel().isClientSide()) return;
        UUID id = event.getEntity().getUUID();
        TRANSFERS.values().removeIf(t -> t.session().owner.getUUID().equals(id)
                || t.session().recipient.getUUID().equals(id));
        Session s = BY_BODY.get(id);
        if (s == null) s = BY_TARGET.get(event.getEntity().getUUID());
        if (s == null) s = BY_OWNER.get(event.getEntity().getUUID());
        if (s != null) abort(s);
    }
    @SubscribeEvent public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        UUID id = event.getEntity().getUUID();
        TRANSFERS.values().removeIf(t -> t.session().owner.getUUID().equals(id)
                || t.session().recipient.getUUID().equals(id));
        Session s = BY_OWNER.get(id);
        if (s == null) s = BY_TARGET.get(event.getEntity().getUUID());
        if (s != null) abort(s);
    }
}
