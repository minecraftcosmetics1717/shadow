package com.ghosts.abyss.grab;

import com.ghosts.abyss.technique.TechniqueCooldownManager;
import com.ghosts.abyss.vessel.VesselAwakening;
import com.ghosts.abyss.vessel.VesselGhostState;
import com.ghosts.abyss.vessel.VesselPossession;
import net.mcreator.jujutsucraft.init.JujutsucraftModMobEffects;
import net.mcreator.jujutsucraft.init.JujutsucraftModParticleTypes;
import net.mcreator.jujutsucraft.procedures.DamageFixProcedure;
import net.mcreator.jujutsucraft.procedures.LogicAttackProcedure;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Player Rush. The future Enchain sequence will have a separate NPC controller. */
@Mod.EventBusSubscriber(modid = "abyss", bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class RushHandler {
    public static final int SLOT = 8;
    public static final int SKILL_ID = 108;
    public static final double CE_COST = 150D;
    private static final int APPROACH_TICKS = 30;
    private static final int HOLD_TICKS = 80;
    private static final int COOLDOWN_TICKS = 200;
    private static final int CLEAVE_DELAY = 20;
    private static final double ACQUIRE_RANGE = 12D;
    private static final double CONTACT_RANGE = 2.5D;
    private static final double RUSH_SPEED = 0.85D;
    private static final float CLEAVE_BASE_DAMAGE = 19F;
    private static final GrabConfig GRAB = new GrabConfig(HOLD_TICKS, 8F, 0F, 1.65D,
            SKILL_ID, COOLDOWN_TICKS, GrabFinisher.THROW);

    private static final class Cast {
        final ServerLevel level;
        final UUID target;
        final long deadline;
        boolean attached;
        boolean moved;
        Cast(ServerLevel level, UUID target, long deadline) {
            this.level = level; this.target = target; this.deadline = deadline;
        }
    }
    private record Pending(ServerLevel level, UUID target, long due, float damage) {}
    private static final Map<UUID, Cast> CASTS = new HashMap<>();
    private static final Map<UUID, Pending> PENDING = new HashMap<>();
    private RushHandler() {}

    private static boolean eligible(ServerPlayer player) {
        return player.isAlive() && !player.isSpectator() && !VesselGhostState.hidden(player)
                && !VesselPossession.isActive(player) && !VesselAwakening.isAwakening(player)
                && TechniqueCooldownManager.getSelectedSkill(player) == SKILL_ID
                && TechniqueCooldownManager.getPostDomainRemainingTicks(player) == 0
                && !player.hasEffect(JujutsucraftModMobEffects.UNSTABLE.get())
                && !GrabManager.isGrabbed(player);
    }

    private static boolean validTarget(ServerPlayer player, LivingEntity target) {
        return target != player && target.isAlive() && target.level() == player.level()
                && !VesselGhostState.hidden(target)
                && !(target instanceof Player p && (p.isCreative() || p.isSpectator()))
                && LogicAttackProcedure.execute(player.level(), player, target)
                && (!target.hasEffect(JujutsucraftModMobEffects.INFINITY_EFFECT.get())
                || player.hasEffect(JujutsucraftModMobEffects.DOMAIN_AMPLIFICATION.get()));
    }

    private static LivingEntity findTarget(ServerPlayer player) {
        Vec3 eye = player.getEyePosition();
        Vec3 end = eye.add(player.getLookAngle().normalize().scale(ACQUIRE_RANGE));
        LivingEntity nearest = null;
        double best = Double.MAX_VALUE;
        for (LivingEntity target : player.serverLevel().getEntitiesOfClass(LivingEntity.class,
                player.getBoundingBox().expandTowards(end.subtract(eye)).inflate(1.2D),
                e -> validTarget(player, e) && !GrabManager.isGrabbed(e) && !e.isPassenger())) {
            if (!player.hasLineOfSight(target)) continue;
            double distance = player.distanceToSqr(target);
            if (distance > ACQUIRE_RANGE * ACQUIRE_RANGE || distance >= best) continue;
            if (target.getBoundingBox().inflate(0.65D).clip(eye, end).isEmpty()) continue;
            nearest = target;
            best = distance;
        }
        return nearest;
    }

    /** JC has already charged CE and reset the cast counters before this runs. */
    public static void tickCast(ServerPlayer player) {
        UUID id = player.getUUID();
        Cast cast = CASTS.get(id);
        if (!eligible(player)) {
            end(player, false);
            return;
        }
        boolean held = player.getPersistentData().getBoolean("PRESS_Z");
        if (cast == null) {
            if (!held || TechniqueCooldownManager.isOnCooldown(player, SKILL_ID)
                    || GrabManager.isGrabbing(player)) {
                end(player, false);
                return;
            }
            LivingEntity target = findTarget(player);
            if (target == null) { end(player, false); return; }
            cast = new Cast(player.serverLevel(), target.getUUID(),
                    player.serverLevel().getGameTime() + APPROACH_TICKS);
            CASTS.put(id, cast);
        }
        if (player.serverLevel() != cast.level) { end(player, false); return; }
        if (cast.attached) {
            if (!GrabManager.isGrabbing(player)) { end(player, false); return; }
            if (!held) end(player, true);
            return;
        }
        if (!held || cast.level.getGameTime() >= cast.deadline) { end(player, false); return; }
        Entity e = cast.level.getEntity(cast.target);
        if (!(e instanceof LivingEntity target) || !validTarget(player, target)
                || !player.hasLineOfSight(target) || GrabManager.isGrabbed(target)) {
            end(player, false);
            return;
        }
        if (player.distanceToSqr(target) <= CONTACT_RANGE * CONTACT_RANGE) {
            if (GrabManager.tryStart(player, target, GRAB)) {
                cast.attached = true;
                stopApproach(player, cast);
                player.swing(net.minecraft.world.InteractionHand.MAIN_HAND, true);
            } else end(player, false);
            return;
        }
        Vec3 delta = target.position().subtract(player.position());
        Vec3 horizontal = new Vec3(delta.x, 0D, delta.z);
        if (horizontal.lengthSqr() < 1.0E-6D) { end(player, false); return; }
        Vec3 direction = horizontal.normalize().scale(RUSH_SPEED);
        player.setDeltaMovement(direction.x, player.getDeltaMovement().y, direction.z);
        player.hurtMarked = true;
        player.hasImpulse = true;
        cast.moved = true;
    }

    private static void stopApproach(ServerPlayer player, Cast cast) {
        if (cast == null || !cast.moved) return;
        player.setDeltaMovement(0D, player.getDeltaMovement().y, 0D);
        player.hurtMarked = true;
        cast.moved = false;
    }

    private static void end(ServerPlayer player, boolean throwTarget) {
        Cast cast = CASTS.remove(player.getUUID());
        stopApproach(player, cast);
        if (cast != null && cast.attached && GrabManager.isGrabbing(player)) {
            if (throwTarget) GrabManager.release(player); else GrabManager.interrupt(player);
        }
        // A failed rush also consumes the cast's cost and starts cooldown.
        if (cast != null || player.getPersistentData().getDouble("skill") == SKILL_ID) {
            TechniqueCooldownManager.startCooldown(player, SKILL_ID, COOLDOWN_TICKS);
        }
        if (player.getPersistentData().getDouble("skill") == SKILL_ID) {
            VesselAwakening.clearCast(player);
        }
    }

    @SubscribeEvent
    public static void onReleased(GrabReleasedEvent event) {
        if (event.config().skillId() != SKILL_ID) return;
        ServerPlayer player = event.grabber();
        // Amplification permits the physical grab, not the cursed-technique finisher.
        if (GrabManager.amplificationWasUsed(player)) return;
        var data = player.getPersistentData();
        double oldDamage = data.getDouble("Damage");
        boolean oldAttack = data.getBoolean("attack");
        float damage;
        try {
            data.putBoolean("attack", false);
            data.putDouble("Damage", CLEAVE_BASE_DAMAGE);
            DamageFixProcedure.execute(player);
            damage = (float) data.getDouble("Damage");
        } finally {
            data.putDouble("Damage", oldDamage);
            data.putBoolean("attack", oldAttack);
        }
        if (Float.isFinite(damage) && damage > 0F) {
            PENDING.put(player.getUUID(), new Pending(player.serverLevel(), event.target().getUUID(),
                    player.serverLevel().getGameTime() + CLEAVE_DELAY, damage));
        }
    }

    @SubscribeEvent
    public static void onTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)) return;
        Cast cast = CASTS.get(player.getUUID());
        if (cast != null && (player.getPersistentData().getDouble("skill") != SKILL_ID
                || !player.hasEffect(JujutsucraftModMobEffects.CURSED_TECHNIQUE.get())
                || !eligible(player))) end(player, false);
        Pending pending = PENDING.get(player.getUUID());
        if (pending == null) return;
        if (!player.isAlive() || player.serverLevel() != pending.level()
                || VesselGhostState.hidden(player) || player.hasEffect(JujutsucraftModMobEffects.DOMAIN_AMPLIFICATION.get())) {
            PENDING.remove(player.getUUID()); return;
        }
        if (pending.level().getGameTime() < pending.due()) return;
        PENDING.remove(player.getUUID());
        Entity e = pending.level().getEntity(pending.target());
        if (!(e instanceof LivingEntity target) || !validTarget(player, target)
                || target.hasEffect(JujutsucraftModMobEffects.INFINITY_EFFECT.get())) return;
        // A single target-only Cleave-style hit; no terrain attack or area damage.
        var key = ResourceKey.create(Registries.DAMAGE_TYPE, new ResourceLocation("jujutsucraft", "damage_curse"));
        var holder = pending.level().registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(key);
        if (target.hurt(new DamageSource(holder, player), pending.damage())) {
            pending.level().sendParticles(JujutsucraftModParticleTypes.PARTICLE_SLASH.get(),
                    target.getX(), target.getY() + target.getBbHeight() * 0.5D, target.getZ(),
                    8, 0.35D, 0.45D, 0.35D, 0D);
            pending.level().playSound(null, target.blockPosition(), SoundEvents.PLAYER_ATTACK_SWEEP,
                    SoundSource.PLAYERS, 1F, 0.8F);
        }
    }

    private static void cleanup(ServerPlayer player) {
        PENDING.remove(player.getUUID());
        if (CASTS.containsKey(player.getUUID())) end(player, false);
    }
    @SubscribeEvent public static void logout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) cleanup(p);
    }
    @SubscribeEvent public static void dimensionChanged(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) cleanup(p);
    }
    @SubscribeEvent public static void clone(PlayerEvent.Clone event) {
        if (event.getOriginal() instanceof ServerPlayer p) cleanup(p);
    }
}
