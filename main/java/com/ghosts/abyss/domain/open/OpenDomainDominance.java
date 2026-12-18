package com.ghosts.abyss.domain.open;

import com.ghosts.abyss.AbyssGamerules;
import com.ghosts.abyss.domain.clash.DomainClashController;
import com.ghosts.abyss.domain.core.AbyssDomainCast;
import com.ghosts.abyss.domain.core.DomainBreakSound;
import com.ghosts.abyss.domain.core.DomainCooldown;
import com.ghosts.abyss.domain.core.DomainDimension;
import com.ghosts.abyss.domain.core.DomainInstance;
import com.ghosts.abyss.domain.core.DomainInstanceManager;
import com.ghosts.abyss.domain.core.DomainLifecycle;
import com.ghosts.abyss.technique.TechniqueCooldownManager;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Established open territories only. A charge or a temporary clash is NOT an active territory. */
@Mod.EventBusSubscriber(modid = "abyss", bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class OpenDomainDominance {
    private OpenDomainDominance() {}

    private record Territory(ServerLevel level, LivingEntity caster, Vec3 center) {}
    private static final Map<UUID, Territory> TERRITORIES = new HashMap<>();
    // The normal lifecycle owns all evacuation retries. Never reapply defeat or
    // touch a recycled slot while an older arena is still returning its occupants.
    private static final Set<DomainInstance> COLLAPSING =
            Collections.newSetFromMap(new IdentityHashMap<>());

    /** Called only after OpenDomainLifecycle has successfully created the shrine/session. */
    public static void established(LivingEntity caster) {
        if (!(caster.level() instanceof ServerLevel level)
                || !OpenDomainLifecycle.isActive(caster.getUUID())) return;
        var d = caster.getPersistentData();
        Vec3 center = new Vec3(d.getDouble("x_pos_doma"), d.getDouble("y_pos_doma"), d.getDouble("z_pos_doma"));
        TERRITORIES.put(caster.getUUID(), new Territory(level, caster, center));
    }

    private static boolean live(UUID id, Territory t) {
        return OpenDomainLifecycle.isActive(id) && t.caster().isAlive() && !t.caster().isRemoved()
                && t.caster().level() == t.level();
    }

    private static double horizontalDistanceSquared(Vec3 a, Vec3 b) {
        double dx = a.x - b.x, dz = a.z - b.z;
        return dx * dx + dz * dz;
    }

    /** Match the existing open-domain overlap convention, including the closed shell radius. */
    public static boolean overlapsOpen(UUID self, ResourceKey<Level> dimension, Vec3 center, double radius) {
        double reach = OpenDomainLifecycle.RADIUS + Math.max(0D, radius);
        for (var entry : TERRITORIES.entrySet()) {
            Territory t = entry.getValue();
            if (entry.getKey().equals(self) || !live(entry.getKey(), t)
                    || !t.level().dimension().equals(dimension)) continue;
            if (horizontalDistanceSquared(center, t.center()) <= reach * reach) return true;
        }
        return false;
    }

    /** Read-only copy of the current player selection test, without mutating JC's open-domain flag. */
    public static boolean selectedOpen(LivingEntity caster, double domainId) {
        return domainId == 1D && caster instanceof ServerPlayer player
                && AbyssGamerules.isEnabled(player, AbyssGamerules.OPEN_DOMAIN)
                && player.getPersistentData().getBoolean(OpenDomain.KEY_UNLOCKED)
                && player.getPersistentData().getBoolean(OpenDomain.KEY_TOGGLED);
    }

    public static boolean rejectsClosed(LivingEntity caster, double domainId, Vec3 center, double radius) {
        if (!(caster.level() instanceof ServerLevel level) || level.dimension().equals(DomainDimension.ID)
                || DomainInstanceManager.getByOwner(caster.getUUID()) != null
                || OpenDomainLifecycle.isActive(caster.getUUID()) || domainId <= 0D
                || selectedOpen(caster, domainId)) return false;
        return overlapsOpen(caster.getUUID(), level.dimension(), center, radius);
    }

    /** The cast has already reached commitment. Treat the instantly lost barrier as a defeated domain. */
    public static void rejectClosed(LivingEntity caster) {
        rejectClosed(caster, true);
    }

    private static void rejectClosed(LivingEntity caster, boolean playSound) {
        if (playSound) DomainBreakSound.rejected(caster);
        DomainLifecycle.clearCastState(caster);
        caster.getPersistentData().putBoolean("abyss_domain_clash_active", false);
        caster.getPersistentData().putDouble("skill_domain", 0D);
        caster.getPersistentData().putBoolean("PRESS_Z", false);
        TechniqueCooldownManager.startPostDomainCooldown(caster);
        DomainCooldown.apply(caster);
        if (caster instanceof ServerPlayer player) {
            player.displayClientMessage(Component.literal("The open domain shattered your barrier."), true);
        }
    }

    private static LivingEntity locate(MinecraftServer server, DomainInstance inst, UUID id) {
        ServerLevel arena = server.getLevel(DomainDimension.ID);
        if (arena != null && arena.getEntity(id) instanceof LivingEntity entity) return entity;
        ServerLevel origin = server.getLevel(inst.returnDim);
        if (origin != null && origin.getEntity(id) instanceof LivingEntity entity) return entity;
        return null;
    }

    private static void collapse(MinecraftServer server, DomainInstance inst) {
        if (DomainInstanceManager.getBySlot(inst.slot) != inst
                || !inst.ownerEntryConfirmed || !COLLAPSING.add(inst)) return;
        // Unlike a normal clash loss, exterior destruction ends EVERY active
        // closed barrier. Do not transfer arena ownership to a challenger.
        Set<UUID> casters = new HashSet<>();
        casters.add(inst.ownerId);
        for (var p : inst.participants.all()) casters.add(p.entityId);
        for (UUID id : casters) {
            LivingEntity caster = locate(server, inst, id);
            if (caster == null || !caster.isAlive() || caster.isDeadOrDying()) continue;
            rejectClosed(caster, false);
        }
        DomainClashController.reset(inst.slot);
        // Existing safe path: restore the shell snapshot, return occupants and items,
        // and keep the slot loaded if evacuation has to be retried.
        DomainLifecycle.breakDomainByOwnerId(inst.ownerId);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        TERRITORIES.entrySet().removeIf(e -> !live(e.getKey(), e.getValue()));
        COLLAPSING.removeIf(inst -> DomainInstanceManager.getBySlot(inst.slot) != inst);
        if (TERRITORIES.isEmpty()) return;
        for (int slot = 0; slot < DomainDimension.MAX_SLOTS; slot++) {
            DomainInstance inst = DomainInstanceManager.getBySlot(slot);
            if (inst == null || COLLAPSING.contains(inst) || !inst.ownerEntryConfirmed) continue;
            if (overlapsOpen(inst.ownerId, inst.returnDim, inst.overworldCenter,
                    AbyssDomainCast.OVERWORLD_RADIUS)) collapse(event.getServer(), inst);
        }
    }

    @SubscribeEvent
    public static void stopped(ServerStoppedEvent event) {
        TERRITORIES.clear();
        COLLAPSING.clear();
    }
}
