package com.ghosts.abyss.ishigori;

import com.ghosts.abyss.ishigori.beam.DischargeBeamEntity;
import com.ghosts.abyss.ishigori.beam.DischargeBeamMovement;
import com.ghosts.abyss.technique.TechniqueCooldownManager;
import com.ghosts.abyss.vessel.VesselAwakening;
import com.ghosts.abyss.vessel.VesselPossession;
import net.mcreator.jujutsucraft.init.JujutsucraftModMobEffects;
import net.mcreator.jujutsucraft.network.JujutsucraftModVariables;
import net.mcreator.jujutsucraft.procedures.DamageFixProcedure;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraftforge.registries.ForgeRegistries;

/** Server-side charge/release controller. JC still owns initial skill acceptance and CE cost. */
public final class GraniteBlast {
    public static final int SKILL = 1205;
    public static final int WINDUP_TICKS = 4, MAX_CHARGE_TICKS = 50;
    public static final int MIN_FIRE_TICKS = 4, MAX_FIRE_TICKS = 40;
    public static final int COOLDOWN_TICKS = 100;
    public static final double CE_PER_CHARGE_TICK = 2D;
    public static final float MIN_RADIUS = .225F, MAX_RADIUS = 1.5F;
    public static final float MAX_LENGTH = 48F;
    private static final String BEAM_UUID = "abyss_granite_beam";
    private static final String RELEASE_PENDING = "abyss_granite_release_pending";
    private GraniteBlast() {}

    public static void tick(ServerPlayer player) {
        var d = player.getPersistentData();
        if (!player.isAlive() || player.isSpectator() || VesselAwakening.isAwakening(player)
                || VesselPossession.isActive(player)) {
            finish(player);
            return;
        }
        // cnt3 is reset by JC at the beginning of every accepted cast.
        if (d.getDouble("cnt3") > 0D) {
            Entity beam = d.hasUUID(BEAM_UUID) ? player.serverLevel().getEntity(d.getUUID(BEAM_UUID)) : null;
            if (!(beam instanceof DischargeBeamEntity active) || active.isRemoved()) {
                finish(player);
                return;
            }
            DischargeBeamMovement.lock(player);
            return;
        }
        int ticks = (int)d.getDouble("cnt1") + 1;
        d.putDouble("cnt1", ticks);
        if (ticks == 1) {
            d.remove(BEAM_UUID);
            d.remove(RELEASE_PENDING);
            player.serverLevel().playSound(null, player.blockPosition(), SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, .8F, 1.4F);
        }
        player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 3, 2, false, false, false));
        if (ticks < WINDUP_TICKS) {
            if (d.getBoolean("PRESS_Z")) chargeParticles(player, 0, ticks);
            return;
        }
        int charge = Math.min(MAX_CHARGE_TICKS, Math.max(0, (int)Math.round(d.getDouble("cnt6") * 10D)));
        if (!d.getBoolean(RELEASE_PENDING) && d.getBoolean("PRESS_Z")) {
            // Hold at maximum without draining CE indefinitely; fire on release.
            if (charge >= MAX_CHARGE_TICKS) {
                chargeParticles(player, charge, ticks);
                return;
            }
            if (consumeChargeEnergy(player)) {
                d.putDouble("cnt6", (charge + 1) / 10D);
                chargeParticles(player, charge + 1, ticks);
                return;
            }
        }
        // Latch the release (or energy exhaustion) once. A charged cast held
        // in the air waits for real ground contact; re-pressing cannot restart
        // charging or drain extra CE while waiting to land.
        d.putBoolean(RELEASE_PENDING, true);
        if (charge > 0 && !player.onGround()) {
            // The stored charge is still visible while awaiting ground contact.
            chargeParticles(player, charge, ticks);
            return;
        }
        float fraction = charge / (float)MAX_CHARGE_TICKS;
        float radius = MIN_RADIUS + (MAX_RADIUS - MIN_RADIUS) * fraction;
        int duration = Math.round(MIN_FIRE_TICKS + (MAX_FIRE_TICKS - MIN_FIRE_TICKS) * fraction);
        float damage = scaledDamage(player, 18F * (1F + .5F * fraction));
        var beam = new DischargeBeamEntity(player, SKILL, duration, radius, MAX_LENGTH, damage, false, fraction);
        if (!player.serverLevel().addFreshEntity(beam)) {
            finish(player);
            return;
        }
        d.putUUID(BEAM_UUID, beam.getUUID());
        d.putDouble("cnt3", 1D);
        d.remove(RELEASE_PENDING);
        DischargeBeamMovement.lock(player);
        if (!player.isCreative()) TechniqueCooldownManager.startCooldown(player, SKILL, COOLDOWN_TICKS + duration);
        var sound = ForgeRegistries.SOUND_EVENTS.getValue(new ResourceLocation("jujutsucraft", "beam"));
        if (sound != null) player.serverLevel().playSound(null, player.blockPosition(), sound, SoundSource.PLAYERS, 1F, 1F);
    }

    static void chargeParticles(ServerPlayer player, int charge, int ticks) {
        boolean full = charge >= MAX_CHARGE_TICKS;
        // Show the very first windup and the exact tick maximum charge is reached.
        // Afterwards emit a small burst every three ticks, not every render frame.
        boolean justReachedFull = full && ticks == WINDUP_TICKS + MAX_CHARGE_TICKS - 1;
        if (ticks != 1 && ticks % 3 != 0 && !justReachedFull) return;
        var forehead = player.getEyePosition().add(0D, .12D, 0D)
                .add(player.getLookAngle().normalize().scale(.45D));
        player.serverLevel().sendParticles(full ? ParticleTypes.ENCHANTED_HIT : ParticleTypes.CRIT,
                forehead.x, forehead.y, forehead.z, full ? 5 : 3,
                .13D, .10D, .13D, .025D);
    }

    static boolean consumeChargeEnergy(ServerPlayer p) {
        if (p.isCreative()) return true;
        var v = p.getCapability(JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY).orElse(null);
        if (v == null || v.PlayerCursePower + v.PlayerCursePowerChange < CE_PER_CHARGE_TICK + 1D
                || v.PlayerCursePower < CE_PER_CHARGE_TICK) return false;
        v.PlayerCursePower -= CE_PER_CHARGE_TICK;
        v.syncPlayerVariables(p);
        return true;
    }

    static float scaledDamage(ServerPlayer p, float base) {
        var d = p.getPersistentData();
        double oldDamage = d.getDouble("Damage");
        boolean oldAttack = d.getBoolean("attack");
        try {
            d.putBoolean("attack", false);
            d.putDouble("Damage", base);
            DamageFixProcedure.execute(p);
            double damage = d.getDouble("Damage");
            return Double.isFinite(damage) ? (float)Math.max(0D, damage) : base;
        } finally {
            d.putDouble("Damage", oldDamage);
            d.putBoolean("attack", oldAttack);
        }
    }

    private static void finish(ServerPlayer p) {
        var d = p.getPersistentData();
        if (d.hasUUID(BEAM_UUID)) {
            Entity e = p.serverLevel().getEntity(d.getUUID(BEAM_UUID));
            if (e instanceof DischargeBeamEntity beam && beam.belongsTo(p)) beam.discard();
        }
        d.remove(BEAM_UUID);
        d.remove(RELEASE_PENDING);
        if (d.getDouble("skill") != SKILL) return;
        d.putDouble("skill", 0D);
        d.putBoolean("PRESS_Z", false);
        p.removeEffect(JujutsucraftModMobEffects.CURSED_TECHNIQUE.get());
    }
}
