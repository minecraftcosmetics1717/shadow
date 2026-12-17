package com.ghosts.abyss.domain.clash;

import com.ghosts.abyss.AbyssGamerules;
import com.ghosts.abyss.domain.core.DomainDimension;
import com.ghosts.abyss.domain.core.DomainInstanceManager;
import com.ghosts.abyss.domain.open.OpenDomainLifecycle;
import com.ghosts.abyss.network.ModNetwork;
import com.ghosts.abyss.network.PacketSyncRefinementData;
import net.mcreator.jujutsucraft.init.JujutsucraftModMobEffects;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.network.PacketDistributor;
import java.util.WeakHashMap;

/** Domain mastery is earned through active time. Legacy points are exclusively anti-domain currency. */
@Mod.EventBusSubscriber(modid = "abyss", bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class RefinementPoints {
    public static final String KEY_AVAILABLE = "refinement_points_available";
    public static final String KEY_SPENT = "domain_refinement";
    public static final String KEY_XP = "abyss_domain_refinement_ticks";
    public static final int MAX_AVAILABLE = Integer.MAX_VALUE;
    public static final int MAX_REFINEMENT = DomainRefinementExperience.MAX_LEVEL;
    private static final WeakHashMap<ServerPlayer, Integer> LAST_SENT_XP = new WeakHashMap<>();
    private RefinementPoints() {}

    // Preserve earned/spent levels from old worlds; keep the old level key as a mirror
    // for the existing clash calculation and any addon integrations.
    private static void migrate(ServerPlayer p) {
        var root = p.getPersistentData();
        var saved = root.getCompound(Player.PERSISTED_NBT_TAG);
        if (!saved.contains(KEY_XP)) {
            int oldLevel = DomainRefinementExperience.clampLevel((int) root.getDouble(KEY_SPENT));
            saveExperience(p, DomainRefinementExperience.totalTicksForLevel(oldLevel));
        } else {
            int xp = DomainRefinementExperience.clampTicks(saved.getInt(KEY_XP));
            root.putInt(KEY_XP, xp);
            root.putDouble(KEY_SPENT, DomainRefinementExperience.level(xp));
        }
    }
    private static void saveExperience(ServerPlayer p, int ticks) {
        int xp = DomainRefinementExperience.clampTicks(ticks);
        var root = p.getPersistentData();
        var saved = root.getCompound(Player.PERSISTED_NBT_TAG);
        saved.putInt(KEY_XP, xp);
        root.put(Player.PERSISTED_NBT_TAG, saved);
        root.putInt(KEY_XP, xp);
        root.putDouble(KEY_SPENT, DomainRefinementExperience.level(xp));
    }
    public static int getExperienceTicks(Player p) {
        var root = p.getPersistentData();
        var saved = root.getCompound(Player.PERSISTED_NBT_TAG);
        if (p instanceof ServerPlayer && saved.contains(KEY_XP)) return DomainRefinementExperience.clampTicks(saved.getInt(KEY_XP));
        if (root.contains(KEY_XP)) return DomainRefinementExperience.clampTicks(root.getInt(KEY_XP));
        return DomainRefinementExperience.totalTicksForLevel((int) root.getDouble(KEY_SPENT));
    }
    public static int getRefinement(Player p) { return DomainRefinementExperience.level(getExperienceTicks(p)); }
    public static int getAvailable(Player p) { return Math.max(0, (int) p.getPersistentData().getDouble(KEY_AVAILABLE)); }

    // Existing clash awards and test commands still feed Simple Domain / Falling Blossom.
    public static void grantRefinementPoints(ServerPlayer p, int amount) {
        if (amount <= 0) return;
        int next = (int) Math.min((long) MAX_AVAILABLE, (long) getAvailable(p) + amount);
        p.getPersistentData().putDouble(KEY_AVAILABLE, next);
        p.displayClientMessage(Component.literal("Anti-domain points: " + next), true);
        sync(p);
    }
    /** Old network entry point intentionally cannot upgrade Domain Expansion. */
    public static void trySpendPoint(ServerPlayer p) { sync(p); }
    public static void sync(ServerPlayer p) {
        migrate(p);
        int xp = getExperienceTicks(p);
        ModNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> p),
                new PacketSyncRefinementData(getAvailable(p), getRefinement(p), xp));
        LAST_SENT_XP.put(p, xp);
    }
    private static boolean maintaining(ServerPlayer p) {
        if (!p.isAlive() || p.isRemoved() || p.isSpectator()
                || !AbyssGamerules.isEnabled(p, AbyssGamerules.DOMAIN_REFINEMENT)
                || !p.hasEffect(JujutsucraftModMobEffects.DOMAIN_EXPANSION.get())) return false;
        var d = p.getPersistentData();
        if (d.getBoolean("abyss_domain_transferring") || d.getBoolean("abyss_domain_pending")
                || d.getBoolean("abyss_domain_clashing") || d.getBoolean("abyss_domain_clash_active")
                || d.getBoolean("abyss_domain_end_scheduled") || d.getBoolean("DomainDefeated")
                || d.getBoolean("Failed")) return false;
        if (OpenDomainLifecycle.isActive(p.getUUID())) return !p.level().dimension().equals(DomainDimension.ID);
        var inst = DomainInstanceManager.getByOwner(p.getUUID());
        return inst != null && inst.ownerEntryConfirmed && !inst.clashTimerPaused
                && inst.participants.size() == 1 && p.level().dimension().equals(DomainDimension.ID);
    }
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onPlayerTick(TickEvent.PlayerTickEvent e) {
        if (e.phase != TickEvent.Phase.END || !(e.player instanceof ServerPlayer p)) return;
        migrate(p);
        int xp = getExperienceTicks(p);
        int old = DomainRefinementExperience.level(xp);
        boolean active = old < MAX_REFINEMENT && maintaining(p);
        if (active) {
            saveExperience(p, ++xp);
            int next = DomainRefinementExperience.level(xp);
            if (next != old) {
                p.displayClientMessage(Component.literal("Domain Refinement: " + next + "/" + MAX_REFINEMENT), true);
                sync(p);
                return;
            }
        }
        // Send at most once per second while progressing, and flush the final partial second.
        if (!LAST_SENT_XP.containsKey(p) || (LAST_SENT_XP.get(p) != xp && (!active || p.tickCount % 20 == 0))) sync(p);
    }
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onClone(PlayerEvent.Clone e) {
        if (!(e.getEntity() instanceof ServerPlayer p)) return;
        saveExperience(p, getExperienceTicks(e.getOriginal()));
        p.getPersistentData().putDouble(KEY_AVAILABLE, getAvailable(e.getOriginal()));
    }
    @SubscribeEvent public static void onLogin(PlayerEvent.PlayerLoggedInEvent e) { if (e.getEntity() instanceof ServerPlayer p) sync(p); }
    @SubscribeEvent public static void onRespawn(PlayerEvent.PlayerRespawnEvent e) { if (e.getEntity() instanceof ServerPlayer p) sync(p); }
    @SubscribeEvent public static void onDimension(PlayerEvent.PlayerChangedDimensionEvent e) { if (e.getEntity() instanceof ServerPlayer p) sync(p); }
}
