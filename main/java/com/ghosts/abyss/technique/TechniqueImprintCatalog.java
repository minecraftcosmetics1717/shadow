package com.ghosts.abyss.technique;

import java.util.List;

/** Base JC selectable innate techniques. Addon IDs are not assumed to be compatible. */
public final class TechniqueImprintCatalog {
    public record Entry(int id, String itemId, String displayName, String baseAdvancement) {}
    private TechniqueImprintCatalog() {}
    public static final List<Entry> ENTRIES = List.of(
            new Entry(1, "imprint_shrine", "Imprint of Shrine", "skill_sukuna"),
            new Entry(2, "imprint_infinity", "Imprint of Infinity", "skill_gojo"),
            new Entry(3, "imprint_speech", "Imprint of Cursed Speech", null),
            new Entry(4, "imprint_flames", "Imprint of Disaster Flames", "skill_jogo"),
            new Entry(5, "imprint_copy", "Imprint of Copy", "skill_copy"),
            new Entry(6, "imprint_shadows", "Imprint of Shadows", "skill_ten_shadows_technique"),
            new Entry(7, "imprint_amber", "Imprint of Mythical Beast Amber", null),
            new Entry(8, "imprint_tides", "Imprint of Disaster Tides", "skill_dagon"),
            new Entry(9, "imprint_star_rage", "Imprint of Star Rage", "skill_tsukumo"),
            new Entry(10, "imprint_blood", "Imprint of Blood Manipulation", "skill_blood_manipulation"),
            new Entry(11, "imprint_black_birds", "Imprint of Black Bird Manipulation", "skill_black_bird_manipulation"),
            new Entry(12, "imprint_granite", "Imprint of Cursed Energy Discharge", null),
            new Entry(13, "imprint_ratio", "Imprint of Ratio", "skill_nanami"),
            new Entry(14, "imprint_plants", "Imprint of Disaster Plants", "skill_hanami"),
            new Entry(15, "imprint_soul", "Imprint of the Soul", "skill_mahito"),
            new Entry(17, "imprint_comedy", "Imprint of Comedy", null),
            new Entry(18, "imprint_cursed_spirits", "Imprint of Cursed Spirit Manipulation", "skill_geto"),
            new Entry(19, "imprint_projection", "Imprint of Projection Sorcery", "skill_naoya"),
            new Entry(20, "imprint_boogie_woogie", "Imprint of Boogie Woogie", null),
            new Entry(22, "imprint_missiles", "Imprint of Explosive Fists", null),
            new Entry(23, "imprint_cockroaches", "Imprint of Cockroach Manipulation", null),
            new Entry(24, "imprint_ice", "Imprint of Ice Formation", "skill_uraume"),
            new Entry(25, "imprint_smallpox", "Imprint of Smallpox", null),
            new Entry(26, "imprint_blazing_courage", "Imprint of Blazing Courage", null),
            new Entry(27, "imprint_judgment", "Imprint of Judgment", "mastery_domain_expansion"),
            new Entry(28, "imprint_extinguishment", "Imprint of Technique Extinguishment", null),
            new Entry(29, "imprint_jackpot", "Imprint of Private Pure Love Train", "mastery_domain_expansion"),
            new Entry(30, "imprint_prayer", "Imprint of Prayer Song", null),
            new Entry(32, "imprint_earth", "Imprint of Earth Manipulation", null),
            new Entry(33, "imprint_cursed_corpses", "Imprint of Cursed Corpses", null),
            new Entry(34, "imprint_straw_doll", "Imprint of Straw Doll", null),
            new Entry(35, "imprint_moon_dregs", "Imprint of Moon Dregs", null),
            new Entry(36, "imprint_tool_manipulation", "Imprint of Tool Manipulation", null),
            new Entry(37, "imprint_shikigami", "Imprint of Dhruv’s Shikigami", null),
            new Entry(38, "imprint_sky", "Imprint of Sky Manipulation", null),
            new Entry(39, "imprint_construction", "Imprint of Construction", null),
            new Entry(40, "imprint_auspicious_beasts", "Imprint of Auspicious Beasts", null),
            new Entry(41, "imprint_antigravity", "Imprint of Antigravity System", null),
            new Entry(43, "imprint_rozetsu", "Imprint of Rozetsu", null),
            new Entry(44, "imprint_contract", "Imprint of Contractual Re-Creation", null),
            new Entry(45, "imprint_explosions", "Imprint of Explosive Flesh", null),
            new Entry(46, "imprint_immobilization", "Imprint of Immobilization", null),
            new Entry(47, "imprint_crystal", "Imprint of Crystal Curse", null)
    );

    public static Entry find(int id) {
        for (Entry entry : ENTRIES) {
            if (entry.id() == id) return entry;
        }
        return null;
    }

    public static boolean isOriginal(int id) {
        return id == 1 || id == 2 || id == 5 || id == 6 || id == 15;
    }
}
