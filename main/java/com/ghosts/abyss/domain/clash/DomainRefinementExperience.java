package com.ghosts.abyss.domain.clash;

/** Total time held, measured in server ticks. No points are spent on Domain Expansion. */
public final class DomainRefinementExperience {
    public static final int MAX_LEVEL = 50;
    public static final int TICKS_PER_SECOND = 20;
    private DomainRefinementExperience() {}
    public static int clampLevel(int level) { return Math.max(0, Math.min(MAX_LEVEL, level)); }
    public static int requiredTicks(int level) {
        return level >= MAX_LEVEL ? 0 : (30 + 5 * clampLevel(level)) * TICKS_PER_SECOND;
    }
    public static int totalTicksForLevel(int level) {
        int n = clampLevel(level);
        return (30 * n + 5 * n * (n - 1) / 2) * TICKS_PER_SECOND;
    }
    public static int clampTicks(int ticks) { return Math.max(0, Math.min(totalTicksForLevel(MAX_LEVEL), ticks)); }
    public static int level(int ticks) {
        int xp = clampTicks(ticks), level = 0;
        while (level < MAX_LEVEL && xp >= totalTicksForLevel(level + 1)) level++;
        return level;
    }
    public static int progressTicks(int ticks) {
        int xp = clampTicks(ticks);
        return xp - totalTicksForLevel(level(xp));
    }
}
