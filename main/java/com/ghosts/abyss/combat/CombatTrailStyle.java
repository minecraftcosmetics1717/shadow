package com.ghosts.abyss.combat;

/** Cosmetic classification only; does not change hitboxes, damage or attack timing. */
public enum CombatTrailStyle {
    SHARP, BLUNT, PUNCH, PIERCE, BLUNT_THRUST, FLEXIBLE;

    // Reuse the existing server-to-client Visual packet layout and channel.
    public static final int HINT_VISUAL = 5;
    public static final int HINT_CHANCE_DENOMINATOR = 5;

    public static CombatTrailStyle of(int type, int index) {
        if (type == CombatProfiles.FIST || (type == CombatProfiles.CLAW && index == 0)) return PUNCH;
        if (type == CombatProfiles.BATTLESTAFF && index >= 4) return BLUNT_THRUST;
        if (CombatProfiles.thrustEffect(type, index)) return PIERCE;
        if (type == CombatProfiles.BLACK_ROPE) return FLEXIBLE;
        return CombatProfiles.bladeEffect(type, index) ? SHARP : BLUNT;
    }
}
