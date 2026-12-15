package com.ghosts.abyss.movement.dash;

import com.ghosts.abyss.Abyss;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import java.util.Map;
import java.util.WeakHashMap;

/** Short-lived, side-local ground-dash context. Does not modify motion or fall damage. */
public final class DashLandingGuard {
    private static final int WINDOW = 12;
    private static final double MAX_VERTICAL_DROP = 1.25D;
    // Use entity identity, not UUID: the client and integrated server have different entities.
    private static final Map<Entity, State> CONTEXT = new WeakHashMap<>();
    private static final class State {
        final Level level;
        final int start;
        double peakY;
        boolean descended;
        State(Entity entity) {
            level = entity.level(); start = entity.tickCount; peakY = entity.getY();
        }
    }
    private DashLandingGuard() {}

    public static synchronized void begin(Entity entity) {
        CONTEXT.remove(entity);
        // Never mask a landing from a dash that began during a genuine jump or fall.
        if (entity instanceof Player && entity.onGround() && entity.fallDistance <= 1F)
            CONTEXT.put(entity, new State(entity));
    }

    public static synchronized void clear(Entity entity) { CONTEXT.remove(entity); }

    public static synchronized void observe(Entity entity) {
        State state = CONTEXT.get(entity);
        if (state == null) return;
        int age = entity.tickCount - state.start;
        if (age < 0 || age > WINDOW || entity.level() != state.level || !entity.isAlive()) {
            CONTEXT.remove(entity);
            return;
        }
        state.peakY = Math.max(state.peakY, entity.getY());
        if (state.peakY - entity.getY() > MAX_VERTICAL_DROP) state.descended = true;
    }

    /** Only change JC's special impact threshold for a spurious flat-ground landing. */
    public static synchronized double impactThreshold(Entity entity, double reportedDistance, double original) {
        if (!(entity instanceof Player) || !Double.isFinite(reportedDistance) || reportedDistance <= original)
            return original;
        observe(entity);
        State state = CONTEXT.get(entity);
        if (state == null || state.descended) return original;
        double drop = state.peakY - entity.getY();
        if (!Double.isFinite(drop) || drop > MAX_VERTICAL_DROP) return original;
        // Retain the actual fall event and its distance. Only bypass JC's heavy-landing branch.
        Abyss.LOGGER.info("[Abyss dash] Suppressed native heavy landing on {} side (reported {}, vertical drop {}).",
                entity.level().isClientSide ? "client" : "server", reportedDistance, drop);
        return reportedDistance;
    }
}
