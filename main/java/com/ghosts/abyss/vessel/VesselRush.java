package com.ghosts.abyss.vessel;

import com.ghosts.abyss.domain.core.DomainDimension;
import com.ghosts.abyss.domain.open.OpenDomainLifecycle;
import com.ghosts.abyss.entity.VesselBodyEntity;
import com.ghosts.abyss.grab.GrabManager;
import com.ghosts.abyss.grab.RushHandler;
import com.ghosts.abyss.grab.ScriptedGrab;
import net.mcreator.jujutsucraft.init.JujutsucraftModMobEffects;
import net.mcreator.jujutsucraft.init.JujutsucraftModParticleTypes;
import net.mcreator.jujutsucraft.procedures.DamageFixProcedure;
import net.mcreator.jujutsucraft.procedures.LogicAttackProcedure;
import net.minecraft.commands.arguments.EntityAnchorArgument.Anchor;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.EntityLeaveLevelEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Only explicitly started by a scripted event or operator test. No autonomous Rush selection. */
@Mod.EventBusSubscriber(modid = "abyss", bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class VesselRush {
    private static final int APPROACH_TICKS = 30, HOLD_TICKS = 80, CLEAVE_DELAY = 20;
    private static final double RANGE = 12D, CONTACT = 2.5D, SPEED = 0.85D;
    private static final float CLEAVE_BASE = 19F;
    private enum Phase { APPROACH, HOLD, DELAY }
    private static final class Session {
        final VesselBodyEntity body;
        final LivingEntity target;
        final ServerLevel level;
        final int oldSkill;
        final boolean damaging;
        Phase phase = Phase.APPROACH;
        long deadline;
        float damage;
        Session(VesselBodyEntity body, LivingEntity target, ServerLevel level, boolean damaging) {
            this.body = body; this.target = target; this.level = level; this.damaging = damaging;
            oldSkill = body.possessionSkill();
            deadline = level.getGameTime() + APPROACH_TICKS;
        }
    }
    private static final Map<UUID, Session> ACTIVE = new HashMap<>();
    private VesselRush() {}

    public static boolean active(VesselBodyEntity body) { return ACTIVE.containsKey(body.getUUID()); }

    private static ServerPlayer owner(VesselBodyEntity body) {
        if (!(body.level() instanceof ServerLevel level)) return null;
        ServerPlayer owner = body.vesselOwner().map(level.getServer().getPlayerList()::getPlayer).orElse(null);
        return owner != null && owner.isAlive() && owner.level() == level && VesselPossession.ownsBody(owner, body) ? owner : null;
    }
    private static boolean targetValid(VesselBodyEntity body, LivingEntity target) {
        return target.isAlive() && !target.isRemoved() && target.level() == body.level()
                && !(target instanceof Player p && (p.isCreative() || p.isSpectator()))
                && !target.isPassenger() && !VesselGhostState.hidden(target)
                && VesselCombatAI.permitsDomainTarget(body, target)
                && !target.hasEffect(JujutsucraftModMobEffects.INFINITY_EFFECT.get());
    }
    private static boolean ready(VesselBodyEntity body) {
        return body.isAlive() && !body.isRemoved() && owner(body) != null
                && !body.level().dimension().equals(DomainDimension.ID)
                && !OpenDomainLifecycle.isActive(body.getUUID())
                && !body.hasEffect(JujutsucraftModMobEffects.DOMAIN_EXPANSION.get())
                && !body.hasEffect(JujutsucraftModMobEffects.CURSED_TECHNIQUE.get())
                && !body.hasEffect(JujutsucraftModMobEffects.REVERSE_CURSED_TECHNIQUE.get())
                && !body.hasEffect(JujutsucraftModMobEffects.DOMAIN_AMPLIFICATION.get())
                && !body.hasEffect(JujutsucraftModMobEffects.STUN.get())
                && !VesselDefenseAI.isBasketActive(body)
                && body.getPersistentData().getDouble("skill") == 0D
                && !GrabManager.isGrabbed(body);
    }

    /** damaging=false is reserved for the future nonlethal transfer sequence. */
    public static boolean start(VesselBodyEntity body, LivingEntity target, boolean damaging) {
        if (!(body.level() instanceof ServerLevel level) || active(body) || !ready(body)
                || VesselPossession.remainingTicks(body) < APPROACH_TICKS + HOLD_TICKS + CLEAVE_DELAY + 5
                || !targetValid(body, target) || GrabManager.isGrabbed(target)
                || body.distanceToSqr(target) > RANGE * RANGE || !body.hasLineOfSight(target)) return false;
        Session s = new Session(body, target, level, damaging);
        ACTIVE.put(body.getUUID(), s);
        body.getNavigation().stop();
        body.setTarget(null);
        stop(body);
        body.setPossessionSkill(RushHandler.SKILL_ID);
        return true;
    }

    /** Called only by VesselBodyEntity's server tick after vanilla movement. */
    public static void tick(VesselBodyEntity body) {
        Session s = ACTIVE.get(body.getUUID());
        if (s == null) return;
        if (s.body != body || !ready(body) || body.level() != s.level || !targetValid(body, s.target)) {
            cancel(body); return;
        }
        LivingEntity target = s.target;
        long now = s.level.getGameTime();
        if (s.phase == Phase.APPROACH) {
            if (now >= s.deadline || !body.hasLineOfSight(target) || GrabManager.isGrabbed(target)) {
                cancel(body); return;
            }
            face(body, target);
            if (body.distanceToSqr(target) <= CONTACT * CONTACT) {
                if (!ScriptedGrab.start(body, target)) { cancel(body); return; }
                if (!EnchainSequence.onGrab(body, target)) { cancel(body); return; }
                s.phase = Phase.HOLD;
                s.deadline = now + HOLD_TICKS;
                stop(body);
                body.swing(InteractionHand.MAIN_HAND, true);
                if (s.damaging) target.hurt(body.damageSources().mobAttack(body), 8F);
                return;
            }
            Vec3 delta = target.position().subtract(body.position());
            Vec3 horizontal = new Vec3(delta.x, 0D, delta.z);
            if (horizontal.lengthSqr() < 1E-6D) { cancel(body); return; }
            // Scripted AI is suspended; a velocity alone may never be integrated.
            // Move on the server through Minecraft's normal block collision resolver.
            // This approach does not depend on the movement-speed attribute (ritual slowness).
            Vec3 step = horizontal.normalize().scale(Math.min(SPEED, Math.max(0D, horizontal.length() - 1.5D)));
            body.getNavigation().stop();
            body.setSprinting(true);
            body.setDeltaMovement(0D, body.getDeltaMovement().y, 0D);
            body.move(MoverType.SELF, step);
            body.hasImpulse = true;
            body.hurtMarked = true;
        } else if (s.phase == Phase.HOLD) {
            if (!ScriptedGrab.follow(body, target)) { cancel(body); return; }
            if (now >= s.deadline) release(body);
        } else if (now >= s.deadline) {
            try {
                if (s.damaging) delayedCleave(s);
                else EnchainSequence.onDelayedVisual(body, target);
            }
            finally { cancel(body); }
        }
    }

    /** Future scripted events can release early; otherwise the four-second limit applies. */
    public static boolean release(VesselBodyEntity body) {
        Session s = ACTIVE.get(body.getUUID());
        if (s == null || s.phase != Phase.HOLD) return false;
        if (!ready(body) || body.level() != s.level || !targetValid(body, s.target)) {
            cancel(body); return false;
        }
        if (!ScriptedGrab.release(body, s.target, true)) { cancel(body); return false; }
        stop(body);
        s.phase = Phase.DELAY;
        s.deadline = s.level.getGameTime() + CLEAVE_DELAY;
        EnchainSequence.onThrow(body, s.target);
        if (s.damaging) {
            var data = body.getPersistentData();
            double previous = data.getDouble("Damage");
            boolean attack = data.getBoolean("attack");
            try {
                data.putDouble("Damage", CLEAVE_BASE);
                data.putBoolean("attack", false);
                DamageFixProcedure.execute(body);
                s.damage = (float) data.getDouble("Damage");
            } finally {
                data.putDouble("Damage", previous);
                data.putBoolean("attack", attack);
            }
        }
        return true;
    }
    private static void delayedCleave(Session s) {
        if (!Float.isFinite(s.damage) || s.damage <= 0F
                || !targetValid(s.body, s.target) || !LogicAttackProcedure.execute(s.level, s.body, s.target)) return;
        var key = ResourceKey.create(Registries.DAMAGE_TYPE, new ResourceLocation("jujutsucraft", "damage_curse"));
        var holder = s.level.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(key);
        if (s.target.hurt(new DamageSource(holder, s.body), s.damage)) {
            s.level.sendParticles(JujutsucraftModParticleTypes.PARTICLE_SLASH.get(),
                    s.target.getX(), s.target.getY() + s.target.getBbHeight() * 0.5D, s.target.getZ(),
                    8, 0.35D, 0.45D, 0.35D, 0D);
            s.level.playSound(null, s.target.blockPosition(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 1F, 0.8F);
        }
    }
    private static void face(VesselBodyEntity body, LivingEntity target) {
        body.lookAt(Anchor.EYES, target.getBoundingBox().getCenter());
        body.setYHeadRot(body.getYRot());
        body.setYBodyRot(body.getYRot());
    }
    private static void stop(VesselBodyEntity body) {
        body.setSprinting(false);
        body.setDeltaMovement(0D, body.getDeltaMovement().y, 0D);
        body.hurtMarked = true;
    }
    public static void cancel(VesselBodyEntity body) {
        Session s = ACTIVE.remove(body.getUUID());
        if (s == null) return;
        ScriptedGrab.release(s.body, s.target, false);
        if (!s.body.isRemoved()) {
            stop(s.body);
            s.body.setPossessionSkill(s.oldSkill);
        }
        EnchainSequence.onRushEnd(s.body);
    }
    // Ensure no saved no-AI vessel or held victim survives a world/dimension removal.
    @SubscribeEvent public static void onLeave(EntityLeaveLevelEvent event) {
        if (event.getLevel().isClientSide()) return;
        for (Session s : List.copyOf(ACTIVE.values())) {
            if (event.getEntity() == s.body || event.getEntity() == s.target) cancel(s.body);
        }
    }
    @SubscribeEvent public static void onDeath(LivingDeathEvent event) {
        if (event.getEntity().level().isClientSide()) return;
        for (Session s : List.copyOf(ACTIVE.values())) {
            if (event.getEntity() == s.body || event.getEntity() == s.target) cancel(s.body);
        }
    }
}
