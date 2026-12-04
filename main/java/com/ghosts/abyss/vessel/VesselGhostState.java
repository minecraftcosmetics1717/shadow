package com.ghosts.abyss.vessel;

import net.minecraft.world.entity.Entity;

/** A transient, synchronized possession flag. It is not a game mode or a saved ability. */
public interface VesselGhostState {
    boolean abyss$isPossessed();
    void abyss$setPossessed(boolean possessed);

    static boolean hidden(Entity entity) {
        return entity instanceof VesselGhostState state && state.abyss$isPossessed();
    }

    static void set(Entity entity, boolean possessed) {
        if (entity instanceof VesselGhostState state) state.abyss$setPossessed(possessed);
    }
}
