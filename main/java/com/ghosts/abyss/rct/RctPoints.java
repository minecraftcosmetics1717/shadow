package com.ghosts.abyss.rct;

import com.ghosts.abyss.network.ModNetwork;
import com.ghosts.abyss.network.PacketSyncRctData;
import com.ghosts.abyss.progression.GojoProgression;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.PacketDistributor;

public class RctPoints {
    public static final String KEY_EXP = "rct_exp";
    public static final String KEY_EXP_ACCUMULATOR = "rct_exp_accumulator";
    public static final String KEY_EFFICIENCY_TIER = "rct_efficiency_tier";
    public static final String KEY_PROFICIENCY_TIER = "rct_proficiency_tier";
    public static final String KEY_OUTPUT_UNLOCKED = "rct_output_unlocked";
    public static final String KEY_BURNOUT_UNLOCKED = "rct_burnout_unlocked";
    public static final int MAX_EFFICIENCY_TIER = 5;
    public static final int MAX_PROFICIENCY_TIER = 4;
    public static final int COST_PER_TIER = 5;
    public static final int COST_OUTPUT = 20;
    public static final int COST_BURNOUT = 20;
    private static int clientExp, clientEfficiencyTier, clientProficiencyTier;
    private static float clientExpAccumulator;
    private static boolean clientOutputUnlocked, clientBurnoutUnlocked;
    private static boolean clientGojo, clientAutomaticRct, clientAutomaticRequirements;

    public static int getExp(ServerPlayer player) { return player.getPersistentData().getInt(KEY_EXP); }
    public static float getExpAccumulator(ServerPlayer player) { return player.getPersistentData().getFloat(KEY_EXP_ACCUMULATOR); }
    public static void addHealing(ServerPlayer player, float amount) {
        if (amount <= 0.0F) return;
        CompoundTag data = player.getPersistentData();
        float newAcc = data.getFloat(KEY_EXP_ACCUMULATOR) + amount;
        int currentExp = data.getInt(KEY_EXP);
        while (newAcc >= 100.0F) { newAcc -= 100.0F; currentExp++; }
        data.putFloat(KEY_EXP_ACCUMULATOR, newAcc);
        data.putInt(KEY_EXP, currentExp);
        sync(player);
    }
    public static int getEfficiencyTier(ServerPlayer player) { return player.getPersistentData().getInt(KEY_EFFICIENCY_TIER); }
    public static int getProficiencyTier(ServerPlayer player) { return player.getPersistentData().getInt(KEY_PROFICIENCY_TIER); }
    public static boolean isOutputUnlocked(ServerPlayer player) { return player.getPersistentData().getBoolean(KEY_OUTPUT_UNLOCKED); }
    public static boolean isBurnoutUnlocked(ServerPlayer player) { return player.getPersistentData().getBoolean(KEY_BURNOUT_UNLOCKED); }
    public static boolean purchaseEfficiencyTier(ServerPlayer player) {
        int exp = getExp(player), current = getEfficiencyTier(player);
        if (exp < COST_PER_TIER || current >= MAX_EFFICIENCY_TIER) return false;
        player.getPersistentData().putInt(KEY_EXP, exp - COST_PER_TIER);
        player.getPersistentData().putInt(KEY_EFFICIENCY_TIER, current + 1);
        return true;
    }
    public static boolean purchaseProficiencyTier(ServerPlayer player) {
        int exp = getExp(player), current = getProficiencyTier(player);
        if (exp < COST_PER_TIER || current >= MAX_PROFICIENCY_TIER) return false;
        player.getPersistentData().putInt(KEY_EXP, exp - COST_PER_TIER);
        player.getPersistentData().putInt(KEY_PROFICIENCY_TIER, current + 1);
        return true;
    }
    public static boolean purchaseOutputUnlock(ServerPlayer player) {
        int exp = getExp(player);
        if (exp < COST_OUTPUT || isOutputUnlocked(player)) return false;
        player.getPersistentData().putInt(KEY_EXP, exp - COST_OUTPUT);
        player.getPersistentData().putBoolean(KEY_OUTPUT_UNLOCKED, true);
        return true;
    }
    public static boolean purchaseBurnoutUnlock(ServerPlayer player) {
        int exp = getExp(player);
        if (exp < COST_BURNOUT || isBurnoutUnlocked(player)) return false;
        player.getPersistentData().putInt(KEY_EXP, exp - COST_BURNOUT);
        player.getPersistentData().putBoolean(KEY_BURNOUT_UNLOCKED, true);
        return true;
    }
    public static void sync(ServerPlayer player) {
        ModNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> player),
                new PacketSyncRctData(getExp(player), getExpAccumulator(player), getEfficiencyTier(player),
                        getProficiencyTier(player), isOutputUnlocked(player), isBurnoutUnlocked(player),
                        GojoProgression.isGojo(player), AutomaticRct.purchased(player), AutomaticRct.requirements(player)));
    }
    public static void setClientData(int exp, float acc, int effTier, int profTier, boolean outputUnlocked, boolean burnoutUnlocked) {
        setClientData(exp, acc, effTier, profTier, outputUnlocked, burnoutUnlocked, false, false, false);
    }
    public static void setClientData(int exp, float acc, int effTier, int profTier, boolean outputUnlocked,
                                     boolean burnoutUnlocked, boolean gojo, boolean automatic, boolean requirements) {
        clientExp = exp; clientExpAccumulator = acc; clientEfficiencyTier = effTier; clientProficiencyTier = profTier;
        clientOutputUnlocked = outputUnlocked; clientBurnoutUnlocked = burnoutUnlocked;
        clientGojo = gojo; clientAutomaticRct = automatic; clientAutomaticRequirements = requirements;
    }
    public static int getClientExp() { return clientExp; }
    public static float getClientExpAccumulator() { return clientExpAccumulator; }
    public static int getClientEfficiencyTier() { return clientEfficiencyTier; }
    public static int getClientProficiencyTier() { return clientProficiencyTier; }
    public static boolean isClientOutputUnlocked() { return clientOutputUnlocked; }
    public static boolean isClientBurnoutUnlocked() { return clientBurnoutUnlocked; }
    public static boolean isClientGojo() { return clientGojo; }
    public static boolean isClientAutomaticRctUnlocked() { return clientAutomaticRct; }
    public static boolean clientAutomaticRequirements() { return clientAutomaticRequirements; }
    public static float getClientEfficiencyMultiplier() { return 1.0F + (float)clientEfficiencyTier * 0.1F; }
    public static float getClientProficiencyDivisor() { return 1.0F + (float)clientProficiencyTier * 0.25F; }
    public static float getEfficiencyMultiplier(ServerPlayer player) { return 1.0F + (float)getEfficiencyTier(player) * 0.1F; }
    public static float getProficiencyDivisor(ServerPlayer player) { return 1.0F + (float)getProficiencyTier(player) * 0.25F; }
}
