package com.ghosts.abyss.grab;

import com.ghosts.abyss.technique.TechniqueCooldownManager;
import com.ghosts.abyss.vessel.VesselAwakening;
import com.ghosts.abyss.vessel.VesselGhostState;
import com.ghosts.abyss.vessel.VesselPossession;
import net.mcreator.jujutsucraft.init.JujutsucraftModMobEffects;
import net.mcreator.jujutsucraft.init.JujutsucraftModParticleTypes;
import net.mcreator.jujutsucraft.procedures.DamageFixProcedure;
import net.mcreator.jujutsucraft.init.JujutsucraftModGameRules;
import net.mcreator.jujutsucraft.network.JujutsucraftModVariables;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.world.entity.decoration.ArmorStand;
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

/** Player Rush: shared held-left-click input and GrabManager, like Soul Grasp. */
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
    private static final double RUSH_SPEED = 0.65D;
    private static final float CLEAVE_BASE_DAMAGE = 19F;
    private static final GrabConfig GRAB = new GrabConfig(HOLD_TICKS, 8F, 0F, 1.65D,
            SKILL_ID, COOLDOWN_TICKS, GrabFinisher.THROW);

    private static final class Cast {
        final ServerLevel level;
        UUID target;
        long deadline;
        long nextBoost;
        boolean used;
        boolean attached;
        boolean moved;
        Cast(ServerLevel level) { this.level = level; }
    }
    private record Pending(ServerLevel level, UUID target, long due, float damage) {}
    private static final Map<UUID, Cast> CASTS = new HashMap<>();
    private static final Map<UUID, Pending> PENDING = new HashMap<>();
    private RushHandler() {}

    public static boolean isSelected(ServerPlayer player) {
        return TechniqueCooldownManager.getSelectedSkill(player) == SKILL_ID;
    }

    private static boolean eligible(ServerPlayer player) {
        return player.isAlive() && !player.isSpectator() && !VesselGhostState.hidden(player)
                && !VesselPossession.isActive(player) && !VesselAwakening.isAwakening(player)
                && isSelected(player)
                && TechniqueCooldownManager.getPostDomainRemainingTicks(player) == 0
                && !player.isPassenger() && !player.isFallFlying() && !player.isSleeping()
                && !player.hasEffect(JujutsucraftModMobEffects.UNSTABLE.get())
                && !player.hasEffect(JujutsucraftModMobEffects.STUN.get())
                && !GrabManager.isGrabbed(player);
    }

    private static boolean validTarget(ServerPlayer player, LivingEntity target) {
        return target != player && target.isAlive() && target.level() == player.level()
                && !VesselGhostState.hidden(target)
                && !target.isRemoved() && !target.isInvulnerable() && !(target instanceof ArmorStand)
                && !(target instanceof Player p && (p.isCreative() || p.isSpectator()
                        || !player.canHarmPlayer(p) || !player.serverLevel().getServer().isPvpAllowed()
                        || !player.serverLevel().getGameRules().getBoolean(JujutsucraftModGameRules.JUJUTSUPVP)))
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
            boolean aiming = target.getBoundingBox().inflate(0.65D).clip(eye, end).isPresent();
            Vec3 toward = target.getBoundingBox().getCenter().subtract(player.getBoundingBox().getCenter());
            boolean touching = distance < 1.75D * 1.75D && toward.lengthSqr() > 1E-6D
                    && toward.normalize().dot(player.getLookAngle()) > 0.05D;
            if (!aiming && !touching) continue;
            nearest = target;
            best = distance;
        }
        return nearest;
    }

    /** Same press/release lifecycle as the other Abyss grabs. No native Z cast. */
    public static void setHolding(ServerPlayer player, boolean pressed) {
        if (!pressed) {
            end(player, eligible(player));
            return;
        }
        if (!eligible(player) || TechniqueCooldownManager.isOnCooldown(player, SKILL_ID)
                || GrabManager.isGrabbing(player)
                || player.hasEffect(JujutsucraftModMobEffects.CURSED_TECHNIQUE.get())) return;
        CASTS.computeIfAbsent(player.getUUID(), unused -> new Cast(player.serverLevel()));
    }

    private static void tickHold(ServerPlayer player, Cast cast) {
        if (!eligible(player) || player.serverLevel() != cast.level
                || player.hasEffect(JujutsucraftModMobEffects.CURSED_TECHNIQUE.get())) {
            end(player, false);
            return;
        }
        if (cast.used) return; // Never repeat on the same mouse press, even after timeout.
        if (GrabManager.isGrabbing(player) || TechniqueCooldownManager.isOnCooldown(player, SKILL_ID)) return;
        var vars = player.getCapability(JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY).orElse(null);
        if (vars == null) return;
        double cost = Math.max(0D, vars.PlayerSelectCurseTechniqueCost);
        if (!player.isCreative() && vars.PlayerCursePower + vars.PlayerCursePowerChange < cost) {
            stopApproach(player, cast);
            cast.target = null;
            return;
        }
        long now = cast.level.getGameTime();
        LivingEntity target = null;
        if (cast.target != null) {
            Entity found = cast.level.getEntity(cast.target);
            if (found instanceof LivingEntity living && validTarget(player, living)
                    && player.distanceToSqr(living) <= ACQUIRE_RANGE * ACQUIRE_RANGE
                    && player.hasLineOfSight(living) && !GrabManager.isGrabbed(living)
                    && !living.isPassenger() && now < cast.deadline) target = living;
            else {
                stopApproach(player, cast);
                cast.target = null;
                cast.used = true; // A failed dash cannot restart until a new press.
                return;
            }
        }
        if (target == null) {
            target = findTarget(player);
            if (target == null) return; // Hold the grab-ready icon until something is aimed at.
            cast.target = target.getUUID();
            cast.deadline = now + APPROACH_TICKS;
            cast.nextBoost = now;
        }
        if (player.distanceToSqr(target) <= CONTACT_RANGE * CONTACT_RANGE) {
            stopApproach(player, cast);
            if (GrabManager.tryStart(player, target, GRAB)) {
                cast.used = true;
                cast.attached = true;
                if (!player.isCreative() && cost > 0D) {
                    vars.PlayerCursePowerChange -= cost;
                    vars.syncPlayerVariables(player);
                }
            } else {
                cast.target = null;
                cast.used = true;
            }
            return;
        }
        // The player's client normally owns locomotion. Send explicit motion updates
        // instead of relying on a server-side velocity that movement packets overwrite.
        // No teleportation or forced camera rotation during the approach.
        if (now >= cast.nextBoost) {
            Vec3 delta = target.position().subtract(player.position());
            Vec3 horizontal = new Vec3(delta.x, 0D, delta.z);
            if (horizontal.lengthSqr() < 1E-6D) { cast.used = true; stopApproach(player, cast); return; }
            Vec3 velocity = horizontal.normalize().scale(Math.min(RUSH_SPEED, Math.max(0D, horizontal.length() - 1.5D)));
            player.setDeltaMovement(velocity.x, player.getDeltaMovement().y, velocity.z);
            player.hasImpulse = true;
            player.hurtMarked = true;
            player.connection.send(new ClientboundSetEntityMotionPacket(player));
            cast.moved = true;
            cast.nextBoost = now + 3L;
        }
    }

    private static void stopApproach(ServerPlayer player, Cast cast) {
        if (cast == null || !cast.moved) return;
        player.setDeltaMovement(0D, player.getDeltaMovement().y, 0D);
        player.hurtMarked = true;
        player.connection.send(new ClientboundSetEntityMotionPacket(player));
        cast.moved = false;
    }

    private static void end(ServerPlayer player, boolean throwTarget) {
        Cast cast = CASTS.remove(player.getUUID());
        stopApproach(player, cast);
        if (cast != null && cast.attached && GrabManager.isGrabbing(player)) {
            if (throwTarget) GrabManager.release(player); else GrabManager.interrupt(player);
        }
        // GrabManager starts cooldown after actual contact, just as for Soul Grasp.
    }

    @SubscribeEvent
    public static void onReleased(GrabReleasedEvent event) {
        if (event.config().skillId() != SKILL_ID) return;
        ServerPlayer player = event.grabber();
        Cast cast = CASTS.get(player.getUUID());
        if (cast != null) cast.attached = false;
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
        if (cast != null) tickHold(player, cast);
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
