package com.ghosts.abyss.combat.npc;

import com.ghosts.abyss.combat.CombatProfiles;
import com.ghosts.abyss.combat.CombatTraits;
import net.mcreator.jujutsucraft.entity.ItadoriYujiEntity;
import net.mcreator.jujutsucraft.entity.KusakabeAtsuyaEntity;
import net.mcreator.jujutsucraft.init.JujutsucraftModItems;
import net.minecraft.world.entity.LivingEntity;

/** Explicitly opted-in combatants and their initial tuning. */
public final class NpcCombatProfiles {
    private NpcCombatProfiles() {}
    public record Profile(int type, double baseTicks, double characterSpeed, double gradeSpeed,
                          double baseDamage, int maxCombo, float followUpChance,
                          float aggression, float defense, float reactionSpeed, float intelligence, float patience) {
        public int duration() {
            return Math.max(CombatTraits.MIN_ATTACK_TICKS, Math.min(CombatTraits.MAX_ATTACK_TICKS,
                    (int)Math.ceil(baseTicks / (CombatTraits.GLOBAL_ATTACK_SPEED * characterSpeed * gradeSpeed))));
        }
    }
    public static final Profile YUJI = new Profile(CombatProfiles.FIST, CombatProfiles.FIST_TICKS,
            CombatTraits.ITADORI, 1.10D, 4D, 3, .85F, .95F,.45F,.70F,.80F,.35F);
    // Native weak sword strike base 9; grade-one tuning is provisional. Two alternating cuts.
    public static final Profile KUSAKABE = new Profile(CombatProfiles.SWORD, 16D / CombatProfiles.SWORD_SPEED,
            1D, 1.20D, 9D, 2, .35F, .35F,.95F,.90F,.95F,.85F);
    public static Profile profile(LivingEntity entity) {
        if (entity == null) return null;
        if (entity.getClass() == ItadoriYujiEntity.class) return YUJI;
        if (entity.getClass() == KusakabeAtsuyaEntity.class) return KUSAKABE;
        return null;
    }
    public static boolean supported(LivingEntity entity) { return profile(entity) != null; }
    public static boolean unarmed(LivingEntity entity) {
        return entity.getMainHandItem().isEmpty() && entity.getOffhandItem().isEmpty();
    }
    public static boolean loadout(LivingEntity entity) {
        Profile p = profile(entity);
        return p == YUJI ? unarmed(entity) : p == KUSAKABE
                && entity.getMainHandItem().is(JujutsucraftModItems.SWORD_KUSAKABE.get()) && entity.getOffhandItem().isEmpty();
    }
}
