package com.ghosts.abyss.tenshadows;

import com.ghosts.abyss.rct.RctSuppression;
import net.mcreator.jujutsucraft.entity.RoundDeerEntity;
import net.mcreator.jujutsucraft.entity.MergedBeastAgitoEntity;
import net.mcreator.jujutsucraft.init.JujutsucraftModMobEffects;
import net.mcreator.jujutsucraft.init.JujutsucraftModParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.UUID;

/** Shared passive RCT for Round Deer and Merged Beast Agito. */
@Mod.EventBusSubscriber(modid = "abyss", bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class ShikigamiRctBehavior {
    // Effect amplifiers are zero-based (1 = II, 2 = III).
    public static final double AGITO_AURA_RADIUS = 6.0D;
    public static final int AGITO_OWNER_RCT_AMPLIFIER = 1;
    public static final int AGITO_SELF_RCT_AMPLIFIER = 2;
    public static final int AGITO_SELF_HEAL_INTERVAL = 25;
    private static final int EFFECT_TICKS = 5;
    private static final int REFRESH_AT = 2;
    // Preserve the existing marker so RctEventHandler recognizes both auras.
    private static final String AURA_UNTIL = "abyss_round_deer_rct_until";
    private static final String AURA_AMPLIFIER = "abyss_shikigami_rct_amplifier";

    private record Profile(double radius, int ownerAmplifier, int selfAmplifier, int interval) {}
    private static final Profile DEER = new Profile(RoundDeerBehavior.AURA_RADIUS,
            RoundDeerBehavior.OWNER_RCT_AMPLIFIER, RoundDeerBehavior.DEER_RCT_AMPLIFIER,
            RoundDeerBehavior.SELF_HEAL_INTERVAL);
    private static final Profile AGITO = new Profile(AGITO_AURA_RADIUS,
            AGITO_OWNER_RCT_AMPLIFIER, AGITO_SELF_RCT_AMPLIFIER, AGITO_SELF_HEAL_INTERVAL);

    private ShikigamiRctBehavior() {}

    private static Profile profile(Entity entity) {
        if (entity instanceof RoundDeerEntity) return DEER;
        if (entity instanceof MergedBeastAgitoEntity) return AGITO;
        return null;
    }

    public static boolean supports(Entity entity) {
        return profile(entity) != null;
    }

    private static MobEffect rct() {
        return JujutsucraftModMobEffects.REVERSE_CURSED_TECHNIQUE.get();
    }

    private static boolean active(LivingEntity shikigami) {
        return shikigami.isAlive() && !shikigami.isRemoved()
                && !shikigami.getPersistentData().getBoolean("flag_despawn")
                && !shikigami.getPersistentData().getBoolean("Despawn");
    }

    public static void clearManualState(Entity entity) {
        if (!supports(entity) || !(entity.level() instanceof ServerLevel)) return;
        CompoundTag data = entity.getPersistentData();
        data.putBoolean("PRESS_M", false);
        data.putDouble("cnt_reverse_lim", 0D);
        data.putDouble("cnt_reverse", 0D);
    }

    /** Independent of JC AI, ownership, fatigue, and ritual target state. */
    @SubscribeEvent
    public static void onLivingTick(LivingEvent.LivingTickEvent event) {
        LivingEntity shikigami = event.getEntity();
        Profile profile = profile(shikigami);
        if (profile == null || !(shikigami.level() instanceof ServerLevel level) || !active(shikigami)) return;

        clearManualState(shikigami);
        if (RctSuppression.blocked(shikigami)) return;

        // Keep the native RCT effect for HUD/visuals. Actual self-healing is
        // handled here, even if an addon removes or refuses the effect.
        MobEffectInstance effect = shikigami.getEffect(rct());
        if (effect != null && (effect.getAmplifier() != profile.selfAmplifier()
                || effect.isInfiniteDuration() || effect.getDuration() > EFFECT_TICKS)) {
            shikigami.removeEffect(rct());
        }
        refresh(shikigami, profile.selfAmplifier());

        // Same fixed formula as JC's RCT. JC's jjc_heal command uses
        // setHealth directly; doing so here avoids command/AI dependencies.
        if (shikigami.getHealth() < shikigami.getMaxHealth()
                && shikigami.tickCount % profile.interval() == 0) {
            float amount = 12.5F + profile.selfAmplifier() * 7.5F;
            float heal = shikigami.getMaxHealth() / 160F * amount * 0.1F;
            shikigami.setHealth(Math.min(shikigami.getMaxHealth(), shikigami.getHealth() + heal));

            // Preserve JC's normal RCT particles and stun/slowness recovery.
            level.sendParticles(JujutsucraftModParticleTypes.PARTICLE_CURSE_POWER_WHITE.get(),
                    shikigami.getX(), shikigami.getY() + shikigami.getBbHeight() * 0.5D, shikigami.getZ(),
                    1, shikigami.getBbWidth() * 0.25D, shikigami.getBbHeight() * 0.25D,
                    shikigami.getBbWidth() * 0.25D, 0.025D);
            int recovery = Math.round(4F * amount * 0.1F);
            if (!shikigami.hasEffect(JujutsucraftModMobEffects.CURSED_TECHNIQUE.get())) {
                shortenEffect(shikigami, MobEffects.MOVEMENT_SLOWDOWN, recovery);
            }
            shortenEffect(shikigami, JujutsucraftModMobEffects.STUN.get(), recovery);
        }
    }

    private static void shortenEffect(LivingEntity entity, MobEffect type, int ticks) {
        MobEffectInstance effect = entity.getEffect(type);
        if (effect == null || effect.isInfiniteDuration()) return;
        int duration = effect.getDuration();
        int amplifier = effect.getAmplifier();
        if (duration > ticks) duration -= ticks;
        else amplifier--;
        entity.removeEffect(type);
        if (duration > 0 && amplifier >= 0) {
            entity.addEffect(new MobEffectInstance(type, duration, amplifier, false, false));
        }
    }

    /** Called after the normal shikigami AI; do not alter attacks or following. */
    public static void afterNativeAI(Entity entity) {
        if (!(entity instanceof LivingEntity shikigami)
                || !(shikigami.level() instanceof ServerLevel level)) return;
        Profile profile = profile(shikigami);
        if (profile == null) return;
        clearManualState(shikigami);
        if (!active(shikigami) || RctSuppression.blocked(shikigami)
                || !shikigami.getPersistentData().getBoolean("Ambush")) return;
        LivingEntity owner = resolveOwner(level, shikigami);
        if (owner == null || RctSuppression.blocked(owner) || shikigami.distanceToSqr(owner) > profile.radius() * profile.radius()) return;
        supplyOwner(level, owner, profile.ownerAmplifier());
    }

    private static LivingEntity resolveOwner(ServerLevel level, LivingEntity shikigami) {
        CompoundTag data = shikigami.getPersistentData();
        String uuid = data.getString("OWNER_UUID");
        if (uuid.isEmpty()) return null;
        Entity entity;
        try {
            entity = level.getEntity(UUID.fromString(uuid));
        } catch (IllegalArgumentException ignored) {
            return null;
        }
        if (!(entity instanceof LivingEntity owner) || !owner.isAlive() || owner.isRemoved()
                || owner == shikigami || (owner instanceof Player player && player.isSpectator())) return null;
        double friend = data.getDouble("friend_num");
        if (friend == 0D || friend != owner.getPersistentData().getDouble("friend_num")) return null;
        // JC positive RCT damages cursed spirits, so do not harm a friendly
        // owner using an unusual cursed-spirit/technique combination.
        if (owner.getPersistentData().getBoolean("CursedSpirit")) return null;
        return owner;
    }

    private static void supplyOwner(ServerLevel level, LivingEntity owner, int amplifier) {
        CompoundTag data = owner.getPersistentData();
        // Never convert independently activated personal RCT into free RCT.
        // JC also refuses to start manual RCT while an external effect exists.
        if (data.getBoolean("PRESS_M")) return;
        MobEffectInstance existing = owner.getEffect(rct());
        boolean ours = isAuraRct(owner);
        if (!ours && existing != null && (existing.getAmplifier() > amplifier
                || (existing.getAmplifier() == amplifier
                && (existing.isInfiniteDuration() || existing.getDuration() >= EFFECT_TICKS)))) {
            return;
        }
        if (existing == null || existing.getAmplifier() < amplifier
                || (existing.getAmplifier() == amplifier && existing.getDuration() <= REFRESH_AT)) {
            owner.addEffect(new MobEffectInstance(rct(), EFFECT_TICKS, amplifier,
                    false, false, true));
            MobEffectInstance applied = owner.getEffect(rct());
            if (applied != null && applied.getAmplifier() == amplifier
                    && applied.getDuration() == EFFECT_TICKS) {
                data.putLong(AURA_UNTIL, level.getGameTime() + EFFECT_TICKS);
                data.putInt(AURA_AMPLIFIER, amplifier);
            }
        }
    }

    private static void refresh(LivingEntity entity, int amplifier) {
        MobEffectInstance current = entity.getEffect(rct());
        if (current == null || current.getDuration() <= REFRESH_AT) {
            entity.addEffect(new MobEffectInstance(rct(), EFFECT_TICKS, amplifier, false, false, true));
        }
    }

    /** Excludes externally supplied shikigami RCT from player-owned RCT perks. */
    public static boolean isAuraRct(LivingEntity entity) {
        if (!(entity.level() instanceof ServerLevel level)) return false;
        CompoundTag data = entity.getPersistentData();
        MobEffectInstance effect = entity.getEffect(rct());
        int amplifier = data.contains(AURA_AMPLIFIER) ? data.getInt(AURA_AMPLIFIER)
                : RoundDeerBehavior.OWNER_RCT_AMPLIFIER;
        return data.contains(AURA_UNTIL) && data.getLong(AURA_UNTIL) >= level.getGameTime()
                && !data.getBoolean("PRESS_M") && effect != null
                && effect.getAmplifier() == amplifier
                && effect.getDuration() > 0 && effect.getDuration() <= EFFECT_TICKS;
    }
}
