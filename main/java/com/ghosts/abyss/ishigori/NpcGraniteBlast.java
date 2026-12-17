package com.ghosts.abyss.ishigori;

import com.ghosts.abyss.ishigori.beam.DischargeBeamEntity;
import com.ghosts.abyss.ishigori.beam.DischargeBeamMovement;
import com.ghosts.abyss.ishigori.beam.MultipleDischargeEntity;
import net.mcreator.jujutsucraft.entity.IshigoriRyuEntity;
import net.mcreator.jujutsucraft.init.JujutsucraftModMobEffects;
import net.mcreator.jujutsucraft.procedures.DamageFixProcedure;
import net.mcreator.jujutsucraft.procedures.GetDistanceProcedure;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.registries.ForgeRegistries;

/** Only the NPC cast lifecycle; native JC AI still initiates the attack. */
public final class NpcGraniteBlast {
    private static final String CONTROLLER = "abyss_npc_granite_controller";
    private static final String PENDING = "abyss_npc_granite_pending";
    private static final int WINDUP = 8, MAX_GROUND_WAIT = 40;
    private static final int MAX_CHARGE = GraniteBlast.MAX_CHARGE_TICKS;
    private NpcGraniteBlast() {}
    public static boolean supports(int skill) {
        return skill == GraniteBlast.SKILL || skill == RapidGraniteBlast.SKILL || skill == MultipleGraniteBlast.SKILL;
    }

    public static void tick(IshigoriRyuEntity npc) {
        if (!(npc.level() instanceof ServerLevel level)) return;
        var d = npc.getPersistentData();
        int skill = (int)d.getDouble("skill");
        if (!supports(skill)) return;
        if (!npc.isAlive() || npc.isNoAi() || !npc.hasEffect(JujutsucraftModMobEffects.CURSED_TECHNIQUE.get())) {
            finish(npc, level, skill); return;
        }
        LivingEntity target = npc.getTarget();
        boolean hasTarget = target != null && target.isAlive() && !target.isSpectator() && target.level() == level;
        if (d.getDouble("cnt1") == 0D) {
            d.remove(CONTROLLER); d.remove(PENDING);
            // JC chooses 1205 or 1206. Add a short-range 1207 alternative only
            // on the first tick of a standard cast, never replace a domain or melee.
            if (skill == GraniteBlast.SKILL && hasTarget && GetDistanceProcedure.execute(npc) <= 20D
                    && npc.getRandom().nextInt(4) == 0) {
                skill = RapidGraniteBlast.SKILL;
                d.putDouble("skill", skill);
            }
            d.putDouble("cnt3", 0D); d.putDouble("cnt6", 0D);
            d.putBoolean("PRESS_Z", false);
            if (skill != RapidGraniteBlast.SKILL)
                level.playSound(null, npc.blockPosition(), SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, .8F, 1.4F);
        }
        if (hasTarget) aim(npc, target);
        if (skill == RapidGraniteBlast.SKILL) {
            rapid(npc, level, hasTarget); return;
        }
        if (d.getDouble("cnt3") > 0D) {
            // Both controllers remove themselves when finished or interrupted.
            Entity beam = d.hasUUID(CONTROLLER) ? level.getEntity(d.getUUID(CONTROLLER)) : null;
            boolean live = beam instanceof DischargeBeamEntity standard && standard.belongsTo(npc) && !standard.isRemoved()
                    || beam instanceof MultipleDischargeEntity multiple && multiple.isOwnedBy(npc) && !multiple.isRemoved();
            if (!live) { finish(npc, level, skill); return; }
            if (!(beam instanceof MultipleDischargeEntity multiple) || multiple.isLaunching()) DischargeBeamMovement.lock(npc);
            return;
        }
        if (!hasTarget) { finish(npc, level, skill); return; }
        int tick = (int)d.getDouble("cnt1") + 1;
        d.putDouble("cnt1", tick);
        npc.getNavigation().stop();
        npc.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 3, 5, false, false, false));
        int charge = Math.max(0, Math.min(MAX_CHARGE, (int)Math.round(d.getDouble("cnt6") * 10D)));
        if (tick < WINDUP) { particles(npc, level, charge, tick); return; }
        // Same charge decision as JC: charge at range when the target is not
        // currently threatening with a damaging nonphysical technique.
        var td = target.getPersistentData();
        boolean safeToCharge = GetDistanceProcedure.execute(npc) > 8D
                && (td.getDouble("skill") == 0D || td.getBoolean("attack") || td.getDouble("Damage") == 0D);
        if (!d.getBoolean(PENDING) && safeToCharge && charge < MAX_CHARGE) {
            charge++;
            d.putDouble("cnt6", charge / 10D);
            particles(npc, level, charge, tick);
            if (charge < MAX_CHARGE) return;
        }
        if (!d.getBoolean(PENDING)) { d.putBoolean(PENDING, true); d.putDouble("cnt2", 0D); }
        // Ground contact is required before release. Bound the wait so a
        // levitating or knocked-back NPC cannot get stuck in a cast indefinitely.
        if (!npc.onGround()) {
            d.putDouble("cnt2", d.getDouble("cnt2") + 1D);
            particles(npc, level, charge, tick);
            if (d.getDouble("cnt2") >= MAX_GROUND_WAIT) finish(npc, level, skill);
            return;
        }
        float fraction = charge / (float)MAX_CHARGE;
        float damage = scaledDamage(npc, 18F * (1F + .5F * fraction));
        Entity beam;
        int cooldown;
        if (skill == MultipleGraniteBlast.SKILL) {
            beam = new MultipleDischargeEntity(npc, fraction, damage);
            cooldown = MultipleGraniteBlast.COOLDOWN_TICKS;
        } else {
            int duration = Math.round(GraniteBlast.MIN_FIRE_TICKS + (GraniteBlast.MAX_FIRE_TICKS - GraniteBlast.MIN_FIRE_TICKS) * fraction);
            float radius = GraniteBlast.MIN_RADIUS + (GraniteBlast.MAX_RADIUS - GraniteBlast.MIN_RADIUS) * fraction;
            beam = new DischargeBeamEntity(npc, skill, duration, radius, GraniteBlast.MAX_LENGTH, damage, false, fraction);
            cooldown = GraniteBlast.COOLDOWN_TICKS + duration;
        }
        if (!level.addFreshEntity(beam)) { finish(npc, level, skill); return; }
        d.putUUID(CONTROLLER, beam.getUUID()); d.putDouble("cnt3", 1D); d.remove(PENDING);
        DischargeBeamMovement.lock(npc); cooldown(npc, cooldown);
        playBeam(level, npc, 1F, skill == MultipleGraniteBlast.SKILL ? .9F : 1F);
    }

    private static void rapid(IshigoriRyuEntity npc, ServerLevel level, boolean hasTarget) {
        var d = npc.getPersistentData();
        int tick = (int)d.getDouble("cnt1") + 1;
        d.putDouble("cnt1", tick);
        int last = RapidGraniteBlast.WINDUP_TICKS + (RapidGraniteBlast.SHOTS - 1) * RapidGraniteBlast.SHOT_INTERVAL_TICKS;
        int end = last + RapidGraniteBlast.SHOT_DURATION_TICKS + 2;
        if (tick >= end || !hasTarget) { finish(npc, level, RapidGraniteBlast.SKILL); return; }
        npc.getNavigation().stop();
        npc.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 3, 1, false, false, false));
        if (tick < RapidGraniteBlast.WINDUP_TICKS || tick > last
                || (tick - RapidGraniteBlast.WINDUP_TICKS) % RapidGraniteBlast.SHOT_INTERVAL_TICKS != 0) return;
        if (!npc.onGround()) return;
        float damage = scaledDamage(npc, RapidGraniteBlast.BASE_DAMAGE);
        var beam = new DischargeBeamEntity(npc, RapidGraniteBlast.SKILL, RapidGraniteBlast.SHOT_DURATION_TICKS,
                RapidGraniteBlast.RADIUS, RapidGraniteBlast.RANGE, damage, true, 0F);
        if (!level.addFreshEntity(beam)) { finish(npc, level, RapidGraniteBlast.SKILL); return; }
        DischargeBeamMovement.lock(npc);
        if (d.getDouble("cnt3") == 0D) {
            d.putDouble("cnt3", 1D);
            cooldown(npc, RapidGraniteBlast.COOLDOWN_TICKS + end - tick);
        }
        playBeam(level, npc, .7F, 1.3F);
    }
    private static void aim(IshigoriRyuEntity npc, LivingEntity target) {
        // The native Ryu procedure aims toward the target; compensate for
        // Abyss's forehead origin rather than aiming from the feet.
        Vec3 aim = target.getBoundingBox().getCenter();
        Vec3 delta = aim.subtract(npc.getEyePosition().add(0D, .12D, 0D));
        if (delta.lengthSqr() < 1E-8D) return;
        float yaw = (float)(Math.toDegrees(Math.atan2(delta.z, delta.x)) - 90D);
        float pitch = (float)-Math.toDegrees(Math.atan2(delta.y, delta.horizontalDistance()));
        npc.setYRot(yaw); npc.setXRot(pitch); npc.setYHeadRot(yaw); npc.setYBodyRot(yaw);
    }
    private static void particles(IshigoriRyuEntity npc, ServerLevel level, int charge, int ticks) {
        boolean full = charge >= MAX_CHARGE;
        if (!full && ticks != 1 && ticks % 3 != 0) return;
        Vec3 p = npc.getEyePosition().add(0D,.12D,0D).add(npc.getLookAngle().normalize().scale(.45D));
        level.sendParticles(full ? ParticleTypes.ENCHANTED_HIT : ParticleTypes.CRIT,
                p.x,p.y,p.z,full ? 5 : 3,.13D,.10D,.13D,.025D);
    }
    private static float scaledDamage(IshigoriRyuEntity npc, float base) {
        var d = npc.getPersistentData();
        double old = d.getDouble("Damage"); boolean physical = d.getBoolean("attack");
        try {
            d.putBoolean("attack", false); d.putDouble("Damage", base);
            DamageFixProcedure.execute(npc);
            double scaled = d.getDouble("Damage");
            return Double.isFinite(scaled) ? (float)Math.max(0D, scaled) : base;
        } finally { d.putDouble("Damage", old); d.putBoolean("attack", physical); }
    }
    private static void cooldown(IshigoriRyuEntity npc, int ticks) {
        var effect = JujutsucraftModMobEffects.COOLDOWN_TIME.get();
        var current = npc.getEffect(effect);
        if (current == null || current.getDuration() < ticks)
            npc.addEffect(new MobEffectInstance(effect, ticks, current == null ? 0 : current.getAmplifier(), false, false, false));
    }
    private static void playBeam(ServerLevel level, IshigoriRyuEntity npc, float volume, float pitch) {
        var sound = ForgeRegistries.SOUND_EVENTS.getValue(new ResourceLocation("jujutsucraft", "beam"));
        if (sound != null) level.playSound(null, npc.blockPosition(), sound, SoundSource.PLAYERS, volume, pitch);
    }
    private static void finish(IshigoriRyuEntity npc, ServerLevel level, int skill) {
        var d = npc.getPersistentData();
        if (d.hasUUID(CONTROLLER)) {
            Entity e = level.getEntity(d.getUUID(CONTROLLER));
            if (e instanceof DischargeBeamEntity beam && beam.belongsTo(npc)) beam.discard();
            else if (e instanceof MultipleDischargeEntity beam && beam.isOwnedBy(npc)) beam.discard();
        }
        d.remove(CONTROLLER); d.remove(PENDING);
        if (d.getDouble("skill") != skill) return;
        d.putDouble("skill", 0D); d.putBoolean("PRESS_Z", false);
        d.putDouble("cnt1", 0D); d.putDouble("cnt2", 0D); d.putDouble("cnt3", 0D); d.putDouble("cnt6", 0D);
        npc.removeEffect(JujutsucraftModMobEffects.CURSED_TECHNIQUE.get());
    }
}
