package com.ghosts.abyss.domain.expansion;

import com.ghosts.abyss.domain.core.AbyssDomainCast;
import com.ghosts.abyss.domain.core.DomainDimension;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Server-only warning sessions; no potion, scoreboard team or Six Eyes state changes. */
@Mod.EventBusSubscriber(modid = "abyss", bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class DomainCastWarning {
    private static final double RADIUS = AbyssDomainCast.OVERWORLD_RADIUS;
    private static final int REFRESH_TICKS = 4;
    private static final Map<UUID, Session> SESSIONS = new HashMap<>();
    private static final ResourceLocation START_SOUND = new ResourceLocation("jujutsucraft", "wind_chime");

    private DomainCastWarning() {}

    private static final class Session {
        final LivingEntity caster;
        final ServerLevel level;
        final int domainId;
        final Set<UUID> viewers = new HashSet<>();
        int lastTick;
        int lastRefresh;

        Session(LivingEntity caster, ServerLevel level, int domainId, int tick) {
            this.caster = caster;
            this.level = level;
            this.domainId = domainId;
            lastTick = tick;
            lastRefresh = tick - REFRESH_TICKS;
        }

        DomainCastWarningNetwork.State state(boolean active) {
            return new DomainCastWarningNetwork.State(caster.getId(), caster.getUUID(),
                    level.dimension().location(), domainId, active);
        }
    }

    public static boolean fastDomain(double domainId) {
        return domainId == AbyssDomainCast.HAKARI_SKILL_DOMAIN
                || domainId == AbyssDomainCast.HIGURUMA_SKILL_DOMAIN;
    }

    /** Called only after the real domain-charge procedure has advanced. */
    public static void charging(LivingEntity caster, double domainId) {
        if (!(caster.level() instanceof ServerLevel level) || !caster.isAlive() || caster.isRemoved()
                || fastDomain(domainId)) {
            clear(caster);
            return;
        }
        int tick = level.getServer().getTickCount();
        UUID id = caster.getUUID();
        Session session = SESSIONS.get(id);
        if (session == null || session.caster != caster || session.level != level
                || session.domainId != (int) domainId) {
            if (session != null) close(session);
            session = new Session(caster, level, (int) domainId, tick);
            SESSIONS.put(id, session);
            // One spatial warning sound at charge start, not once per tick or per recipient.
            if (!level.dimension().equals(DomainDimension.ID)) {
                SoundEvent sound = ForgeRegistries.SOUND_EVENTS.getValue(START_SOUND);
                if (sound == null) sound = SoundEvents.AMETHYST_BLOCK_CHIME;
                level.playSound(null, caster.getX(), caster.getY(), caster.getZ(),
                        sound, SoundSource.PLAYERS, 1.4F, 0.9F);
            }
        }
        session.lastTick = tick;
        boolean refresh = tick - session.lastRefresh >= REFRESH_TICKS;
        Set<UUID> current = new HashSet<>();
        for (ServerPlayer viewer : level.players()) {
            if (viewer.distanceToSqr(caster) > RADIUS * RADIUS) continue;
            UUID viewerId = viewer.getUUID();
            current.add(viewerId);
            if (refresh || !session.viewers.contains(viewerId)) {
                DomainCastWarningNetwork.send(viewer, session.state(true));
            }
        }
        for (UUID old : session.viewers) {
            if (!current.contains(old)) sendStop(session, old);
        }
        session.viewers.clear();
        session.viewers.addAll(current);
        if (refresh) session.lastRefresh = tick;
    }

    public static void clear(LivingEntity caster) {
        if (caster.level().isClientSide) return;
        Session session = SESSIONS.get(caster.getUUID());
        if (session != null && session.caster == caster) {
            SESSIONS.remove(caster.getUUID());
            close(session);
        }
    }

    private static void sendStop(Session session, UUID viewerId) {
        ServerPlayer viewer = session.level.getServer().getPlayerList().getPlayer(viewerId);
        if (viewer != null) DomainCastWarningNetwork.send(viewer, session.state(false));
    }

    private static void close(Session session) {
        for (UUID viewerId : session.viewers) sendStop(session, viewerId);
        session.viewers.clear();
    }

    @SubscribeEvent
    public static void serverTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        int tick = event.getServer().getTickCount();
        Iterator<Session> it = SESSIONS.values().iterator();
        while (it.hasNext()) {
            Session s = it.next();
            // If the real cast stopped ticking (interrupt, death, logout, teleport),
            // retire the warning even if the normal procedure never gets another call.
            if (s.lastTick < tick || !s.caster.isAlive() || s.caster.isRemoved()
                    || s.caster.level() != s.level) {
                it.remove();
                close(s);
            }
        }
    }

    @SubscribeEvent
    public static void stopped(ServerStoppedEvent event) {
        SESSIONS.clear();
    }
}
