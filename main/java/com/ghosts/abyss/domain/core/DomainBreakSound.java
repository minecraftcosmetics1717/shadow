package com.ghosts.abyss.domain.core;

import com.ghosts.abyss.domain.arena.DomainArenaService;
import com.ghosts.abyss.domain.open.OpenDomainLifecycle;
import com.ghosts.abyss.domain.open.OpeningDomainClash;
import com.ghosts.abyss.entity.VesselBodyEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/** Spatial shatter audio for a genuinely broken domain, never ordinary cleanup. */
@Mod.EventBusSubscriber(modid = "abyss", bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class DomainBreakSound {
    // Use the same individual glass sound, volume and pitch as JC.
    private static final float VOLUME = 1.0F;
    private static final float PITCH = 1.5F;
    private static final int WAVE_COUNT = 8;
    private static final int WAVE_INTERVAL = 2;
    private static final int SHELL_SOUNDS = 8;
    private static final int INNER_SOUNDS = 4;

    // Kept on the server thread. Only audio is delayed, not domain cleanup.
    private static final Map<ServerLevel, List<Shatter>> ACTIVE = new IdentityHashMap<>();

    private DomainBreakSound() {}

    private static void play(ServerLevel level, Vec3 pos) {
        level.playSound(null, BlockPos.containing(pos), SoundEvents.GLASS_BREAK,
                SoundSource.NEUTRAL, VOLUME, PITCH);
    }

    private static void startShatter(ServerLevel level, Vec3 center, double radius,
                                     DomainInstance arenaInstance) {
        if (level == null || center == null) return;
        Shatter shatter = new Shatter(center, radius, arenaInstance);
        // Start immediately after the barrier is torn down/players are returned.
        shatter.playWave(level);
        ACTIVE.computeIfAbsent(level, ignored -> new ArrayList<>()).add(shatter);
    }

    @SubscribeEvent
    public static void onLevelTick(TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.END
                || !(event.level instanceof ServerLevel level)) return;
        List<Shatter> shatters = ACTIVE.get(level);
        if (shatters == null) return;

        for (var it = shatters.iterator(); it.hasNext();) {
            Shatter shatter = it.next();
            // Do not carry delayed arena audio into a newly claimed slot.
            if (shatter.arenaInstance != null) {
                DomainInstance current = DomainInstanceManager.getBySlot(shatter.arenaInstance.slot);
                if (current != null && current != shatter.arenaInstance) {
                    it.remove();
                    continue;
                }
            }
            if (level.getGameTime() < shatter.nextTick) continue;
            shatter.playWave(level);
            if (shatter.wave >= WAVE_COUNT) it.remove();
        }
        if (shatters.isEmpty()) ACTIVE.remove(level);
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        ACTIVE.clear();
    }

    private static final class Shatter {
        private final Vec3 center;
        private final double radius;
        private final DomainInstance arenaInstance;
        private int wave;
        private long nextTick;

        private Shatter(Vec3 center, double radius, DomainInstance arenaInstance) {
            this.center = center;
            this.radius = radius;
            this.arenaInstance = arenaInstance;
        }

        private void playWave(ServerLevel level) {
            var random = ThreadLocalRandom.current();

            // Sweep the sphere from high to low, rotating the distributed
            // points on each wave so the shatter is not a single centered cue.
            double height = 0.85 - 1.7 * wave / (WAVE_COUNT - 1.0);
            double rotation = random.nextDouble(2.0 * Math.PI);
            double ringRadius = radius * Math.sqrt(1.0 - height * height);
            for (int i = 0; i < SHELL_SOUNDS; i++) {
                double angle = rotation + 2.0 * Math.PI * i / SHELL_SOUNDS;
                play(level, center.add(ringRadius * Math.cos(angle),
                        radius * height, ringRadius * Math.sin(angle)));
            }

            // At normal glass volume the 22-block outer shell is outside
            // the hearing range of a player returned to its center. Layer
            // nearby echoes over the shell sounds without raising volume.
            playInterior(level, center, INNER_SOUNDS);

            if (arenaInstance != null) {
                // Rare evacuation retry: a player may still be far from the
                // center of the much larger arena. Give nearby groups their
                // own interior echoes, without stacking them for every player.
                List<Vec3> anchors = new ArrayList<>();
                anchors.add(center);
                double reach = radius + 8.0;
                for (ServerPlayer player : level.players()) {
                    Vec3 pos = player.position();
                    if (pos.distanceToSqr(center) > reach * reach) continue;
                    if (anchors.stream().anyMatch(anchor -> anchor.distanceToSqr(pos) < 144.0)) continue;
                    anchors.add(pos);
                    playInterior(level, pos, INNER_SOUNDS);
                }
            }

            wave++;
            nextTick = level.getGameTime() + WAVE_INTERVAL;
        }

        private void playInterior(ServerLevel level, Vec3 anchor, int count) {
            var random = ThreadLocalRandom.current();
            double rotation = random.nextDouble(2.0 * Math.PI);
            for (int i = 0; i < count; i++) {
                double angle = rotation + 2.0 * Math.PI * i / count;
                double distance = random.nextDouble(5.0, 10.0);
                double height = random.nextDouble(-3.0, 5.0);
                play(level, anchor.add(Math.cos(angle) * distance, height,
                        Math.sin(angle) * distance));
            }
        }
    }

    /** The committed cast matters, not a player's selected open/closed preference. */
    public static boolean isClosedCaster(DomainInstance inst, LivingEntity caster) {
        if (OpenDomainLifecycle.isActive(caster.getUUID())
                || OpeningDomainClash.isOpenContender(inst, caster.getUUID())) return false;
        if (caster instanceof VesselBodyEntity) {
            var data = caster.getPersistentData();
            if (data.getBoolean("abyss_vessel_open_challenger")
                    || data.getBoolean("abyss_vessel_open_conversion")) return false;
        }
        return true;
    }

    /**
     * A participant losing territory is NOT a barrier breaking. Remember only
     * the special case where a forced loss leaves an open caster as the sole
     * survivor. Their existing conversion will actually remove the closed shell.
     * A voluntary or natural exit must not arm the shatter cue.
     */
    public static void afterParticipantExit(ServerLevel arena, DomainInstance inst,
                                            LivingEntity caster, boolean broken) {
        if (inst == null) return;
        inst.openVictorySoundOwner = null;
        if (!broken || caster == null || !inst.ownerEntryConfirmed
                || inst.participants.size() != 1 || !isClosedCaster(inst, caster)) return;
        UUID owner = inst.ownerId;
        LivingEntity survivor = DomainArenaService.findLivingIn(arena, owner);
        if (OpeningDomainClash.isOpenContender(inst, owner)
                || (survivor != null && survivor.isAlive() && !isClosedCaster(inst, survivor))) {
            inst.openVictorySoundOwner = owner;
        }
    }

    /** True only for an actual single open survivor of a broken closed domain. */
    public static boolean openVictoryRequested(DomainInstance inst, UUID winner) {
        return inst != null && winner != null && inst.participants.size() == 1
                && winner.equals(inst.ownerId) && winner.equals(inst.openVictorySoundOwner);
    }

    /** Vessel conversion uses the ordinary entity-based teardown, unlike the player conversion. */
    public static boolean vesselConversionRequested(DomainInstance inst, LivingEntity caster) {
        return caster instanceof VesselBodyEntity
                && caster.getPersistentData().getBoolean("abyss_vessel_open_conversion")
                && openVictoryRequested(inst, caster.getUUID());
    }

    /** Call after evacuation, so returned players hear it in the origin dimension.
     * Anyone still inside during a safe cleanup retry can also hear it there.
     */
    public static void collapse(ServerLevel arena, ServerLevel origin, DomainInstance inst) {
        if (inst == null || !inst.ownerEntryConfirmed || inst.collapseSoundPlayed) return;
        inst.collapseSoundPlayed = true;
        if (arena != null && arena.dimension().equals(DomainDimension.ID)) {
            startShatter(arena, Vec3.atCenterOf(inst.arenaCenter),
                    DomainDimension.OUTER_RADIUS, inst);
        }
        startShatter(origin, inst.overworldCenter, AbyssDomainCast.OVERWORLD_RADIUS, null);
    }

    /** A committed closed cast is shattered immediately by an established open territory. */
    public static void rejected(LivingEntity caster) {
        if (caster.level() instanceof ServerLevel level) {
            startShatter(level, caster.position(), AbyssDomainCast.OVERWORLD_RADIUS, null);
        }
    }
}
