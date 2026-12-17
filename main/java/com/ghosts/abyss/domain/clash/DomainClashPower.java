package com.ghosts.abyss.domain.clash;

import com.ghosts.abyss.entity.VesselBodyEntity;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.registries.ForgeRegistries;

/** Shared full-integrity power calculation for live clashes and prospective counters.
 * NPC levels are game-balance defaults, not a change to NPC attack damage or AI. */
public final class DomainClashPower {
    public static final String NPC_REFINEMENT_OVERRIDE = "abyss_npc_domain_refinement";
    private DomainClashPower() {}

    public static int refinement(LivingEntity caster) {
        if (caster instanceof Player player) return RefinementPoints.getRefinement(player);
        var data = caster.getPersistentData();
        // Explicit per-entity override, including zero, for custom encounters.
        if (data.contains(NPC_REFINEMENT_OVERRIDE, 99)) {
            return DomainRefinementExperience.clampLevel(data.getInt(NPC_REFINEMENT_OVERRIDE));
        }
        // Preserve positive levels set by older addons or encounter scripts.
        double legacy = data.getDouble(RefinementPoints.KEY_SPENT);
        if (Double.isFinite(legacy) && legacy > 0D) {
            return DomainRefinementExperience.clampLevel((int) legacy);
        }
        // Sukuna's knowledge is distinct from the vessel's finger-scaled strength.
        if (caster instanceof VesselBodyEntity) return 50;
        return defaultNpcRefinement(ForgeRegistries.ENTITY_TYPES.getKey(caster.getType()));
    }

    public static int defaultNpcRefinement(ResourceLocation id) {
        if (id == null) return 10;
        if ("jujutsucraft".equals(id.getNamespace())) {
            return switch (id.getPath()) {
                case "gojo_satoru", "sukuna", "sukuna_fushiguro", "sukuna_perfect", "kenjaku" -> 50;
                case "yorozu", "tsukumo_yuki" -> 40;
                case "hakari_kinji", "okkotsu_yuta_culling_game", "ishigori_ryu", "uro_takako", "uraume" -> 35;
                case "jogo", "kurusu_hana" -> 30;
                case "dagon", "mahito", "okkotsu_yuta" -> 25;
                case "higuruma_hiromi", "zenin_naoya_cursed_spirit" -> 20;
                case "choso", "gojo_satoru_school_days" -> 15;
                case "itadori_yuji_shinjuku", "fushiguro_megumi_shibuya", "fushiguro_megumi" -> 5;
                default -> 10;
            };
        }
        if ("jujutsucrafts".equals(id.getNamespace())) {
            return switch (id.getPath()) {
                case "kimono_sukuna", "kaori_kenjaku" -> 50;
                case "yorozu_tsumaki", "tsukmo_yuki_tombs_of_the_star" -> 40;
                case "ishigori_ryu_old", "uraume_heian" -> 35;
                case "mahito_modulo" -> 25;
                case "choso_tombs_of_the_star" -> 15;
                case "itadori_yuji_modulo" -> 5;
                default -> 10;
            };
        }
        return 10;
    }

    /** Same base formula for actual and projected domains; integrity is applied by the controller. */
    public static double fullIntegrityPower(LivingEntity caster, double skillDomain, int domainAmplifier) {
        if (caster == null || !caster.isAlive() || !Double.isFinite(skillDomain) || skillDomain <= 0D) return 0D;
        var strength = caster.getEffect(MobEffects.DAMAGE_BOOST);
        int strengthAmplifier = strength == null ? 0 : strength.getAmplifier();
        return fullIntegrityPower(strengthAmplifier, refinement(caster), skillDomain, domainAmplifier);
    }

    // Pure overload makes the balancing formula straightforward to test.
    static double fullIntegrityPower(int strengthAmplifier, int refinement, double skillDomain, int domainAmplifier) {
        double power = Math.max(0, strengthAmplifier) + 10D;
        if (domainAmplifier > 0) power *= 1.15D;
        if (skillDomain == 27D) power *= 1.5D;
        else if (skillDomain == 29D) power *= 2D;
        return power * ClashIntegrity.refinementMultiplier(refinement);
    }

    /** Preview both participants at the existing clash amplifier (1), before effects are applied.
     * The opening reservation system will call this before creating its shared arena. */
    public static double openingPower(LivingEntity caster, double skillDomain) {
        return fullIntegrityPower(caster, skillDomain, 1);
    }

    public static boolean canCounterOpening(LivingEntity challenger, double challengerDomain,
                                            LivingEntity openingCaster, double openingDomain) {
        if (challenger == null || openingCaster == null || challenger == openingCaster
                || challenger.level() != openingCaster.level()) return false;
        return canCounterOpening(openingPower(challenger, challengerDomain), openingPower(openingCaster, openingDomain));
    }

    static boolean canCounterOpening(double counterPower, double openingPower) {
        return Double.isFinite(counterPower) && Double.isFinite(openingPower)
                && counterPower > 0D && openingPower > 0D
                && counterPower > openingPower * ClashIntegrity.DEFEAT_RATIO + 1E-9D;
    }
}
