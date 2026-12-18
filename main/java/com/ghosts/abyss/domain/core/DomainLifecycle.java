package com.ghosts.abyss.domain.core;

import com.ghosts.abyss.domain.*;
import com.ghosts.abyss.domain.arena.*;
import com.ghosts.abyss.domain.clash.DomainClash;
import com.ghosts.abyss.domain.clash.DomainClashController;
import com.ghosts.abyss.domain.open.OpenDomain;
import com.ghosts.abyss.domain.open.OpenDomainLifecycle;
import com.ghosts.abyss.domain.teleport.DomainTeleport;
import com.ghosts.abyss.technique.TechniqueCooldownManager;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.TickTask;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.registries.ForgeRegistries;
import java.util.*;


public class DomainLifecycle {

    private static final int OWNER_VERIFY_DELAY = 10;
    private static final int MAX_ENTER_RETRIES = 19;

    private static final Set<DomainInstance> END_RETRY_PENDING =
            Collections.newSetFromMap(new IdentityHashMap<>());

    // Checks whether any online player still occupies
// this domain's arena after evacuation.
    private static boolean hasPlayersInArena(
            MinecraftServer server,
            ServerLevel domainLevel,
            DomainInstance inst) {
        if (domainLevel == null) return false;

        BlockPos center = inst.arenaCenter;
        double radius = DomainDimension.OUTER_RADIUS + 8.0;

        for (ServerPlayer player :
                server.getPlayerList().getPlayers()) {

            if (player.serverLevel() != domainLevel) {
                continue;
            }

            double dx = Math.abs(
                    player.getX() - (center.getX() + 0.5));

            double dy = Math.abs(
                    player.getY() - center.getY());

            double dz = Math.abs(
                    player.getZ() - (center.getZ() + 0.5));

            if (dx <= radius
                    && dy <= radius
                    && dz <= radius) {
                return true;
            }

            // The owner must never be stranded, even
            // if they were displaced outside the arena.
            if (player.getUUID().equals(inst.ownerId)) {
                return true;
            }
        }
        return false;
    }
    private static boolean hasLivingEntitiesInArena(
            MinecraftServer server,
            ServerLevel domainLevel,
            DomainInstance inst) {
        if (domainLevel == null) return false;

        // Preserve the existing player safety checks.
        if (hasPlayersInArena(server, domainLevel, inst)) {
            return true;
        }

        int r = DomainDimension.OUTER_RADIUS + 4;
        BlockPos c = inst.arenaCenter;

        AABB box = new AABB(
                c.getX() - r,
                c.getY() - r,
                c.getZ() - r,
                c.getX() + r,
                c.getY() + r,
                c.getZ() + r);

        // Check the owner separately in case they were
        // displaced outside the normal arena bounds.
        LivingEntity owner = DomainArenaService.findLivingIn(
                domainLevel,
                inst.ownerId);

        if (owner != null && owner.isAlive()
                && !owner.isDeadOrDying()) {
            return true;
        }

        // Check for surviving NPCs and other participants.
        return !domainLevel.getEntitiesOfClass(
                LivingEntity.class,
                box,
                e -> e.isAlive()
                        && !e.isDeadOrDying()
                        && !e.getPersistentData().getBoolean(
                        "abyss_domain_decoration")).isEmpty();
    }
    // Schedule another cleanup attempt without creating
// multiple overlapping scheduled tasks.
    private static void scheduleSafeEndRetry(
            MinecraftServer server,
            DomainInstance inst) {
        if (!END_RETRY_PENDING.add(inst)) {
            return;
        }

        server.tell(new TickTask(
                server.getTickCount() + 20,
                () -> {
                    END_RETRY_PENDING.remove(inst);

                    // Do not touch a newer domain session.
                    if (DomainInstanceManager.getBySlot(
                            inst.slot) != inst) {
                        return;
                    }

                    if (DomainInstanceManager.getByOwner(
                            inst.ownerId) != inst) {
                        return;
                    }

                    endByOwnerId(inst.ownerId);
                }
        ));
    }

    public static void tryStart(LivingEntity owner) {
        if (owner.level().isClientSide) return;

        if (owner.level().dimension().equals(DomainDimension.ID)) {
            DomainClash.tryStartClashInDimension(owner);
            return;
        }

        if (!(owner.level() instanceof ServerLevel overworld)) return;

        if (owner.getPersistentData().getBoolean("abyss_domain_handled")) return;
        if (DomainInstanceManager.getByOwner(owner.getUUID()) != null) return;

        var data = owner.getPersistentData();
        double skillDomain = data.getDouble("skill_domain");

// JC can still have Sukuna's domain ID stored
// in "select" during the opening animation.
        if (skillDomain == 0.0D
                && data.getDouble("select") == 1.0D) {
            skillDomain = 1.0D;
        }
        double ox = data.getDouble("x_pos_doma");
        double oy = data.getDouble("y_pos_doma");
        double oz = data.getDouble("z_pos_doma");

        boolean hasCenter = (ox != 0 || oy != 0 || oz != 0);
        if (!hasCenter) {
            owner.getPersistentData().putBoolean("abyss_domain_pending", true);
            return;
        }

        if (OpenDomain.shouldUseOpenDomain(owner, skillDomain)) {
            if (owner instanceof net.minecraft.server.level.ServerPlayer player) {
                OpenDomainLifecycle.start(player);
            }

            data.putBoolean("abyss_domain_pending", false);
            return;
        }

        owner.getPersistentData().putBoolean("abyss_domain_handled", true);
        owner.getPersistentData().putBoolean("abyss_domain_pending", false);

        Vec3 overCenter = new Vec3(ox, oy, oz);
        double catchRadius = 22.0;

        DomainInstance near = findNearbyDomain(overCenter, catchRadius * 2.0);
        if (near != null) {
            DomainClash.joinAsClashParticipant(owner, overworld, near);
            return;
        }

        DomainInstance inst = DomainInstanceManager.claim(
                owner.getUUID(), skillDomain, overworld.dimension(), overCenter);
        if (inst == null) return;

        DomainInstance raced = findNearbyDomainExcluding(overCenter, catchRadius * 2.0, inst.slot);
        if (raced != null) {
            DomainInstanceManager.release(owner.getUUID());
            DomainClash.joinAsClashParticipant(owner, overworld, raced);
            return;
        }

        MinecraftServer server = overworld.getServer();
        ServerLevel domainLevel = server.getLevel(DomainDimension.ID);
        if (domainLevel == null) {
            DomainInstanceManager.release(owner.getUUID());
            return;
        }

        DomainArenaService.forceLoadArena(domainLevel, inst);
        DomainArenaBuilder.build(domainLevel, inst.arenaCenter, skillDomain);
        DomainDecorations.spawn(domainLevel, inst);

// Construct the overworld sphere only after this
// domain has successfully claimed its own arena.
        DomainOverworldShell.place(
                overworld,
                overCenter,
                AbyssDomainCast.OVERWORLD_RADIUS);

        if (owner instanceof Mob mob) {
            mob.setTarget(null);
            mob.getNavigation().stop();
        }

        inst.returnPositions.put(owner.getUUID(), owner.position());

        Vec3 spawn = DomainSpawnPositions.casterSpawn(inst);

        owner.getPersistentData().putBoolean(
                "abyss_domain_transferring", true);

        DomainTeleport.teleport(
                owner,
                domainLevel,
                spawn.x,
                spawn.y,
                spawn.z);

        scheduleFinishEnter(server, owner.getUUID(), inst, overCenter, catchRadius, 0);
    }
    public static void startAbyssDomain(LivingEntity owner, double skillDomain,
                                        Vec3 overCenter, double catchRadius) {
        if (owner.level().isClientSide) return;
        if (!(owner.level() instanceof ServerLevel overworld)) return;
        if (DomainInstanceManager.getByOwner(owner.getUUID()) != null) return;
// Never create a closed arena while this caster
// already has an open domain active.
        if (OpenDomainLifecycle.isActive(owner.getUUID())) {
            return;
        }
// Open Malevolent Shrine does not create a separate arena.
        if (OpenDomain.shouldUseOpenDomain(owner, skillDomain)) {
            if (owner instanceof net.minecraft.server.level.ServerPlayer player) {
                OpenDomainLifecycle.start(player);
            }

            owner.getPersistentData().putBoolean(
                    "abyss_domain_pending", false);

            return;
        }

        owner.getPersistentData().putBoolean("abyss_domain_handled", true);
        owner.getPersistentData().putBoolean("abyss_domain_pending", false);

        DomainInstance near = findNearbyDomain(overCenter, catchRadius * 2.0);
        if (near != null) {
            DomainClash.joinAsClashParticipant(owner, overworld, near);
            return;
        }

        DomainInstance inst = DomainInstanceManager.claim(
                owner.getUUID(), skillDomain, overworld.dimension(), overCenter);
        if (inst == null) return;

        DomainInstance raced = findNearbyDomainExcluding(overCenter, catchRadius * 2.0, inst.slot);
        if (raced != null) {
            DomainInstanceManager.release(owner.getUUID());
            DomainClash.joinAsClashParticipant(owner, overworld, raced);
            return;
        }

        var server = overworld.getServer();
        ServerLevel domainLevel = server.getLevel(DomainDimension.ID);
        if (domainLevel == null) {
            DomainInstanceManager.release(owner.getUUID());
            return;
        }

        DomainArenaService.forceLoadArena(domainLevel, inst);
        DomainArenaBuilder.build(domainLevel, inst.arenaCenter, skillDomain);
        DomainDecorations.spawn(domainLevel, inst);

// Construct the overworld sphere only after this
// domain has successfully claimed its own arena.
        DomainOverworldShell.place(
                overworld,
                overCenter,
                AbyssDomainCast.OVERWORLD_RADIUS);

        inst.returnPositions.put(owner.getUUID(), owner.position());

        Vec3 spawn = DomainSpawnPositions.casterSpawn(inst);

        owner.getPersistentData().putBoolean(
                "abyss_domain_transferring", true);

        DomainTeleport.teleport(
                owner,
                domainLevel,
                spawn.x,
                spawn.y,
                spawn.z);

        scheduleFinishEnter(server, owner.getUUID(), inst, overCenter, catchRadius, 0);
    }
    private static void scheduleFinishEnter(
            MinecraftServer server,
            UUID ownerId,
            DomainInstance expectedInstance,
            Vec3 overCenter,
            double catchRadius,
            int attempt) {
        int when = server.getTickCount() + OWNER_VERIFY_DELAY;

        server.tell(new TickTask(when, () ->
                finishEnter(
                        ownerId,
                        expectedInstance,
                        overCenter,
                        catchRadius,
                        attempt)));
    }

    private static void finishEnter(
            UUID ownerId,
            DomainInstance expectedInstance,
            Vec3 overCenter,
            double catchRadius,
            int attempt
    ) {
        if (expectedInstance == null) return;

        DomainInstance inst =
                DomainInstanceManager.getBySlot(expectedInstance.slot);

        // Ignore scheduled checks from an older expansion.
        if (inst != expectedInstance) {
            com.ghosts.abyss.Abyss.LOGGER.warn(
                    "[Abyss Domain Debug] Ignored stale finishEnter " +
                            "owner={} slot={}",
                    ownerId,
                    expectedInstance.slot);
            return;
        }

        if (DomainInstanceManager.getByOwner(ownerId) != inst) return;
        if (!ownerId.equals(inst.ownerId)) return;

        MinecraftServer server = net.minecraftforge.server.ServerLifecycleHooks.getCurrentServer();
        if (server == null) return;

        ServerLevel domainLevel = server.getLevel(DomainDimension.ID);
        ServerLevel overworld = server.getLevel(inst.returnDim);
        if (overworld == null) overworld = server.overworld();


        LivingEntity ownerInDim =
                DomainArenaService.findLivingIn(domainLevel, ownerId);

        if (ownerInDim == null) {

            // The caster has not been confirmed inside yet.
            // Do NOT repeatedly teleport them.
            //
            // The initial dimension transfer was already
            // initiated when this domain was created.

            if (attempt < MAX_ENTER_RETRIES) {

                // Check again after OWNER_VERIFY_DELAY ticks.
                // Keep the arena and overworld sphere intact.
                scheduleFinishEnter(
                        server,
                        ownerId,
                        inst,
                        overCenter,
                        catchRadius,
                        attempt + 1);

                return;
            }

            com.ghosts.abyss.Abyss.LOGGER.error(
                    "[Abyss Domain Debug] Teleport verification failed! " +
                            "Owner={}, Slot={}, Attempt={}, " +
                            "ArenaCenter={}, Dimension={}",
                    ownerId,
                    inst.slot,
                    attempt,
                    inst.arenaCenter,
                    domainLevel == null
                            ? "NULL"
                            : domainLevel.dimension().location());

            softAbort(inst, domainLevel, overworld, ownerId);
            return;
        }

        double cx = inst.arenaCenter.getX() + 0.5;
        double cz = inst.arenaCenter.getZ() + 0.5;

        ownerInDim.getPersistentData().putDouble("x_pos_doma", cx);
        ownerInDim.getPersistentData().putDouble("y_pos_doma", inst.arenaCenter.getY());
        ownerInDim.getPersistentData().putDouble("z_pos_doma", cz);
        ownerInDim.getPersistentData().putDouble(
                "skill_domain", inst.skillDomain);
        ownerInDim.getPersistentData().putBoolean(
                "abyss_domain_handled", true);
        inst.ownerEntryConfirmed = true;
        ownerInDim.getPersistentData().putBoolean(
                "abyss_domain_transferring", false);
        var ownerData = ownerInDim.getPersistentData();

        if (ownerData.getBoolean("abyss_domain_committed")
                && ownerData.getLong("abyss_domain_end_tick") <= 0L) {

            long endTick =
                    server.getTickCount()
                            + AbyssDomainCast.DURATION_TICKS;

            ownerData.putLong(
                    "abyss_domain_end_tick",
                    endTick);

            com.ghosts.abyss.Abyss.LOGGER.info(
                    "[Abyss Domain] Arrival confirmed. " +
                            "Started domain duration for owner={} slot={}",
                    ownerId,
                    inst.slot);
        }
        var jcDomain = ForgeRegistries.MOB_EFFECTS.getValue(
                DomainEvents.DOMAIN_EFFECT_ID);

        if (jcDomain != null && !ownerInDim.hasEffect(jcDomain)) {
            ownerInDim.addEffect(
                    new net.minecraft.world.effect.MobEffectInstance(
                            jcDomain,
                            DomainEvents.DOMAIN_DURATION_TICKS,
                            0,
                            false,
                            false,
                            true));
        }

        pullOthers(overworld, domainLevel, inst, overCenter, catchRadius, ownerInDim);
    }


    private static void softAbort(
            DomainInstance inst,
            ServerLevel domainLevel,
            ServerLevel overworld,
            UUID ownerId) {
        // Never let an old scheduled task interfere
        // with a newer domain using the same slot.
        if (DomainInstanceManager.getBySlot(inst.slot) != inst
                || DomainInstanceManager.getByOwner(ownerId) != inst) {
            return;
        }

        MinecraftServer server =
                net.minecraftforge.server.ServerLifecycleHooks
                        .getCurrentServer();

        if (server == null) return;

        // Without a return dimension, we cannot
        // safely evacuate the arena.
        if (overworld == null) {
            com.ghosts.abyss.Abyss.LOGGER.error(
                    "[Abyss Domain] Recovery postponed: " +
                            "return dimension unavailable, slot={}",
                    inst.slot);

            scheduleAbortRecovery(
                    server, inst, ownerId);
            return;
        }

        // First restore the overworld terrain.
        // This also disables new domain_int entries,
        // preventing returned players from re-entering.
        DomainArenaService.loadReturnArea(overworld, inst);
        DomainOverworldShell.clear(
                overworld,
                inst.overworldCenter,
                AbyssDomainCast.OVERWORLD_RADIUS);

        if (domainLevel != null) {

            // Attempt to return every living participant
            // before doing anything to the arena.
            DomainArenaService.evacuateArena(
                    domainLevel,
                    overworld,
                    inst);

            // Check whether any living entity remains
            // in the arena after evacuation.
            int r = DomainDimension.OUTER_RADIUS + 4;
            BlockPos c = inst.arenaCenter;

            AABB arenaBox = new AABB(
                    c.getX() - r,
                    c.getY() - r,
                    c.getZ() - r,
                    c.getX() + r,
                    c.getY() + r,
                    c.getZ() + r);

            List<LivingEntity> remaining =
                    domainLevel.getEntitiesOfClass(
                            LivingEntity.class,
                            arenaBox,
                            e -> e.isAlive()
                                    && !e.getPersistentData()
                                    .getBoolean(
                                            "abyss_domain_decoration"));

            // Check the owner separately as well.
            // A failed transition could leave their
            // position outside the expected arena box.
            net.minecraft.server.level.ServerPlayer onlineOwner =
                    server.getPlayerList().getPlayer(ownerId);

            boolean ownerStillInDomain =
                    onlineOwner != null
                            && onlineOwner.serverLevel() == domainLevel;

            if (!remaining.isEmpty() || ownerStillInDomain) {

                com.ghosts.abyss.Abyss.LOGGER.warn(
                        "[Abyss Domain] Cannot clear slot={} " +
                                "because entities remain. Count={} " +
                                "OwnerStillInDomain={}",
                        inst.slot,
                        remaining.size(),
                        ownerStillInDomain);

                // Keep the arena and its chunk ticket.
                // Retry evacuation later.
                scheduleAbortRecovery(
                        server, inst, ownerId);

                return;
            }
        }

        // The owner must be accounted for before
        // we release their arena slot.
        LivingEntity owner =
                DomainArenaService.findLivingIn(
                        overworld, ownerId);

        if (owner == null) {
            com.ghosts.abyss.Abyss.LOGGER.warn(
                    "[Abyss Domain] Owner {} not found " +
                            "in return dimension. Keeping slot={} " +
                            "reserved for recovery.",
                    ownerId,
                    inst.slot);

            scheduleAbortRecovery(
                    server, inst, ownerId);

            return;
        }

        DomainArenaService.cleanupDomainMobs(
                domainLevel, inst);

        if (domainLevel != null) {
            DomainInstanceManager.clearArena(
                    domainLevel, inst);

            DomainArenaService.unloadArena(
                    domainLevel, inst);
        }

        DomainInstanceManager.release(ownerId);

        clearCastState(owner);

        com.ghosts.abyss.Abyss.LOGGER.info(
                "[Abyss Domain] Safely aborted " +
                        "domain slot={} owner={}",
                inst.slot,
                ownerId);
    }

    private static void scheduleAbortRecovery(
            MinecraftServer server,
            DomainInstance inst,
            UUID ownerId
    ) {
        // Try again after one second of server ticks.
        int when = server.getTickCount() + 20;

        server.tell(new TickTask(when, () -> {

            // Ignore recovery from an expired domain session.
            if (DomainInstanceManager.getBySlot(inst.slot) != inst
                    || DomainInstanceManager.getByOwner(ownerId) != inst) {
                return;
            }

            ServerLevel domainLevel =
                    server.getLevel(DomainDimension.ID);

            ServerLevel overworld =
                    server.getLevel(inst.returnDim);

            softAbort(
                    inst,
                    domainLevel,
                    overworld,
                    ownerId);
        }));
    }


    private static DomainInstance findNearbyDomain(Vec3 center, double maxDist) {
        for (int i = 0; i < DomainDimension.MAX_SLOTS; i++) {
            DomainInstance inst = DomainInstanceManager.getBySlot(i);
            if (inst == null) continue;
            if (inst.overworldCenter.distanceTo(center) < maxDist) {
                return inst;
            }
        }
        return null;
    }

    private static DomainInstance findNearbyDomainExcluding(Vec3 center, double maxDist, int excludeSlot) {
        for (int i = 0; i < DomainDimension.MAX_SLOTS; i++) {
            if (i == excludeSlot) continue;
            DomainInstance inst = DomainInstanceManager.getBySlot(i);
            if (inst == null) continue;
            if (inst.overworldCenter.distanceTo(center) < maxDist) {
                return inst;
            }
        }
        return null;
    }


    private static void pullOthers(
            ServerLevel overworld,
            ServerLevel domainLevel,
            DomainInstance inst,
            Vec3 center,
            double radius,
            LivingEntity ownerInDim) {
        AABB box = new AABB(
                center.x - radius,
                center.y - radius,
                center.z - radius,
                center.x + radius,
                center.y + radius,
                center.z + radius);

        List<LivingEntity> list = overworld.getEntitiesOfClass(
                LivingEntity.class,
                box,
                e -> e.isAlive()
                        && !e.getUUID().equals(ownerInDim.getUUID())
                        && e.distanceToSqr(center) <= radius * radius);

        Vec3 ownerReturn = inst.returnPositions.getOrDefault(
                ownerInDim.getUUID(),
                center);

        com.ghosts.abyss.Abyss.LOGGER.info(
                "[Abyss Domain] Owner: {}, capture center: {}, " +
                        "radius: {}, participants found: {}",
                ownerInDim.getName().getString(),
                center,
                radius,
                list.size());

        for (LivingEntity e : list) {
            UUID id = e.getUUID();

            Vec3 originalPosition = e.position();

            // Save the actual overworld location in case
            // we ever need to return this entity there.
            inst.returnPositions.putIfAbsent(
                    id,
                    originalPosition);

            Vec3 spawn = DomainSpawnPositions.capturedSpawn(
                    inst,
                    ownerReturn,
                    originalPosition);

            LivingEntity arrived = DomainTeleport.teleport(
                    e,
                    domainLevel,
                    spawn.x,
                    spawn.y,
                    spawn.z);

            com.ghosts.abyss.Abyss.LOGGER.info(
                    "[Abyss Domain] Participant: {}, result: {}, " +
                            "destination: {}",
                    e.getName().getString(),
                    arrived == null ? "FAILED" : "SUCCESS",
                    arrived == null
                            ? "none"
                            : arrived.level().dimension().location());
        }
    }


    /** Forced destruction, including when the caster is no longer present. */
    public static void breakDomainByOwnerId(UUID ownerId) {
        // Open domains have no barrier to shatter.
        if (OpenDomainLifecycle.isActive(ownerId)) {
            endByOwnerId(ownerId);
            return;
        }
        DomainInstance inst = DomainInstanceManager.getByOwner(ownerId);
        if (inst == null) return;
        // Keep the normal endByOwnerId method/mixin target intact. This flag
        // belongs to the actual arena and survives its safe evacuation retry.
        inst.collapseSoundRequested = true;
        endByOwnerId(ownerId);
    }

    public static void endByOwnerId(UUID ownerId) {
        var currentServer =
                net.minecraftforge.server.ServerLifecycleHooks
                        .getCurrentServer();

        if (currentServer != null
                && OpenDomainLifecycle.endByOwnerId(
                currentServer, ownerId)) {
            return;
        }
        DomainInstance inst = DomainInstanceManager.getByOwner(ownerId);
        if (inst == null) return;
        boolean broken = inst.collapseSoundRequested;

        MinecraftServer server = net.minecraftforge.server.ServerLifecycleHooks.getCurrentServer();
        if (server == null) return;

        ServerLevel domainLevel = server.getLevel(DomainDimension.ID);
        ServerLevel returnLevel = server.getLevel(inst.returnDim);
        if (returnLevel == null) returnLevel = server.overworld();

        final ServerLevel over = returnLevel;
        final Vec3 overCenter = inst.overworldCenter;
        DomainArenaService.loadReturnArea(returnLevel, inst);
        DomainOverworldShell.clear(returnLevel, overCenter, AbyssDomainCast.OVERWORLD_RADIUS);
        over.getChunkAt(BlockPos.containing(overCenter));


        if (domainLevel != null) {

            // First return living entities.
            DomainArenaService.evacuateArena(
                    domainLevel,
                    returnLevel,
                    inst);

            if (broken) DomainBreakSound.collapse(domainLevel, returnLevel, inst);

            // Never destroy an arena containing a player.
            if (hasLivingEntitiesInArena(server, domainLevel, inst)) {

                com.ghosts.abyss.Abyss.LOGGER.warn(
                        "[Abyss Domain] End delayed for slot={} " +
                                "because players are still inside.",
                        inst.slot);

                scheduleSafeEndRetry(server, inst);
                return;
            }

            // Everyone has left. Finish normal cleanup.
            DomainArenaService.cleanupDomainMobs(
                    domainLevel, inst);
            DomainArenaService.sweepArenaItems(
                    domainLevel, returnLevel, inst);
            DomainInstanceManager.clearArena(
                    domainLevel, inst);
            DomainArenaService.unloadArena(
                    domainLevel, inst);
        } else if (broken) {
            DomainBreakSound.collapse(null, returnLevel, inst);
        }


        DomainOverworldCleanup.triggerJcDomainBreak(over, overCenter);
        server.tell(new TickTask(server.getTickCount() + 20,
                () -> DomainOverworldCleanup.triggerJcDomainBreak(over, overCenter)));
        server.tell(new TickTask(server.getTickCount() + 40,
                () -> DomainOverworldCleanup.triggerJcDomainBreak(over, overCenter)));

        DomainInstanceManager.release(ownerId);

        // Unlock techniques after death-end
        LivingEntity owner = DomainArenaService.findLivingIn(over, ownerId);
        if (owner == null && domainLevel != null) {
            owner = DomainArenaService.findLivingIn(domainLevel, ownerId);
        }
        if (owner != null) {
            clearCastState(owner);
            TechniqueCooldownManager.startPostDomainCooldown(owner);
        }
    }

    public static void clearCastState(LivingEntity entity) {
        if (entity == null) return;
        var data = entity.getPersistentData();
        data.putBoolean("abyss_domain_active", false);
        data.putBoolean("abyss_domain_committed", false);
        data.putBoolean("abyss_domain_handled", false);
        // Allow a future expansion to schedule its own death cleanup.
        data.putBoolean("abyss_domain_end_scheduled", false);
        data.putBoolean("abyss_domain_owner_dead", false);
        data.putBoolean("abyss_domain_pending", false);
        data.putBoolean("abyss_domain_clashing", false);
        data.putBoolean("abyss_domain_transferring", false);
        data.putBoolean("abyss_dagon_domain_auth", false);
        data.putBoolean("abyss_cancel_domain_auth", false);
        data.putBoolean("abyss_domain_cancel_charging", false);
        data.putInt("abyss_domain_cancel_charge", 0);
        data.putLong("abyss_domain_end_tick", 0L);

        data.putDouble("cnt1", 0);
        data.putDouble("cnt2", 0);
        data.putDouble("cnt3", 0);
        data.putDouble("skill", 0);
        data.putDouble("select", 0);

        data.putBoolean("Failed", false);
        data.putBoolean("Cover", false);
        data.putBoolean("DomainDefeated", false);

        var ct = ForgeRegistries.MOB_EFFECTS.getValue(
                new ResourceLocation("jujutsucraft", "cursed_technique"));
        if (ct != null) entity.removeEffect(ct);

        var domain = ForgeRegistries.MOB_EFFECTS.getValue(
                new ResourceLocation("jujutsucraft", "domain_expansion"));
        if (domain != null && entity.hasEffect(domain)) {
            data.putBoolean("abyss_domain_transferring", true);
            data.putBoolean("abyss_domain_suppress_jc_expire", true);

            try {
                entity.removeEffect(domain);
            } finally {
                data.putBoolean("abyss_domain_suppress_jc_expire", false);
                data.putBoolean("abyss_domain_transferring", false);
            }
        }
    }

    public static void end(LivingEntity entity) {
        endInternal(entity, false);
    }

    /** A domain is broken, rather than manually cancelled or naturally expired. */
    public static void breakDomain(LivingEntity entity) {
        endInternal(entity, true);
    }

    private static void endInternal(LivingEntity entity, boolean broken) {
        if (entity.level().isClientSide) return;
        if (entity.getPersistentData().getBoolean("abyss_domain_transferring")) return;
// End open domains through their own lifecycle.
// Closed domains continue through the original logic.
        if (OpenDomainLifecycle.isActive(entity.getUUID())) {
            OpenDomainLifecycle.end(entity);
            return;
        }
        DomainInstance asOwner = DomainInstanceManager.getByOwner(entity.getUUID());

        // A challenger can close their domain without
        // being the owner of the arena.
        if (asOwner == null
                && entity.level() instanceof ServerLevel level
                && level.dimension().equals(DomainDimension.ID)) {

            DomainInstance arena =
                    DomainClash.findInstanceContaining(
                            entity.position());

            if (arena != null
                    && arena.participants.contains(
                    entity.getUUID())) {

                arena.participants.remove(entity.getUUID());
                DomainBreakSound.afterParticipantExit(level, arena, entity, broken);
                TechniqueCooldownManager.startPostDomainCooldown(entity);
                entity.getPersistentData().putBoolean(
                        "abyss_domain_clashing", false
                );

                entity.getPersistentData().putBoolean(
                        "abyss_domain_clash_active", false
                );

                DomainDecorations.sync(level, arena);

                // Restore the owner's complete domain
                // once every challenger has left.
                if (arena.participants.size() == 1) {

                    DomainClashController.reset(arena.slot);

                    DomainDecorations.clear(level, arena);

                    DomainArenaBuilder.rebuildAfterClash(
                            level,
                            arena.arenaCenter,
                            arena.skillDomain);

                    DomainDecorations.spawn(level, arena);
                }
            }
        }

        if (asOwner == null) {
            // Still unlock even if instance already gone (JC cancel race)
            clearCastState(entity);
            return;
        }

        MinecraftServer server = entity.level().getServer();
        if (server == null) return;

        ServerLevel domainLevel = server.getLevel(DomainDimension.ID);
        ServerLevel returnLevel = server.getLevel(asOwner.returnDim);
        if (returnLevel == null) returnLevel = server.overworld();

        // A mixed clash can temporarily promote an open caster to arena owner.
        // Losing that open cast should remain silent, even during evacuation.
        broken = broken && DomainBreakSound.isClosedCaster(asOwner, entity);
        LivingEntity winner = null;
        if (domainLevel != null) {
            winner = DomainClash.findActiveDomainInArena(domainLevel, asOwner, entity.getUUID());
        }

        if (winner != null) {
            DomainClash.transferOwnership(
                    asOwner, entity, winner, domainLevel);
            DomainBreakSound.afterParticipantExit(domainLevel, asOwner, entity, broken);
            clearCastState(entity);
            // The defeated caster suffers technique burnout.
            TechniqueCooldownManager.startPostDomainCooldown(entity);
            DomainCooldown.apply(entity);
            return;
        }
        // A vessel that won with an open domain now removes the temporary
        // closed shell. Its open domain itself is NOT ending.
        boolean shatter = broken || DomainBreakSound.vesselConversionRequested(asOwner, entity);
        if (shatter) asOwner.collapseSoundRequested = true;
        entity.getPersistentData().putDouble("x_pos_doma", asOwner.overworldCenter.x);
        entity.getPersistentData().putDouble("y_pos_doma", asOwner.overworldCenter.y);
        entity.getPersistentData().putDouble("z_pos_doma", asOwner.overworldCenter.z);
        DomainArenaService.loadReturnArea(returnLevel, asOwner);
        DomainOverworldShell.clear(returnLevel, asOwner.overworldCenter, AbyssDomainCast.OVERWORLD_RADIUS);

        if (domainLevel != null) {

            DomainArenaService.evacuateArena(
                    domainLevel,
                    returnLevel,
                    asOwner);

            if (shatter) DomainBreakSound.collapse(domainLevel, returnLevel, asOwner);

            // Do not remove the arena if a player
            // has not successfully returned.
            if (hasLivingEntitiesInArena(
                    server,
                    domainLevel,
                    asOwner)) {
                com.ghosts.abyss.Abyss.LOGGER.warn(
                        "[Abyss Domain] Cannot finish ending " +
                                "slot={} while players remain inside.",
                        asOwner.slot);
                scheduleSafeEndRetry(
                        server,
                        asOwner);

                return;}

            DomainArenaService.sweepArenaItems(
                    domainLevel,
                    returnLevel,
                    asOwner);
            DomainArenaService.cleanupDomainMobs(
                    domainLevel,
                    asOwner);
            DomainInstanceManager.clearArena(
                    domainLevel,
                    asOwner);
            DomainArenaService.unloadArena(
                    domainLevel,
                    asOwner);
        } else if (shatter) {
            DomainBreakSound.collapse(null, returnLevel, asOwner);
        }

        DomainOverworldCleanup.triggerJcDomainBreak(returnLevel, asOwner.overworldCenter);

        final Vec3 overCenter = asOwner.overworldCenter;
        final ServerLevel over = returnLevel;
        server.tell(new TickTask(server.getTickCount() + 20,
                () -> DomainOverworldCleanup.triggerJcDomainBreak(over, overCenter)));
        server.tell(new TickTask(server.getTickCount() + 40,
                () -> DomainOverworldCleanup.triggerJcDomainBreak(over, overCenter)));


        UUID ownerId = asOwner.ownerId;

// Find the actual caster after dimension transfer.
        LivingEntity returnedOwner =
                DomainArenaService.findLivingIn(
                        returnLevel,
                        ownerId);

        LivingEntity cleanupOwner =
                returnedOwner != null ? returnedOwner : entity;

        DomainInstanceManager.release(ownerId);

        clearCastState(cleanupOwner);
        TechniqueCooldownManager.startPostDomainCooldown(cleanupOwner);
        DomainCooldown.apply(cleanupOwner);

    }}