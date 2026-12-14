package com.ghosts.abyss.reinforcement;

/** Stable wire/save identifiers. Append future stats rather than reordering. */
public enum ReinforcementStat {
    HEALTH("Health", "health", true),
    SPEED("Speed", "speed", true),
    ATTACK_SPEED("Attack Speed", "attack_speed", true),
    AGILITY("Agility", "agility", false),
    CE_EFFICIENCY("CE Efficiency", "ce_efficiency", true);

    public static final int MAX_LEVEL = 20;
    public final String label, key;
    public final boolean implemented;
    ReinforcementStat(String label, String key, boolean implemented) {
        this.label = label; this.key = key; this.implemented = implemented;
    }
    public String bonus(int level) {
        return switch (this) {
            case HEALTH -> "+" + (2 * level) + " HP";
            case SPEED -> "+" + (5 * level) + "% speed";
            case ATTACK_SPEED -> "+" + (2 * level) + "% swing speed";
            case AGILITY -> "-" + (2 * level) + "% dash cooldown";
            case CE_EFFICIENCY -> "-" + level + "% CE cost";
        };
    }
    public static ReinforcementStat fromId(int id) {
        return id >= 0 && id < values().length ? values()[id] : null;
    }
}
