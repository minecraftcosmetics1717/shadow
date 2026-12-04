package com.ghosts.abyss.blood;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

/** JC advancements are authoritative; character-specific Strength is not a rank. */
public final class BloodGradeScaling {
    private static final String[] GRADES = {"sorcerer_grade_4", "sorcerer_grade_3", "sorcerer_grade_2_semi", "sorcerer_grade_2", "sorcerer_grade_1_semi", "sorcerer_grade_1", "sorcerer_grade_special"};
    // Rounded midpoint of native JC uncharged/fully charged damage,
    // using normal grade-derived Strength and base attack damage 1.
    // Do not apply Strength again: Yuji and Choso share the same grade table.
    private static final float[] BEAM = {36, 44, 61, 86, 103, 119, 136, 194};
    private static final float[] EXORCISM = {8, 8, 6, 4, 2, 2, 2, 2};
    private static final float[] CONVERGENCE = {5, 4, 3, 2, 2, 1, 1, 1};
    private BloodGradeScaling() {}
    public static int grade(ServerPlayer p) {
        for (int i = GRADES.length - 1; i >= 0; i--) {
            var a = p.server.getAdvancements().getAdvancement(new ResourceLocation("jujutsucraft", GRADES[i]));
            if (a != null && p.getAdvancements().getOrStartProgress(a).isDone()) return i + 1;
        }
        return 0;
    }
    public static float beam(ServerPlayer p, boolean moving) { return BEAM[grade(p)] * (moving ? .3F : 1F); }
    public static float selfCost(ServerPlayer p, int skill) {
        int grade = grade(p);
        return switch (skill) {
            case 1005 -> EXORCISM[grade];
            case 1006 -> CONVERGENCE[grade];
            case 1010 -> 4F; // Crimson Binding: two hearts
            case 1011 -> 6F; // Blood Meteorite: three hearts
            case 1016 -> 16F;
            case 1009, 1018 -> 2F;
            case 1019 -> 1F;
            default -> 0F;
        };
    }
}
