package com.ghosts.abyss.event;

import com.ghosts.abyss.Abyss;
import com.ghosts.abyss.soul.SoulAwareness;
import com.ghosts.abyss.soul.SoulAwarenessPoints;
import com.ghosts.abyss.network.ModNetwork;
import com.ghosts.abyss.network.PacketSyncSoulAwareness;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.network.PacketDistributor;

@Mod.EventBusSubscriber(modid = Abyss.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class SoulAwarenessEvents {
    private static final String LAST_SYNCED = "abyss_soul_awareness_last_synced";
    private static final String LAST_BONUS = "abyss_soul_awareness_bonus_last_synced";
    private static final String LAST_POINTS_SYNCED = "abyss_soul_points_last_synced";
    private SoulAwarenessEvents() {}

    public static void sync(ServerPlayer player) {
        int earned = SoulAwareness.getEarned(player);
        int bonus = SoulAwareness.getInnateBonus(player);
        int available = SoulAwarenessPoints.getAvailable(player);
        ModNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> player),
                new PacketSyncSoulAwareness(earned, available, bonus));
        CompoundTag data = player.getPersistentData();
        data.putInt(LAST_SYNCED, earned);
        data.putInt(LAST_BONUS, bonus);
        data.putInt(LAST_POINTS_SYNCED, available);
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) sync(player);
    }

    @SubscribeEvent
    public static void onTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)) return;
        if (player.tickCount % 5 != 0) return;
        int earned = SoulAwareness.getEarned(player);
        int bonus = SoulAwareness.getInnateBonus(player);
        int points = SoulAwarenessPoints.getAvailable(player);
        CompoundTag data = player.getPersistentData();
        if (!data.contains(LAST_SYNCED) || data.getInt(LAST_SYNCED) != earned
                || !data.contains(LAST_BONUS) || data.getInt(LAST_BONUS) != bonus
                || !data.contains(LAST_POINTS_SYNCED) || data.getInt(LAST_POINTS_SYNCED) != points) sync(player);
    }

    @SubscribeEvent
    public static void onClone(PlayerEvent.Clone event) {
        CompoundTag oldData = event.getOriginal().getPersistentData();
        CompoundTag newData = event.getEntity().getPersistentData();
        for (String key : new String[] { SoulAwareness.KEY, SoulAwareness.INITIALIZED,
                SoulAwareness.MIGRATED, SoulAwareness.LEGACY_TOTAL, SoulAwarenessPoints.KEY_AVAILABLE }) {
            if (oldData.contains(key)) newData.put(key, oldData.get(key).copy());
        }
        newData.remove(LAST_SYNCED);
        newData.remove(LAST_BONUS);
        newData.remove(LAST_POINTS_SYNCED);
    }

    @SubscribeEvent
    public static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) sync(player);
    }

    @SubscribeEvent
    public static void onDimensionChange(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) sync(player);
    }
}
