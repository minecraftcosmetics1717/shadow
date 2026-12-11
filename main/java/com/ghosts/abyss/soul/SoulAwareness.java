package com.ghosts.abyss.soul;

import net.mcreator.jujutsucraft.entity.MahitoEntity;
import net.mcreator.jujutsucraft.init.JujutsucraftModMobEffects;
import net.mcreator.jujutsucraft.network.JujutsucraftModVariables;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

public final class SoulAwareness {
    public static final int MAX = 50;
    public static final int MAHITO_BONUS = 30;
    public static final int SIX_EYES_BONUS = 15;
    public static final int HEAVENLY_RESTRICTION_BONUS = 50;

    // Retain the original storage key, but it now stores earned awareness only.
    public static final String KEY = "abyss_soul_awareness";
    public static final String INITIALIZED = "abyss_soul_awareness_initialized";
    public static final String MIGRATED = "abyss_soul_awareness_separated";
    public static final String LEGACY_TOTAL = "abyss_soul_awareness_legacy_total";
    public static final String CLIENT_BONUS = "abyss_soul_awareness_innate";

    private SoulAwareness() {}

    private static int clamp(int amount) {
        return Math.max(0, Math.min(MAX, amount));
    }

    /** Effective awareness used by existing combat callers. Preserve their 0–50 range. */
    public static int get(LivingEntity entity) {
        return clamp(getEarned(entity) + getInnateBonus(entity));
    }

    public static int getEarned(LivingEntity entity) {
        initialize(entity);
        return clamp(entity.getPersistentData().getInt(KEY));
    }

    /** Innate awareness is derived from current traits, never permanently granted. */
    public static int getInnateBonus(LivingEntity entity) {
        if (entity.level().isClientSide && entity instanceof Player) {
            return clamp(entity.getPersistentData().getInt(CLIENT_BONUS));
        }
        int bonus = entity instanceof MahitoEntity ? MAHITO_BONUS : 0;
        if (entity instanceof Player player) {
            var vars = player.getCapability(JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY).orElse(null);
            if (vars != null) {
                if (vars.PlayerCurseTechnique == 15.0D || vars.PlayerCurseTechnique2 == 15.0D) {
                    bonus = Math.max(bonus, MAHITO_BONUS);
                }
                if (vars.FlagSixEyes) bonus = Math.max(bonus, SIX_EYES_BONUS);
            }
        }
        var physicalGifted = entity.getEffect(JujutsucraftModMobEffects.PHYSICAL_GIFTED_EFFECT.get());
        if (physicalGifted != null && physicalGifted.getAmplifier() > 0) {
            bonus = Math.max(bonus, HEAVENLY_RESTRICTION_BONUS);
        }
        // Preserve the old strongest-trait policy, rather than stacking innate bonuses.
        return bonus;
    }

    /** Set earned awareness, not the temporary effective total. */
    public static void set(LivingEntity entity, int value) {
        if (entity.level().isClientSide) return;
        initialize(entity);
        entity.getPersistentData().putInt(KEY, clamp(value));
    }

    public static void add(LivingEntity entity, int amount) {
        long total = (long) getEarned(entity) + amount;
        set(entity, (int) Math.max(0L, Math.min(MAX, total)));
    }

    /** Migrate once. Old data recorded only the maximum of earned and innate awareness. */
    public static void initialize(LivingEntity entity) {
        if (entity.level().isClientSide) return;
        CompoundTag data = entity.getPersistentData();
        if (data.getBoolean(MIGRATED)) return;
        int earned = 0;
        if (data.getBoolean(INITIALIZED) || data.contains(KEY)) {
            // Wait for the capability rather than guessing a player's old trait floor.
            if (entity instanceof Player player && !player.getCapability(
                    JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY).isPresent()) return;
            int oldTotal = clamp(data.getInt(KEY));
            data.putInt(LEGACY_TOTAL, oldTotal);
            earned = Math.max(0, oldTotal - getInnateBonus(entity));
        }
        data.putInt(KEY, earned);
        data.putBoolean(INITIALIZED, true);
        data.putBoolean(MIGRATED, true);
    }

    public static double damageMultiplier(LivingEntity attacker, LivingEntity defender) {
        int attackAwareness = get(attacker);
        int defenseAwareness = get(defender);
        double attackPower = 1.25 + 0.025 * (attackAwareness - 30);
        double defenseFactor = Math.pow(1.0 - defenseAwareness / 50.0, 2.0);
        double minimumDamage = 0.10 * (attackAwareness / 50.0);
        return Math.max(minimumDamage, attackPower * defenseFactor);
    }

    public static float calculateDamage(LivingEntity attacker, LivingEntity defender) {
        return (float) (defender.getMaxHealth() * damageMultiplier(attacker, defender));
    }
}
