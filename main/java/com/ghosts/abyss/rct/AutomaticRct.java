package com.ghosts.abyss.rct;

import com.ghosts.abyss.AbyssGamerules;
import com.ghosts.abyss.progression.GojoProgression;
import com.ghosts.abyss.tenshadows.RoundDeerBehavior;
import com.ghosts.abyss.vessel.VesselGhostState;
import net.mcreator.jujutsucraft.init.JujutsucraftModMobEffects;
import net.mcreator.jujutsucraft.network.JujutsucraftModVariables;
import net.mcreator.jujutsucraft.procedures.ActiveTickConditionProcedure;
import net.mcreator.jujutsucraft.procedures.LogicStartPassiveProcedure;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.core.particles.SimpleParticleType;
import net.mcreator.jujutsucraft.init.JujutsucraftModParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Limitless mastery: automatic personal healing and brain-refresh Infinity upkeep. */
@Mod.EventBusSubscriber(modid = "abyss", bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class AutomaticRct {
    public static final int COST = 20;
    public static final double MANUAL_CE_PER_TICK = 10.0D;
    public static final double AUTO_HEAL_CE_PER_TICK = 10.0D;
    private static final String PURCHASED = "abyss_automatic_rct";
    private static final String LAST_CHARGE = "abyss_manual_infinity_tick";
    private static final String LAST_SYNC = "abyss_automatic_rct_sync";
    private static final String MANAGED = "abyss_managed_infinity";

    private AutomaticRct() {}

    private static CompoundTag saved(ServerPlayer p) {
        CompoundTag data = p.getPersistentData();
        if (!data.contains(Player.PERSISTED_NBT_TAG, 10)) data.put(Player.PERSISTED_NBT_TAG, new CompoundTag());
        return data.getCompound(Player.PERSISTED_NBT_TAG);
    }

    public static boolean purchased(ServerPlayer p) { return saved(p).getBoolean(PURCHASED); }
    public static boolean gradeEligible(ServerPlayer p) {
        return GojoProgression.hasAdvancement(p, "jujutsucraft:sorcerer_grade_3");
    }
    public static boolean requirements(ServerPlayer p) {
        return GojoProgression.isGojo(p) && RctProgression.level(p) >= 2 && gradeEligible(p)
                && AbyssGamerules.isEnabled(p, AbyssGamerules.REVERSE_CURSED_TECHNIQUE);
    }
    public static boolean purchase(ServerPlayer p) {
        if (!requirements(p) || purchased(p) || RctPoints.getExp(p) < COST) return false;
        p.getPersistentData().putInt(RctPoints.KEY_EXP, RctPoints.getExp(p) - COST);
        saved(p).putBoolean(PURCHASED, true);
        refreshSelectedName(p);
        return true;
    }
    public static boolean automatic(ServerPlayer p) {
        return GojoProgression.isGojo(p) && purchased(p) && RctProgression.level(p) >= 2
                && AbyssGamerules.isEnabled(p, AbyssGamerules.REVERSE_CURSED_TECHNIQUE)
                && !RctSuppression.blocked(p);
    }
    public static boolean infinityUnlocked(ServerPlayer p) {
        return GojoProgression.isGojo(p) && GojoProgression.hasSixEyes(p)
                && GojoProgression.hasAdvancement(p, "jujutsucraft:skill_infinity");
    }
    public static String infinityName(ServerPlayer p) {
        return purchased(p) && RctProgression.level(p) >= 2
                ? Component.translatable("jujutsu.technique.infinity").getString() : "Manual Infinity";
    }
    private static void refreshSelectedName(ServerPlayer p) {
        var v = p.getCapability(JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY).orElse(null);
        if (v == null || (v.SecondTechnique ? v.PlayerCurseTechnique2 : v.PlayerCurseTechnique) != 2D
                || v.PlayerSelectCurseTechnique != 5D) return;
        String name = infinityName(p);
        if (!name.equals(v.PlayerSelectCurseTechniqueName)) {
            v.PlayerSelectCurseTechniqueName = name;
            v.syncPlayerVariables(p);
        }
    }
    public static void deactivate(ServerPlayer p, boolean exhausted) {
        boolean wasOn = p.getPersistentData().getBoolean("infinity");
        p.getPersistentData().putBoolean("infinity", false);
        p.getPersistentData().remove(MANAGED);
        p.removeEffect(JujutsucraftModMobEffects.INFINITY_EFFECT.get());
        if (exhausted && wasOn) p.displayClientMessage(Component.literal("Manual Infinity: insufficient cursed energy"), true);
    }

    /** Run before JC refreshes the effect; never create or strengthen the native effect ourselves. */
    public static boolean allowRefresh(ServerPlayer p) {
        CompoundTag data = p.getPersistentData();
        if (!GojoProgression.isGojo(p)) {
            if (data.getBoolean(MANAGED)) deactivate(p, false);
            return true;
        }
        if (!data.getBoolean("infinity")) {
            p.removeEffect(JujutsucraftModMobEffects.INFINITY_EFFECT.get());
            data.remove(MANAGED);
            return false;
        }
        data.putBoolean(MANAGED, true);
        if (!infinityUnlocked(p) || !p.isAlive() || p.isSpectator() || VesselGhostState.hidden(p)) {
            deactivate(p, false);
            return false;
        }
        // Preserve native temporary suppression and do not charge while protection is unavailable.
        if (!LogicStartPassiveProcedure.execute(p) || p.hasEffect(JujutsucraftModMobEffects.NEUTRALIZATION.get())) {
            p.removeEffect(JujutsucraftModMobEffects.INFINITY_EFFECT.get());
            return false;
        }
        var v = p.getCapability(JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY).orElse(null);
        if (v == null || !ActiveTickConditionProcedure.execute(p)) {
            deactivate(p, !automatic(p));
            return false;
        }
        if (automatic(p)) return true;
        // Flat CE drain: do not run through the ordinary Six Eyes skill-cost discount.
        long tick = p.server.overworld().getGameTime();
        if (data.contains(LAST_CHARGE, 99) && data.getLong(LAST_CHARGE) == tick) return true;
        double available = Math.min(v.PlayerCursePower, v.PlayerCursePower + v.PlayerCursePowerChange);
        if (!Double.isFinite(available) || available <= MANUAL_CE_PER_TICK) {
            deactivate(p, true);
            return false;
        }
        data.putLong(LAST_CHARGE, tick);
        v.PlayerCursePower -= MANUAL_CE_PER_TICK;
        v.syncPlayerVariables(p);
        return true;
    }

    /** Personal healing without applying the native held-RCT effect or changing attack state. */
    private static void healAutomatically(ServerPlayer p) {
        if (!automatic(p) || !p.isAlive() || p.isCreative() || p.isSpectator()
                || VesselGhostState.hidden(p) || p.getPersistentData().getBoolean("CursedSpirit")
                || p.getHealth() >= p.getMaxHealth() || !ActiveTickConditionProcedure.execute(p)) return;
        // Let the native procedure own manual RCT and external output, with no double healing.
        if (p.hasEffect(JujutsucraftModMobEffects.REVERSE_CURSED_TECHNIQUE.get())
                || RoundDeerBehavior.isAuraRct(p)) return;
        var v = p.getCapability(JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY).orElse(null);
        if (v == null || v.PlayerCursePowerFormer <= 150D) return;

        var fatigueType = JujutsucraftModMobEffects.FATIGUE.get();
        MobEffectInstance fatigue = p.getEffect(fatigueType);
        int fatigueTicks = fatigue == null ? 0 : Math.max(0, fatigue.getDuration());
        // JC uses integer division for each 600-tick fatigue step.
        double fatigueDivisor = 1D + Math.min(fatigueTicks / 600, 10) * 0.4D;
        double cost = AUTO_HEAL_CE_PER_TICK / fatigueDivisor;
        double available = Math.min(v.PlayerCursePower, v.PlayerCursePower + v.PlayerCursePowerChange);
        if (!Double.isFinite(available) || available < cost) return;

        // Level 2 has amplifier 1. The Zone adds 1 + its amplifier, as in JC's RCT key procedure.
        MobEffectInstance zone = p.getEffect(JujutsucraftModMobEffects.ZONE.get());
        int amplifier = 1 + (zone == null ? 0 : 1 + zone.getAmplifier());
        double amount = (12.5D + amplifier * 7.5D) * 0.1D;
        float heal = (float)(p.getMaxHealth() / 160D * amount / fatigueDivisor
                * RctPoints.getEfficiencyMultiplier(p));
        if (!Float.isFinite(heal) || heal <= 0F) return;
        float before = p.getHealth();
        p.heal(heal);
        float restored = p.getHealth() - before;
        if (!Float.isFinite(restored) || restored <= 0F) return;

        // Use the same pending CE accounting as native self-RCT; only pay for actual healing.
        v.PlayerCursePowerChange -= cost;
        float proficiency = RctPoints.getProficiencyDivisor(p);
        int reduction = proficiency > 1F ? Math.round((proficiency - 1F) / proficiency * 20F) : 0;
        int duration = Math.max(0, Math.min(fatigueTicks + 20, 6000) - reduction);
        if (fatigue == null || !fatigue.isInfiniteDuration()) {
            // Replace rather than relying on effect merging, which cannot shorten an existing duration.
            if (fatigue != null) p.removeEffectNoUpdate(fatigueType);
            if (duration > 0) p.addEffect(new MobEffectInstance(fatigueType, duration, 0, false, false));
        }
        RctPoints.addHealing(p, restored);
        if (p.level() instanceof ServerLevel level && level.getRandom().nextDouble() < 1D / fatigueDivisor) {
            level.sendParticles((SimpleParticleType) JujutsucraftModParticleTypes.PARTICLE_CURSE_POWER_WHITE.get(),
                    p.getX(), p.getY() + p.getBbHeight() * 0.5D, p.getZ(), 1,
                    p.getBbWidth() * 0.25D, p.getBbHeight() * 0.25D, p.getBbWidth() * 0.25D, 0.025D);
        }
    }

    @SubscribeEvent
    public static void onTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer p)) return;
        healAutomatically(p);
        // Cleanup if the native refresh dispatcher stops running after technique loss.
        if (p.getPersistentData().getBoolean(MANAGED) && !GojoProgression.isGojo(p)) deactivate(p, false);
        if (p.tickCount % 20 != 0) return;
        int status = (GojoProgression.isGojo(p) ? 1 : 0) | (purchased(p) ? 2 : 0) | (requirements(p) ? 4 : 0);
        CompoundTag data = p.getPersistentData();
        if (!data.contains(LAST_SYNC, 99) || data.getInt(LAST_SYNC) != status) {
            data.putInt(LAST_SYNC, status);
            RctPoints.sync(p);
            if (GojoProgression.isGojo(p)) refreshSelectedName(p);
        }
    }

    @SubscribeEvent
    public static void onClone(PlayerEvent.Clone event) {
        if (!(event.getEntity() instanceof ServerPlayer p)) return;
        CompoundTag old = event.getOriginal().getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
        if (old.getBoolean(PURCHASED)) saved(p).putBoolean(PURCHASED, true);
        p.getPersistentData().remove(LAST_SYNC);
        p.getPersistentData().remove(LAST_CHARGE);
    }
}
