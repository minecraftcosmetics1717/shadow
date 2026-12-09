package com.ghosts.abyss.ishigori;

import com.ghosts.abyss.ishigori.beam.DischargeBeamMovement;
import com.ghosts.abyss.ishigori.beam.MultipleDischargeEntity;
import com.ghosts.abyss.technique.TechniqueCooldownManager;
import com.ghosts.abyss.vessel.VesselAwakening;
import com.ghosts.abyss.vessel.VesselPossession;
import net.mcreator.jujutsucraft.init.JujutsucraftModMobEffects;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraftforge.registries.ForgeRegistries;

/** JC pays the native 300 CE initial cost. Additional charge matches Granite Blast. */
public final class MultipleGraniteBlast {
    public static final int SKILL = 1206;
    public static final int COOLDOWN_TICKS = 150;
    private static final String CONTROLLER = "abyss_multiple_granite_controller";
    private static final String PENDING = "abyss_multiple_granite_pending";
    private MultipleGraniteBlast() {}

    public static void tick(ServerPlayer p) {
        var d = p.getPersistentData();
        if (d.getDouble("skill") != SKILL) return;
        if (!p.isAlive() || p.isSpectator() || VesselAwakening.isAwakening(p) || VesselPossession.isActive(p)) {
            finish(p); return;
        }
        if (d.getDouble("cnt3") > 0D) {
            Entity e = d.hasUUID(CONTROLLER) ? p.serverLevel().getEntity(d.getUUID(CONTROLLER)) : null;
            if (!(e instanceof MultipleDischargeEntity beam) || beam.isRemoved()) { finish(p); return; }
            if (beam.isLaunching()) DischargeBeamMovement.lock(p);
            return;
        }
        int ticks = (int)d.getDouble("cnt1") + 1;
        d.putDouble("cnt1", ticks);
        if (ticks == 1) {
            d.remove(CONTROLLER); d.remove(PENDING);
            p.serverLevel().playSound(null, p.blockPosition(), SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, .8F, 1.4F);
        }
        p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 3, 2, false, false, false));
        if (ticks < GraniteBlast.WINDUP_TICKS) {
            if (d.getBoolean("PRESS_Z")) GraniteBlast.chargeParticles(p, 0, ticks);
            return;
        }
        int charge = Math.min(GraniteBlast.MAX_CHARGE_TICKS, Math.max(0, (int)Math.round(d.getDouble("cnt6") * 10D)));
        if (!d.getBoolean(PENDING) && d.getBoolean("PRESS_Z")) {
            if (charge >= GraniteBlast.MAX_CHARGE_TICKS) { GraniteBlast.chargeParticles(p, charge, ticks); return; }
            if (GraniteBlast.consumeChargeEnergy(p)) {
                d.putDouble("cnt6", (charge + 1) / 10D);
                GraniteBlast.chargeParticles(p, charge + 1, ticks); return;
            }
        }
        d.putBoolean(PENDING, true);
        if (charge > 0 && !p.onGround()) { GraniteBlast.chargeParticles(p, charge, ticks); return; }
        float fraction = charge / (float)GraniteBlast.MAX_CHARGE_TICKS;
        float damage = GraniteBlast.scaledDamage(p, 18F * (1F + .5F * fraction));
        var beam = new MultipleDischargeEntity(p, fraction, damage);
        if (!p.serverLevel().addFreshEntity(beam)) { finish(p); return; }
        d.putUUID(CONTROLLER, beam.getUUID()); d.putDouble("cnt3", 1D); d.remove(PENDING);
        DischargeBeamMovement.lock(p);
        if (!p.isCreative()) TechniqueCooldownManager.startCooldown(p, SKILL, COOLDOWN_TICKS);
        var sound = ForgeRegistries.SOUND_EVENTS.getValue(new ResourceLocation("jujutsucraft", "beam"));
        if (sound != null) p.serverLevel().playSound(null, p.blockPosition(), sound, SoundSource.PLAYERS, 1F, .9F);
    }

    private static void finish(ServerPlayer p) {
        var d = p.getPersistentData();
        if (d.hasUUID(CONTROLLER)) {
            Entity e = p.serverLevel().getEntity(d.getUUID(CONTROLLER));
            if (e instanceof MultipleDischargeEntity beam && beam.isOwnedBy(p)) beam.discard();
        }
        boolean started=d.getDouble("cnt3")>0D && d.hasUUID(CONTROLLER);
        d.remove(CONTROLLER); d.remove(PENDING);
        if (d.getDouble("skill") != SKILL) return;
        if(started&&!p.isCreative())TechniqueCooldownManager.startCooldown(p,SKILL,COOLDOWN_TICKS);
        d.putDouble("skill", 0D); d.putBoolean("PRESS_Z", false);
        p.removeEffect(JujutsucraftModMobEffects.CURSED_TECHNIQUE.get());
    }
}
