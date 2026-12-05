package com.ghosts.abyss.tenshadows;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraftforge.event.entity.EntityLeaveLevelEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Reserve Nue and Toad for the lifetime of an actual fusion group, not for a fixed timer.
 * Keep this separate from JC's TenShadowsTechnique4/6 death/taming bookkeeping. */
@Mod.EventBusSubscriber(modid = "abyss", bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class WellsSummonTracker {
    private static final ResourceLocation TYPE = new ResourceLocation("jujutsucrafts", "the_wells_unknown_abyss");
    private static final String DATA_NAME = "abyss_wells_summons";
    private static final String TRACKED = "abyss_wells_tracked";
    private WellsSummonTracker() {}

    public static boolean isWells(Entity e) {
        return TYPE.equals(ForgeRegistries.ENTITY_TYPES.getKey(e.getType()));
    }
    private static UUID ownerId(Entity e) {
        try { return UUID.fromString(e.getPersistentData().getString("OWNER_UUID")); }
        catch (IllegalArgumentException ignored) { return null; }
    }
    private static State state(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(State::load, State::new, DATA_NAME);
    }
    public static boolean active(ServerPlayer owner) {
        return state(owner.server).groups.containsKey(owner.getUUID());
    }
    public static void register(ServerPlayer owner, Entity summon) {
        if (!isWells(summon) || !summon.isAlive()) return;
        State s = state(owner.server);
        if (s.groups.computeIfAbsent(owner.getUUID(), k -> new HashSet<>()).add(summon.getUUID())) s.setDirty();
        summon.getPersistentData().putBoolean(TRACKED, true);
    }
    public static void recall(ServerPlayer owner) {
        State s = state(owner.server);
        Set<UUID> ids = s.groups.remove(owner.getUUID());
        if (ids == null) return;
        s.setDirty();
        // A recalled unloaded entity will discard itself when it next loads.
        for (ServerLevel level : owner.server.getAllLevels()) {
            for (UUID id : ids) {
                Entity e = level.getEntity(id);
                if (e != null && isWells(e) && owner.getUUID().equals(ownerId(e))) e.discard();
            }
        }
    }
    @SubscribeEvent
    public static void tick(LivingEvent.LivingTickEvent event) {
        Entity e = event.getEntity();
        if (!(e.level() instanceof ServerLevel level) || !isWells(e) || !e.isAlive()
                || e.getPersistentData().getBoolean("domain_entity")) return;
        UUID id = ownerId(e);
        if (id == null) return;
        State s = state(level.getServer());
        Set<UUID> group = s.groups.get(id);
        if (e.getPersistentData().getBoolean(TRACKED)) {
            if (group == null || !group.contains(e.getUUID())) e.discard();
        } else if (e.getPersistentData().getBoolean("Ambush")) {
            // Adopt older, already-spawned player fusion entities after updating Abyss.
            ServerPlayer owner = level.getServer().getPlayerList().getPlayer(id);
            if (owner != null) register(owner, e);
        }
    }
    @SubscribeEvent
    public static void leave(EntityLeaveLevelEvent event) {
        Entity e = event.getEntity();
        if (!(event.getLevel() instanceof ServerLevel level) || !isWells(e)
                || !e.getPersistentData().getBoolean(TRACKED)) return;
        Entity.RemovalReason reason = e.getRemovalReason();
        // Chunk unloads and dimension transfers are not permanent removals.
        if (reason == null || !reason.shouldDestroy()) return;
        UUID owner = ownerId(e);
        if (owner == null) return;
        State s = state(level.getServer());
        Set<UUID> group = s.groups.get(owner);
        if (group == null || !group.remove(e.getUUID())) return;
        if (group.isEmpty()) s.groups.remove(owner);
        s.setDirty();
    }
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void ownerDeath(LivingDeathEvent event) {
        if (event.getEntity() instanceof ServerPlayer owner) recall(owner);
    }

    private static final class State extends SavedData {
        final Map<UUID, Set<UUID>> groups = new HashMap<>();
        static State load(CompoundTag nbt) {
            State s = new State();
            ListTag list = nbt.getList("summons", Tag.TAG_COMPOUND);
            for (int i = 0; i < list.size(); i++) {
                CompoundTag row = list.getCompound(i);
                if (row.hasUUID("owner") && row.hasUUID("summon")) {
                    s.groups.computeIfAbsent(row.getUUID("owner"), k -> new HashSet<>()).add(row.getUUID("summon"));
                }
            }
            return s;
        }
        @Override public CompoundTag save(CompoundTag nbt) {
            ListTag list = new ListTag();
            for (var entry : groups.entrySet()) for (UUID summon : entry.getValue()) {
                CompoundTag row = new CompoundTag();
                row.putUUID("owner", entry.getKey());
                row.putUUID("summon", summon);
                list.add(row);
            }
            nbt.put("summons", list);
            return nbt;
        }
    }
}
