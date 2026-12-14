package com.ghosts.abyss.reinforcement;

import com.ghosts.abyss.movement.MovementReinforcement;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;

/** Apply to a normal voluntary CE charge, after any existing cost calculation.
 * Never apply to CE capacity, regeneration, forced drains or RCT Burnout. */
public final class CeEfficiency {
    private CeEfficiency() {}
    public static double multiplier(Entity entity) {
        if (!(entity instanceof ServerPlayer player) || MovementReinforcement.fullRestriction(player)) return 1D;
        return 1D - .01D * ReinforcementData.level(player, ReinforcementStat.CE_EFFICIENCY);
    }
    public static double cost(Entity entity, double cost) {
        return Double.isFinite(cost) && cost > 0D ? cost * multiplier(entity) : cost;
    }
    public static double change(Entity entity, double delta) {
        return Double.isFinite(delta) && delta < 0D ? -cost(entity, -delta) : delta;
    }
}
