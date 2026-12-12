package com.ghosts.abyss.combat;

import com.ghosts.abyss.vessel.VesselAwakening;
import com.ghosts.abyss.vessel.YujiProgression;
import net.mcreator.jujutsucraft.init.JujutsucraftModMobEffects;
import net.mcreator.jujutsucraft.network.JujutsucraftModVariables;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Server-owned character and grade bonuses, separate from weapon balance. */
@Mod.EventBusSubscriber(modid = "abyss", bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class CombatTraits {
    private CombatTraits() {}

    public static final double NORMAL = 1.0D;
    public static final double GLOBAL_ATTACK_SPEED = 1.10D;
    public static final double ITADORI = 1.10D;
    public static final double SEMI_HEAVENLY = 1.20D;
    public static final double FLOWING_RED_SCALE = 1.30D;
    public static final double JACKPOT_HAKARI = 1.40D;
    public static final double GOJO = 1.50D;
    public static final double RELEASED_ITADORI = 1.60D;
    public static final double KASHIMO = 1.70D;
    public static final double FULL_HEAVENLY = 1.80D;
    public static final double MYTHICAL_BEAST_AMBER = 1.90D;
    public static final double SPECIAL_GOJO_SUKUNA = 2.00D;
    public static final double PROJECTION_SORCERY = 2.25D;
    public static final int MIN_ATTACK_TICKS = 5;
    public static final int MAX_ATTACK_TICKS = 100;

    // Highest rank first. Actual JC advancements, not its adjusted PlayerLevel.
    private enum Grade {
        SPECIAL("sorcerer_grade_special", 1.30D),
        ONE("sorcerer_grade_1", 1.20D),
        SEMI_ONE("sorcerer_grade_1_semi", 1.15D),
        TWO("sorcerer_grade_2", 1.10D),
        SEMI_TWO("sorcerer_grade_2_semi", 1.075D),
        THREE("sorcerer_grade_3", 1.05D),
        FOUR("sorcerer_grade_4", 1.00D),
        UNGRADED(null, 1.00D);

        final ResourceLocation advancement;
        final double multiplier;
        Grade(String path, double multiplier) {
            this.advancement = path == null ? null : new ResourceLocation("jujutsucraft", path);
            this.multiplier = multiplier;
        }
    }

    private static final String RELEASED = "abyss_combat_yuji_released";

    private static Grade grade(ServerPlayer player) {
        for (Grade grade : Grade.values()) {
            if (grade.advancement == null) continue;
            var advancement = player.server.getAdvancements().getAdvancement(grade.advancement);
            if (advancement != null && player.getAdvancements().getOrStartProgress(advancement).isDone()) {
                return grade;
            }
        }
        return Grade.UNGRADED;
    }

    public static double gradeMultiplier(ServerPlayer player) {
        return grade(player).multiplier;
    }

    private static double activeTechnique(JujutsucraftModVariables.PlayerVariables vars) {
        return vars.SecondTechnique ? vars.PlayerCurseTechnique2 : vars.PlayerCurseTechnique;
    }

    private static boolean releasedItadori(ServerPlayer player) {
        if (!VesselAwakening.isItadori(player) || VesselAwakening.isVessel(player)) return false;
        // Backward compatibility for existing transfers that left a progression record.
        return player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG).getBoolean(RELEASED)
                || YujiProgression.shrineAwakened(player)
                || YujiProgression.doubleBlackFlashProgression(player);
    }

    /** Invoke only when the successful transfer transaction removes the source's fingers. */
    public static void recordSuccessfulTransfer(ServerPlayer player) {
        var root = player.getPersistentData();
        var saved = root.getCompound(Player.PERSISTED_NBT_TAG);
        saved.putBoolean(RELEASED, true);
        root.put(Player.PERSISTED_NBT_TAG, saved);
    }

    @SubscribeEvent
    public static void onClone(PlayerEvent.Clone event) {
        if (event.getEntity() instanceof ServerPlayer player
                && event.getOriginal().getPersistentData().getCompound(Player.PERSISTED_NBT_TAG)
                .getBoolean(RELEASED)) {
            recordSuccessfulTransfer(player);
        }
    }

    public static double characterMultiplier(ServerPlayer player) {
        return characterMultiplier(player, grade(player));
    }

    private static double characterMultiplier(ServerPlayer player, Grade grade) {
        var vars = player.getCapability(JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY).orElse(null);
        if (vars == null) return NORMAL;
        double ct = activeTechnique(vars);
        double speed = NORMAL;
        if (ct == 21D) speed = releasedItadori(player) ? RELEASED_ITADORI : ITADORI;
        if (ct == 2D) speed = grade == Grade.SPECIAL ? SPECIAL_GOJO_SUKUNA : GOJO;
        if (ct == 1D && grade == Grade.SPECIAL) speed = SPECIAL_GOJO_SUKUNA;
        if (ct == 19D) speed = PROJECTION_SORCERY;
        if (ct == 7D) {
            speed = player.hasEffect(JujutsucraftModMobEffects.MYTHICAL_BEAST_AMBER_EFFECT.get())
                    ? MYTHICAL_BEAST_AMBER : KASHIMO;
        }
        if (ct == 29D && player.hasEffect(JujutsucraftModMobEffects.JACKPOT.get())) {
            speed = Math.max(speed, JACKPOT_HAKARI);
        }
        if (ct == 10D) {
            var redScale = player.getEffect(JujutsucraftModMobEffects.DEATH_PAINTING_BLOOD.get());
            // Amplifier zero is blood poisoning, not Flowing Red Scale.
            if (redScale != null && redScale.getAmplifier() > 0) {
                speed = Math.max(speed, FLOWING_RED_SCALE);
            }
        }
        if (grade == Grade.SPECIAL && player.hasEffect(JujutsucraftModMobEffects.SUKUNA_EFFECT.get())) {
            speed = Math.max(speed, SPECIAL_GOJO_SUKUNA);
        }
        // Match native JC's former-CE thresholds; require the actual physical gifted
        // effect as well, so uninitialized zero CE does not grant full restriction.
        var physical = player.getEffect(JujutsucraftModMobEffects.PHYSICAL_GIFTED_EFFECT.get());
        if (vars.PlayerCurseTechnique != 0D && physical != null) {
            if (vars.PlayerCursePowerFormer == 0D && physical.getAmplifier() >= 4) {
                speed = Math.max(speed, FULL_HEAVENLY);
            } else if (vars.PlayerCursePowerFormer > 0D && vars.PlayerCursePowerFormer < 100D) {
                speed = Math.max(speed, SEMI_HEAVENLY);
            }
        }
        return speed;
    }

    /** Grade and character multiply; character bonuses themselves never stack. */
    public static double speedMultiplier(Player player) {
        if (!(player instanceof ServerPlayer serverPlayer)) return NORMAL;
        Grade grade = grade(serverPlayer);
        return characterMultiplier(serverPlayer, grade)
                * grade.multiplier
                * GLOBAL_ATTACK_SPEED;
    }

    /** Pass the unrounded, weapon-adjusted duration here before sending the swing packet. */
    public static int scaleDuration(Player player, double weaponAdjustedTicks) {
        if (!Double.isFinite(weaponAdjustedTicks) || weaponAdjustedTicks <= 0D) {
            weaponAdjustedTicks = MAX_ATTACK_TICKS;
        }
        return Math.max(MIN_ATTACK_TICKS, Math.min(MAX_ATTACK_TICKS,
                (int) Math.ceil(weaponAdjustedTicks / speedMultiplier(player))));
    }

    /** Only the active technique grants guard bypass. Perfect parries are checked separately. */
    public static boolean bypassesBlock(LivingEntity attacker) {
        if (!(attacker instanceof ServerPlayer player)) return false;
        return player.getCapability(JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY)
                .map(vars -> {
                    double ct = activeTechnique(vars);
                    return ct == 7D || ct == 29D;
                }).orElse(false);
    }
}
