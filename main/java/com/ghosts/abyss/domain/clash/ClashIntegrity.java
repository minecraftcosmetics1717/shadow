package com.ghosts.abyss.domain.clash;

/** JC-style health strain, independent of the native domain effect's NBT resets. */
final class ClashIntegrity {
    static final double HEAL_RECOVERY = .50D;
    static final double DAMAGE_MULTIPLIER = 2D;
    static final double DEFEAT_RATIO = .40D;
    static final int DEFEAT_TICKS = 40;
    private static final double EPSILON = 1E-9;

    private double strain;
    private double lastHealth = Double.NaN;
    private int losingTicks;

    void sample(double health) {
        if (!Double.isFinite(health)) return;
        if (Double.isFinite(lastHealth)) {
            double delta = lastHealth - health;
            strain = Math.max(0D, strain + (delta >= 0D ? delta : delta * HEAL_RECOVERY));
        }
        lastHealth = health;
    }

    // A replacement entity / unloaded interval must not count as a hit or a heal.
    void rebaseline(double health) { lastHealth = health; losingTicks = 0; }
    void resetPressure() { losingTicks = 0; }
    double strain() { return strain; }

    double integrity(double maxHealth) {
        return Math.max(0D, 1D - DAMAGE_MULTIPLIER * strain / Math.max(1D, maxHealth));
    }

    static double refinementMultiplier(double refinement) {
        if (!Double.isFinite(refinement)) refinement = 0D;
        return 1D + Math.max(0D, Math.min(50D, refinement)) / 100D;
    }

    boolean shouldCollapse(double integrity, double power, double strongestOpponent) {
        if (integrity <= EPSILON) return true;
        if (strongestOpponent > 0D && power <= strongestOpponent * DEFEAT_RATIO + EPSILON) {
            losingTicks = Math.min(DEFEAT_TICKS, losingTicks + 1);
        } else {
            losingTicks = 0;
        }
        return losingTicks >= DEFEAT_TICKS;
    }
}
