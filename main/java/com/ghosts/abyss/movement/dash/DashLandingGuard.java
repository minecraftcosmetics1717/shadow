package com.ghosts.abyss.movement.dash;

import com.ghosts.abyss.Abyss;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraftforge.event.entity.living.LivingFallEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import java.util.Map;
import java.util.WeakHashMap;

/** Short-lived, side-local ground-dash context. Corrects only spurious long fall distances. */
@Mod.EventBusSubscriber(modid = "abyss", bus = Mod.EventBusSubscriber.Bus.FORGE)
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

    /**
     * Do not inject into JC's private fall implementation: JujutsuCraftV overwrites it.
     * Forge exposes the distance before the normal-priority JC fall listener runs.
     * Keep the event uncancelled and retain actual long falls.
     */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static synchronized void onFall(LivingFallEvent event) {
        Entity entity = event.getEntity();
        if (!(entity instanceof Player)) return;
        observe(entity);
        State state = CONTEXT.get(entity);
        if (state == null || state.descended) return;
        double drop = Math.max(0D, state.peakY - entity.getY());
        float reported = event.getDistance();
        if (!Double.isFinite(drop) || drop > MAX_VERTICAL_DROP || !Float.isFinite(reported)) return;

        // Diagnostic even for a short fall: if a ground burst still happens, this
        // distinguishes a fall-event path from a different addon movement effect.
        Abyss.LOGGER.info("[Abyss dash] Ground-dash fall event on {} side (reported {}, observed drop {}).",
                entity.level().isClientSide ? "client" : "server", reported, drop);
        if (reported <= 8F) return;
        // A large reported fall during a verified flat-ground dash is inconsistent
        // with the tracked height. Correct the event, not the player's movement.
        event.setDistance((float) drop);
        Abyss.LOGGER.info("[Abyss dash] Corrected spurious long fall distance {} -> {}.", reported, drop);
    }
}
