package com.ghosts.abyss.angel;

import com.ghosts.abyss.effect.ModEffects;
import com.ghosts.abyss.domain.surehit.AngelDomainSureHit;
import com.ghosts.abyss.gojo.ControlledBlueManager;
import com.ghosts.abyss.gojo.ControlledRedManager;
import com.ghosts.abyss.gojo.GojoFlightHandler;
import com.ghosts.abyss.mahito.MahitoForms;
import com.ghosts.abyss.rct.CursedToolNullification;
import com.ghosts.abyss.rct.RctSuppression;
import com.ghosts.abyss.tenshadows.CursedToolRecall;
import net.mcreator.jujutsucraft.init.JujutsucraftModMobEffects;
import net.mcreator.jujutsucraft.network.JujutsucraftModVariables;
import net.mcreator.jujutsucraft.procedures.EffectConfirm4Procedure;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.entity.living.MobEffectEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashSet;
import java.util.Set;
import java.util.WeakHashMap;

/** Shared cleanup; only a live Jacob's Ladder supplies temporary skill cooldowns. */
@Mod.EventBusSubscriber(modid = "abyss", bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class TechniqueExtinguishment {
    private static final TagKey<EntityType<?>> RANGED = TagKey.create(Registries.ENTITY_TYPE,
            new ResourceLocation("forge", "ranged_ammo"));
    // Server-thread only. No persistent cooldowns, no new mob effect, no offline state.
    private static final WeakHashMap<LivingEntity, Set<JacobsLadderPillarEntity>> SOURCES = new WeakHashMap<>();
    private static final ThreadLocal<LivingEntity> NATIVE_CONFIRM = new ThreadLocal<>();
    private TechniqueExtinguishment() {}

    public static boolean blocked(Entity entity) {
        return pillarBlocked(entity) || (entity instanceof LivingEntity living && AngelDomainSureHit.active(living));
    }

    private static boolean pillarBlocked(Entity entity) {
        if (!(entity instanceof LivingEntity living) || living.level().isClientSide() || !living.isAlive()) return false;
        Set<JacobsLadderPillarEntity> sources = SOURCES.get(living);
        if (sources == null) return false;
        sources.removeIf(p -> !p.extinguishes(living));
        if (sources.isEmpty()) { SOURCES.remove(living); return false; }
        return true;
    }

    public static boolean suppressesSkill(int skill) {
        return skill >= 100 && skill % 100 > 2 && skill % 100 != 21;
    }
    /** Ordinary Ladder blocks expansion; Angel's domain sure-hit does not. */
    public static boolean suppressesSkillFor(Entity entity, int skill) {
        return suppressesSkill(skill) && (skill % 100 != 20 || pillarBlocked(entity));
    }
    private static boolean allowsDomainCharge(Entity entity) {
        return entity instanceof LivingEntity living && AngelDomainSureHit.active(living) && !pillarBlocked(entity)
                && (int)Math.round(entity.getPersistentData().getDouble("skill")) % 100 == 20;
    }
    public static boolean isOrdinaryCast(Entity entity) {
        int skill = (int)Math.round(entity.getPersistentData().getDouble("skill"));
        return (skill >= -100 && skill < 0) || (skill >= 100 && !suppressesSkill(skill));
    }
    public static boolean blocksSelection(Player player) {
        if (!blocked(player)) return false;
        var vars = player.getCapability(JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY).orElse(null);
        if (vars == null) return true;
        double ct = vars.SecondTechnique ? vars.PlayerCurseTechnique2 : vars.PlayerCurseTechnique;
        int slot = (int)Math.round(vars.PlayerSelectCurseTechnique);
        if (slot == 21 || ct == -1D || (slot == 20 && !pillarBlocked(player))) return false;
        return slot < 0 || slot > 2 || !vars.PhysicalAttack;
    }

    /** Use native confirmation, but do not create a lingering Unstable timer for Ladder.
     * Existing Unstable (domain burnout, other attacks) is never removed or shortened. */
    public static void nativeConfirmation(Entity target, Runnable confirmation) {
        LivingEntity previous = NATIVE_CONFIRM.get();
        boolean preserveDamage = isOrdinaryCast(target) || allowsDomainCharge(target) || (target instanceof LivingEntity l
                && l.hasEffect(JujutsucraftModMobEffects.DOMAIN_EXPANSION.get())
                && ((int)Math.round(target.getPersistentData().getDouble("skill"))) % 100 == 20);
        double oldDamage = target.getPersistentData().getDouble("Damage");
        if (target instanceof LivingEntity l) NATIVE_CONFIRM.set(l);
        try { confirmation.run(); }
        finally {
            if (previous == null) NATIVE_CONFIRM.remove(); else NATIVE_CONFIRM.set(previous);
            if (preserveDamage) target.getPersistentData().putDouble("Damage", oldDamage);
        }
    }

    /** One contact per tick. New entrants get immediate cancellation before the next damage pulse. */
    public static void contact(JacobsLadderPillarEntity pillar, Entity entity) {
        if (!(entity instanceof LivingEntity target) || target.level().isClientSide() || !target.isAlive()) return;
        if (CursedToolNullification.tryRemoveOrb(target)) return;
        if (target.getType().is(RANGED)) return;
        boolean already = blocked(target);
        SOURCES.computeIfAbsent(target, ignored -> new HashSet<>()).add(pillar);
        if (!already) {
            nativeConfirmation(target, () -> EffectConfirm4Procedure.execute(target));
            cleanup(target, true);
        }
        enforce(target);
    }

    /** The domain dispatcher owns the exposure lifetime; no persistent timer. */
    public static void domainContact(LivingEntity target, boolean previouslyBlocked) {
        if (!previouslyBlocked) {
            nativeConfirmation(target, () -> EffectConfirm4Procedure.execute(target));
            cleanup(target, true);
        }
        enforce(target);
    }

    /** Called by the existing cursed-tool hook and by Ladder on first contact.
     * Does not apply a cooldown or RCT timer by itself. */
    public static void cleanup(LivingEntity target, boolean recall) {
        target.removeEffect(ModEffects.FLIGHT.get());
        if (target instanceof ServerPlayer player) {
            var data = player.getPersistentData();
            if (data.hasUUID("abyss_blue_entity_id")) ControlledBlueManager.cleanup(player);
            if (data.hasUUID("abyss_red_entity_id") || data.getBoolean("abyss_red_active")) ControlledRedManager.cleanup(player);
            if (data.getInt("abyss_gojo_flight_mode") != 0 || data.getBoolean("abyss_gojo_owned_gravity")
                    || data.getBoolean("abyss_gojo_owned_levitation")) GojoFlightHandler.setMode(player, GojoFlightHandler.OFF);
            if (MahitoForms.trueForm(player)) MahitoForms.toggle(player, MahitoForms.TRUE_FORM);
            if (MahitoForms.diminution(player)) MahitoForms.toggle(player, MahitoForms.DIMINUTION);
            if (MahitoForms.blades(player)) MahitoForms.toggle(player, MahitoForms.BLADES);
            if (recall) CursedToolRecall.recall(player);
        }
        // Native poison (amplifier 0) is not Flowing Red Scale.
        var scale = target.getEffect(JujutsucraftModMobEffects.DEATH_PAINTING_BLOOD.get());
        if (scale != null && scale.getAmplifier() > 0) target.removeEffect(scale.getEffect());
        interruptCast(target, true);
    }

    private static void enforce(LivingEntity target) {
        // Native effects are removed on entry and at the normal damage pulses;
        // prevent reactivation in between, including custom flight and toggles.
        cleanup(target, false);
        RctSuppression.stop(target);
    }

    public static void interruptCast(LivingEntity target, boolean clearEffect) {
        var data = target.getPersistentData();
        int skill = (int)Math.round(data.getDouble("skill"));
        if (skill == 0 || isOrdinaryCast(target) || allowsDomainCharge(target)) return;
        if (skill >= 100 && skill % 100 == 20
                && target.hasEffect(JujutsucraftModMobEffects.DOMAIN_EXPANSION.get())) return;
        data.putDouble("skill", 0D);
        data.putBoolean("PRESS_Z", false);
        if (clearEffect) target.removeEffect(JujutsucraftModMobEffects.CURSED_TECHNIQUE.get());
    }

    private static boolean isTechniqueEffect(MobEffectInstance instance) {
        MobEffect effect = instance.getEffect();
        return effect == ModEffects.FLIGHT.get()
                || effect == JujutsucraftModMobEffects.INFINITY_EFFECT.get()
                || effect == JujutsucraftModMobEffects.COMEDIAN.get()
                || effect == JujutsucraftModMobEffects.STAR_RAGE.get()
                || effect == JujutsucraftModMobEffects.MYTHICAL_BEAST_AMBER_EFFECT.get()
                || effect == JujutsucraftModMobEffects.INSTANT_SPIRIT_BODYOF_DISTORTED_KILLING_EFFECT.get()
                || effect == JujutsucraftModMobEffects.INSECT_ARMOR_TECHNIQUE.get()
                || (effect == JujutsucraftModMobEffects.DEATH_PAINTING_BLOOD.get() && instance.getAmplifier() > 0);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onLivingTick(LivingEvent.LivingTickEvent event) {
        LivingEntity target = event.getEntity();
        if (blocked(target)) enforce(target);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onApplicable(MobEffectEvent.Applicable event) {
        LivingEntity target = event.getEntity();
        if (target.level().isClientSide()) return;
        if (NATIVE_CONFIRM.get() == target && event.getEffectInstance().getEffect() == JujutsucraftModMobEffects.UNSTABLE.get()) {
            event.setResult(Event.Result.DENY);
            return;
        }
        if (blocked(target) && isTechniqueEffect(event.getEffectInstance())) event.setResult(Event.Result.DENY);
    }
}
