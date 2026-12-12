package com.ghosts.abyss.blackflash;

import com.ghosts.abyss.vessel.VesselAwakening;
import com.ghosts.abyss.vessel.YujiProgression;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

@Mod.EventBusSubscriber(modid = "abyss")
public final class BlackFlashFocus {
    public static final int MAX_FOCUS = 100;
    public static final int REQUIRED_FOCUS = 100;
    public static final int FAILED_ATTEMPT_PENALTY = 50;
    private static final int FOCUS_PER_HIT = 4;
    private static final int FOCUS_PER_DAMAGE_TAKEN = 6;
    private static final int DECAY_DELAY = 200;
    private static final int DECAY_INTERVAL = 10;
    private static final int HIT_REWARD_COOLDOWN = 4;
    private static final int HURT_REWARD_COOLDOWN = 4;
    private static final String FOCUS_KEY = "abyss_black_flash_focus";
    private static final String FRACTION_KEY = "abyss_black_flash_focus_tenths";
    private static final Map<UUID, CombatState> STATES = new HashMap<>();
    private static final class CombatState {
        int idleTicks = 0;
        int decayTicks = 0;
        long lastHitReward = Long.MIN_VALUE;
        long lastHurtReward = Long.MIN_VALUE;
    }
    private BlackFlashFocus() {}
    private static CombatState state(ServerPlayer player) {
        return STATES.computeIfAbsent(player.getUUID(), id -> new CombatState());
    }
    private static CompoundTag savedData(ServerPlayer player) {
        CompoundTag persistent = player.getPersistentData();
        if (!persistent.contains(Player.PERSISTED_NBT_TAG, 10)) persistent.put(Player.PERSISTED_NBT_TAG, new CompoundTag());
        return persistent.getCompound(Player.PERSISTED_NBT_TAG);
    }
    // Keep the original whole-point key for saves and external callers; store the remainder separately.
    private static int getUnits(ServerPlayer player) {
        CompoundTag data = savedData(player);
        int whole = Math.max(0, Math.min(MAX_FOCUS, data.getInt(FOCUS_KEY)));
        int fraction = Math.max(0, Math.min(9, data.getInt(FRACTION_KEY)));
        return Math.min(MAX_FOCUS * 10, whole * 10 + fraction);
    }
    private static void setUnits(ServerPlayer player, long amount) {
        int units = (int) Math.max(0L, Math.min(MAX_FOCUS * 10L, amount));
        CompoundTag data = savedData(player);
        data.putInt(FOCUS_KEY, units / 10);
        data.putInt(FRACTION_KEY, units % 10);
    }
    public static int get(ServerPlayer player) { return getUnits(player) / 10; }
    public static void set(ServerPlayer player, int amount) { setUnits(player, (long) amount * 10L); }
    public static void add(ServerPlayer player, int amount) { if (amount > 0) addUnits(player, (long) amount * 10L); }
    private static void addUnits(ServerPlayer player, long amount) {
        if (amount <= 0) return;
        setUnits(player, getUnits(player) + amount);
        markCombat(player);
    }
    // Exact tenths: a base 4 hit with tier 1 becomes 44 units (4.4 Focus).
    // Preserve the original 1.5x / 2x training reward before applying the perk.
    private static int combatRewardUnits(ServerPlayer player, int base) {
        int trainedBase = YujiProgression.doubleBlackFlashProgression(player) ? base * 2
                : VesselAwakening.hasTraining(player) ? base * 3 / 2 : base;
        return trainedBase * (10 + BlackFlashPoints.getFocusTier(player));
    }
    public static boolean isReady(ServerPlayer player) { return getUnits(player) >= REQUIRED_FOCUS * 10; }
    public static void failedAttempt(ServerPlayer player) {
        int penalty = FAILED_ATTEMPT_PENALTY - 5 * BlackFlashPoints.getComposureTier(player);
        setUnits(player, getUnits(player) - penalty * 10L);
    }
    public static void consumeFocus(ServerPlayer player) { set(player, 0); }
    private static void markCombat(ServerPlayer player) {
        CombatState state = state(player);
        state.idleTicks = 0;
        state.decayTicks = 0;
    }
    @SubscribeEvent
    public static void onDamage(LivingDamageEvent event) {
        if (event.getEntity().level().isClientSide() || event.isCanceled() || event.getAmount() <= 0.0F) return;
        Entity attacker = event.getSource().getEntity();
        if (attacker instanceof ServerPlayer player && attacker != event.getEntity()) {
            CombatState state = state(player);
            long now = player.level().getGameTime();
            markCombat(player);
            if (state.lastHitReward == Long.MIN_VALUE || now - state.lastHitReward >= HIT_REWARD_COOLDOWN) {
                state.lastHitReward = now;
                addUnits(player, combatRewardUnits(player, FOCUS_PER_HIT));
            }
        }
        if (event.getEntity() instanceof ServerPlayer player) {
            CombatState state = state(player);
            long now = player.level().getGameTime();
            markCombat(player);
            if (state.lastHurtReward == Long.MIN_VALUE || now - state.lastHurtReward >= HURT_REWARD_COOLDOWN) {
                state.lastHurtReward = now;
                addUnits(player, combatRewardUnits(player, FOCUS_PER_DAMAGE_TAKEN));
            }
        }
    }
    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)) return;
        CombatState state = state(player);
        if (getUnits(player) <= 0) { state.decayTicks = 0; return; }
        state.idleTicks++;
        if (state.idleTicks < DECAY_DELAY) return;
        state.decayTicks++;
        if (state.decayTicks >= DECAY_INTERVAL) {
            state.decayTicks = 0;
            setUnits(player, getUnits(player) - 10L);
        }
    }
    @SubscribeEvent
    public static void onPlayerClone(PlayerEvent.Clone event) {
        if (!event.isWasDeath()) return;
        CompoundTag originalData = event.getOriginal().getPersistentData();
        if (originalData.contains(Player.PERSISTED_NBT_TAG, 10)) {
            event.getEntity().getPersistentData().put(Player.PERSISTED_NBT_TAG,
                    originalData.getCompound(Player.PERSISTED_NBT_TAG).copy());
        }
    }
    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) { STATES.remove(event.getEntity().getUUID()); }
}
