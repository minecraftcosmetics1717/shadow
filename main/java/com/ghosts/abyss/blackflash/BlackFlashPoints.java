package com.ghosts.abyss.blackflash;

import com.ghosts.abyss.network.ModNetwork;
import com.ghosts.abyss.network.PacketSyncBlackFlashData;
import net.mcreator.jujutsucraft.network.JujutsucraftModVariables;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.registries.ForgeRegistries;

@Mod.EventBusSubscriber(modid = "abyss", bus = Mod.EventBusSubscriber.Bus.FORGE)
public class BlackFlashPoints {
    public static final String KEY_EXP = "bf_exp";
    public static final String KEY_CHANCE_TIER = "bf_chance_tier";
    public static final String KEY_FATIGUE_TIER = "bf_fatigue_tier";
    public static final String KEY_ENERGY_TIER = "bf_energy_tier";
    public static final String KEY_BRAIN_TIER = "bf_brain_tier";
    public static final String KEY_FOCUS_TIER = "bf_focus_tier";
    public static final String KEY_COMPOSURE_TIER = "bf_composure_tier";
    public static final String KEY_AT_WILL_UNLOCKED = "bf_at_will_unlocked";
    public static final String KEY_AT_WILL_CHARGED = "bf_at_will_charged";
    public static final String KEY_AT_WILL_COOLDOWN_END = "bf_at_will_cooldown_end";
    public static final int MAX_CHANCE_TIER = 0;
    public static final int MAX_FATIGUE_TIER = 4;
    public static final int MAX_ENERGY_TIER = 3;
    public static final int MAX_BRAIN_TIER = 3;
    public static final int MAX_FOCUS_TIER = 4;
    public static final int MAX_COMPOSURE_TIER = 4;
    public static final int TIER_COST = 5;
    public static final int CAPSTONE_COST = 20;
    public static final long AT_WILL_COOLDOWN = 1200L;
    private static int clientExp, clientFatigueTier, clientEnergyTier, clientBrainTier, clientFocusTier, clientComposureTier;

    private static void retireOldPerks(ServerPlayer p) {
        CompoundTag d = p.getPersistentData();
        int oldTier = Math.max(0, Math.min(5, d.getInt(KEY_CHANCE_TIER)));
        int refund = oldTier * TIER_COST + (d.getBoolean(KEY_AT_WILL_UNLOCKED) ? CAPSTONE_COST : 0);
        if (refund > 0) {
            long total = (long) d.getInt(KEY_EXP) + refund;
            d.putInt(KEY_EXP, (int) Math.min(Integer.MAX_VALUE, total));
        }
        d.remove(KEY_CHANCE_TIER);
        d.remove(KEY_AT_WILL_UNLOCKED);
        d.remove(KEY_AT_WILL_CHARGED);
        d.remove(KEY_AT_WILL_COOLDOWN_END);
    }
    private static int tier(ServerPlayer p, String key, int max) {
        return Math.max(0, Math.min(max, p.getPersistentData().getInt(key)));
    }
    public static int getExp(ServerPlayer p) { retireOldPerks(p); return Math.max(0, p.getPersistentData().getInt(KEY_EXP)); }
    public static int getChanceTier(ServerPlayer p) { return 0; }
    public static int getFatigueTier(ServerPlayer p) { return tier(p, KEY_FATIGUE_TIER, MAX_FATIGUE_TIER); }
    public static int getEnergyTier(ServerPlayer p) { return tier(p, KEY_ENERGY_TIER, MAX_ENERGY_TIER); }
    public static int getBrainTier(ServerPlayer p) { return tier(p, KEY_BRAIN_TIER, MAX_BRAIN_TIER); }
    public static int getFocusTier(ServerPlayer p) { return tier(p, KEY_FOCUS_TIER, MAX_FOCUS_TIER); }
    public static int getComposureTier(ServerPlayer p) { return tier(p, KEY_COMPOSURE_TIER, MAX_COMPOSURE_TIER); }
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
        int bonus = getBonusEnergy(p);
        if (bonus <= 0) return;
        p.getCapability(JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY).ifPresent(vars -> {
            double cap = vars.PlayerCursePowerMAX;
            if (vars.PlayerCursePowerFormer <= 0.0D || !Double.isFinite(cap) || cap <= 0.0D) return;
            double current = vars.PlayerCursePower;
            if (!Double.isFinite(current) || current >= cap) return;
            vars.PlayerCursePower = Math.min(cap, Math.max(0.0D, current) + bonus);
            vars.syncPlayerVariables(p);
        });
    }
    public static void applyFatigueBrainBonus(ServerPlayer p) {
        long tick = p.level().getGameTime();
        if (p.getPersistentData().contains("bf_last_bonus_tick") && p.getPersistentData().getLong("bf_last_bonus_tick") == tick) return;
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
        if (duration > 0) p.addEffect(new MobEffectInstance(fx, duration, inst.getAmplifier(), inst.isAmbient(), inst.isVisible(), inst.showIcon()));
    }
    // Retain legacy entry points so old callers and saved purchases remain compatible.
    public static boolean canActivateAtWill(ServerPlayer p) { return false; }
    public static boolean activateAtWill(ServerPlayer p) { retireOldPerks(p); return false; }
    public static void consumeAtWillCharge(ServerPlayer p) { retireOldPerks(p); }
    public static boolean purchaseTier(ServerPlayer p, String key, int maxTier) {
        int allowed = switch (key) {
            case KEY_FATIGUE_TIER -> MAX_FATIGUE_TIER;
            case KEY_ENERGY_TIER -> MAX_ENERGY_TIER;
            case KEY_BRAIN_TIER -> MAX_BRAIN_TIER;
            case KEY_FOCUS_TIER -> MAX_FOCUS_TIER;
            case KEY_COMPOSURE_TIER -> MAX_COMPOSURE_TIER;
            default -> 0;
        };
        int exp = getExp(p);
        if (allowed == 0) return false;
        CompoundTag d = p.getPersistentData();
        int tier = tier(p, key, allowed);
        if (tier >= Math.min(allowed, maxTier) || exp < TIER_COST) return false;
        d.putInt(key, tier + 1);
        d.putInt(KEY_EXP, exp - TIER_COST);
        return true;
    }
    public static boolean purchaseAtWill(ServerPlayer p) { retireOldPerks(p); return false; }
    public static void sync(ServerPlayer p) {
        int exp = getExp(p);
        ModNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> p),
                new PacketSyncBlackFlashData(exp, 0, getFatigueTier(p), getEnergyTier(p), getBrainTier(p), false, false, 0L,
                        getFocusTier(p), getComposureTier(p)));
    }
    public static void setClientData(int exp, int chanceTier, int fatigueTier, int energyTier, int brainTier,
                                     boolean atWillUnlocked, boolean atWillCharged, long atWillCooldownEnd) {
        setClientData(exp, chanceTier, fatigueTier, energyTier, brainTier, atWillUnlocked, atWillCharged, atWillCooldownEnd, 0, 0);
    }
    public static void setClientData(int exp, int chanceTier, int fatigueTier, int energyTier, int brainTier,
                                     boolean atWillUnlocked, boolean atWillCharged, long atWillCooldownEnd, int focusTier, int composureTier) {
        clientExp = Math.max(0, exp);
        clientFatigueTier = Math.max(0, Math.min(MAX_FATIGUE_TIER, fatigueTier));
        clientEnergyTier = Math.max(0, Math.min(MAX_ENERGY_TIER, energyTier));
        clientBrainTier = Math.max(0, Math.min(MAX_BRAIN_TIER, brainTier));
        clientFocusTier = Math.max(0, Math.min(MAX_FOCUS_TIER, focusTier));
        clientComposureTier = Math.max(0, Math.min(MAX_COMPOSURE_TIER, composureTier));
    }
    public static int getClientExp() { return clientExp; }
    public static int getClientChanceTier() { return 0; }
    public static int getClientFatigueTier() { return clientFatigueTier; }
    public static int getClientEnergyTier() { return clientEnergyTier; }
    public static int getClientBrainTier() { return clientBrainTier; }
    public static int getClientFocusTier() { return clientFocusTier; }
    public static int getClientComposureTier() { return clientComposureTier; }
    public static boolean isClientAtWillUnlocked() { return false; }
    public static boolean isClientAtWillCharged() { return false; }
    public static long getClientAtWillCooldownEnd() { return 0L; }

    @SubscribeEvent
    public static void onClone(PlayerEvent.Clone event) {
        CompoundTag old = event.getOriginal().getPersistentData();
        CompoundTag next = event.getEntity().getPersistentData();
        for (String key : new String[]{KEY_EXP, KEY_FATIGUE_TIER, KEY_ENERGY_TIER, KEY_BRAIN_TIER,
                KEY_FOCUS_TIER, KEY_COMPOSURE_TIER, KEY_CHANCE_TIER, KEY_AT_WILL_UNLOCKED}) {
            if (old.contains(key)) next.put(key, old.get(key).copy());
        }
    }
    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) sync(p);
    }
    @SubscribeEvent
    public static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) sync(p);
    }
    @SubscribeEvent
    public static void onDimensionChange(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) sync(p);
    }
}
