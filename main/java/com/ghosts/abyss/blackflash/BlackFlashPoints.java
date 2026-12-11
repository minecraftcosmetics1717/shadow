package com.ghosts.abyss.blackflash;

import com.ghosts.abyss.network.ModNetwork;
import com.ghosts.abyss.network.PacketSyncBlackFlashData;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.registries.ForgeRegistries;

public class BlackFlashPoints {
    public static final String KEY_EXP = "bf_exp";
    public static final String KEY_CHANCE_TIER = "bf_chance_tier";
    public static final String KEY_FATIGUE_TIER = "bf_fatigue_tier";
    public static final String KEY_ENERGY_TIER = "bf_energy_tier";
    public static final String KEY_BRAIN_TIER = "bf_brain_tier";
    public static final String KEY_AT_WILL_UNLOCKED = "bf_at_will_unlocked";
    public static final String KEY_AT_WILL_CHARGED = "bf_at_will_charged";
    public static final String KEY_AT_WILL_COOLDOWN_END = "bf_at_will_cooldown_end";
    public static final int MAX_CHANCE_TIER = 0;
    public static final int MAX_FATIGUE_TIER = 4;
    public static final int MAX_ENERGY_TIER = 3;
    public static final int MAX_BRAIN_TIER = 3;
    public static final int TIER_COST = 5;
    public static final int CAPSTONE_COST = 20;
    public static final long AT_WILL_COOLDOWN = 1200L;
    private static int clientExp, clientFatigueTier, clientEnergyTier, clientBrainTier;

    /** Refund retired purchases exactly once by clearing their old saved fields.
     * Keep packet shape and public API for older callers; no longer award either perk. */
    private static void retireOldPerks(ServerPlayer p) {
        CompoundTag d = p.getPersistentData();
        int oldTier = Math.max(0, Math.min(5, d.getInt(KEY_CHANCE_TIER)));
        int refund = oldTier * TIER_COST + (d.getBoolean(KEY_AT_WILL_UNLOCKED) ? CAPSTONE_COST : 0);
        if (refund > 0) {
            long total = (long)d.getInt(KEY_EXP) + refund;
            d.putInt(KEY_EXP, (int)Math.min(Integer.MAX_VALUE, total));
        }
        d.remove(KEY_CHANCE_TIER);
        d.remove(KEY_AT_WILL_UNLOCKED);
        d.remove(KEY_AT_WILL_CHARGED);
        d.remove(KEY_AT_WILL_COOLDOWN_END);
    }
    public static int getExp(ServerPlayer p) { retireOldPerks(p); return p.getPersistentData().getInt(KEY_EXP); }
    public static int getChanceTier(ServerPlayer p) { return 0; }
    public static int getFatigueTier(ServerPlayer p) { return p.getPersistentData().getInt(KEY_FATIGUE_TIER); }
    public static int getEnergyTier(ServerPlayer p) { return p.getPersistentData().getInt(KEY_ENERGY_TIER); }
    public static int getBrainTier(ServerPlayer p) { return p.getPersistentData().getInt(KEY_BRAIN_TIER); }
    public static boolean isAtWillUnlocked(ServerPlayer p) { return false; }
    public static boolean isAtWillCharged(ServerPlayer p) { return false; }
    public static long getAtWillCooldownEnd(ServerPlayer p) { return 0L; }
    public static int getBonusRolls(ServerPlayer p) { return 0; }
    public static int getBonusEnergy(ServerPlayer p) { return getEnergyTier(p) * 150; }
    public static int getBonusFatigueTicks(ServerPlayer p) { return getFatigueTier(p) * 600; }
    public static int getBonusBrainTicks(ServerPlayer p) {
        return switch (getBrainTier(p)) { case 1 -> 300; case 2 -> 600; case 3 -> 1200; default -> 0; };
    }
    public static void onBlackFlash(ServerPlayer p) {
        int exp = getExp(p);
        if (exp < Integer.MAX_VALUE) p.getPersistentData().putInt(KEY_EXP, exp + 1);
    }
    public static void applyFatigueBrainBonus(ServerPlayer p) {
        long tick = p.level().getGameTime();
        if (p.getPersistentData().getLong("bf_last_bonus_tick") == tick) return;
        p.getPersistentData().putLong("bf_last_bonus_tick", tick);
        int fatBonus = getBonusFatigueTicks(p), brainBonus = getBonusBrainTicks(p);
        if (fatBonus > 0) reduceEffect(p, "fatigue", fatBonus);
        if (brainBonus > 0) reduceEffect(p, "brain_damage", brainBonus);
    }
    private static void reduceEffect(ServerPlayer p, String id, int ticks) {
        MobEffect fx = ForgeRegistries.MOB_EFFECTS.getValue(new ResourceLocation("jujutsucraft", id));
        if (fx == null || !p.hasEffect(fx)) return;
        MobEffectInstance inst = p.getEffect(fx);
        if (inst == null) return;
        int duration = Math.max(0, inst.getDuration() - ticks);
        p.removeEffect(fx);
        if (duration > 0) p.addEffect(new MobEffectInstance(fx, duration, inst.getAmplifier(), inst.isAmbient(), inst.isVisible()));
    }
    public static boolean canActivateAtWill(ServerPlayer p) { return false; }
    public static boolean activateAtWill(ServerPlayer p) { retireOldPerks(p); return false; }
    public static void consumeAtWillCharge(ServerPlayer p) { retireOldPerks(p); }
    public static boolean purchaseTier(ServerPlayer p, String key, int maxTier) {
        int allowed = switch (key) {
            case KEY_FATIGUE_TIER -> MAX_FATIGUE_TIER;
            case KEY_ENERGY_TIER -> MAX_ENERGY_TIER;
            case KEY_BRAIN_TIER -> MAX_BRAIN_TIER;
            default -> 0;
        };
        int exp = getExp(p);
        if (allowed == 0) return false;
        CompoundTag d = p.getPersistentData();
        int tier = d.getInt(key);
        if (tier < Math.min(allowed, maxTier) && exp >= TIER_COST) {
            d.putInt(key, tier + 1);
            d.putInt(KEY_EXP, exp - TIER_COST);
            return true;
        }
        return false;
    }
    public static boolean purchaseAtWill(ServerPlayer p) { retireOldPerks(p); return false; }
    public static void sync(ServerPlayer p) {
        int exp = getExp(p);
        ModNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> p),
                new PacketSyncBlackFlashData(exp, 0, getFatigueTier(p), getEnergyTier(p), getBrainTier(p), false, false, 0L));
    }
    public static void setClientData(int exp, int chanceTier, int fatigueTier, int energyTier, int brainTier,
                                     boolean atWillUnlocked, boolean atWillCharged, long atWillCooldownEnd) {
        clientExp = exp;
        clientFatigueTier = fatigueTier;
        clientEnergyTier = energyTier;
        clientBrainTier = brainTier;
    }
    public static int getClientExp() { return clientExp; }
    public static int getClientChanceTier() { return 0; }
    public static int getClientFatigueTier() { return clientFatigueTier; }
    public static int getClientEnergyTier() { return clientEnergyTier; }
    public static int getClientBrainTier() { return clientBrainTier; }
    public static boolean isClientAtWillUnlocked() { return false; }
    public static boolean isClientAtWillCharged() { return false; }
    public static long getClientAtWillCooldownEnd() { return 0L; }
}
