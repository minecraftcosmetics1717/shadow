package com.ghosts.abyss.ishigori;

import com.ghosts.abyss.ishigori.beam.DischargeBeamEntity;
import com.ghosts.abyss.ishigori.beam.DischargeBeamMovement;
import com.ghosts.abyss.technique.TechniqueCooldownManager;
import com.ghosts.abyss.vessel.VesselAwakening;
import com.ghosts.abyss.vessel.VesselPossession;
import net.mcreator.jujutsucraft.init.JujutsucraftModMobEffects;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraftforge.registries.ForgeRegistries;

/** One accepted JC cast, four short independently aimed bursts. */
public final class RapidGraniteBlast {
    public static final int SKILL = 1207;
    public static final double CE_COST = 160D;
    public static final int SHOTS = 4;
    public static final int WINDUP_TICKS = 3;
    public static final int SHOT_INTERVAL_TICKS = 10;
    public static final int SHOT_DURATION_TICKS = 4;
    public static final int COOLDOWN_TICKS = 100;
    public static final float RADIUS = .325F;
    public static final float RANGE = 48F;
    public static final float BASE_DAMAGE = 12F;
    private static final int LAST_SHOT_TICK = WINDUP_TICKS + (SHOTS - 1) * SHOT_INTERVAL_TICKS;
    private static final int END_TICK = LAST_SHOT_TICK + SHOT_DURATION_TICKS + 2;

    private RapidGraniteBlast() {}

    public static void tick(ServerPlayer player) {
        var data = player.getPersistentData();
        if (data.getDouble("skill") != SKILL) return;
        if (!player.isAlive() || player.isSpectator() || VesselAwakening.isAwakening(player)
                || VesselPossession.isActive(player)) {
            finish(player);
            return;
        }
        int tick = (int) data.getDouble("cnt1") + 1;
        data.putDouble("cnt1", tick);
        if (tick >= END_TICK) {
            finish(player);
            return;
        }
        player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 3, 1, false, false, false));
        if (tick < WINDUP_TICKS || tick > LAST_SHOT_TICK
                || (tick - WINDUP_TICKS) % SHOT_INTERVAL_TICKS != 0) return;

        // Native JC already deducted the displayed CE cost at cast acceptance.
        // Each shot samples the current aim, then holds that direction for its short lifetime.
        float damage = GraniteBlast.scaledDamage(player, BASE_DAMAGE);
        var beam = new DischargeBeamEntity(player, SKILL, SHOT_DURATION_TICKS, RADIUS, RANGE, damage, true, 0F);
        if (!player.serverLevel().addFreshEntity(beam)) {
            finish(player);
            return;
        }
        DischargeBeamMovement.lock(player);
        if (tick == WINDUP_TICKS && !player.isCreative()) {
            TechniqueCooldownManager.startCooldown(player, SKILL, COOLDOWN_TICKS + END_TICK - tick);
        }
        var sound = ForgeRegistries.SOUND_EVENTS.getValue(new ResourceLocation("jujutsucraft", "beam"));
        if (sound != null) {
            player.serverLevel().playSound(null, player.blockPosition(), sound, SoundSource.PLAYERS, .7F, 1.3F);
        }
    }

    private static void finish(ServerPlayer player) {
        var data = player.getPersistentData();
        if (data.getDouble("skill") != SKILL) return;
        data.putDouble("skill", 0D);
        data.putBoolean("PRESS_Z", false);
        player.removeEffect(JujutsucraftModMobEffects.CURSED_TECHNIQUE.get());
    }
}
