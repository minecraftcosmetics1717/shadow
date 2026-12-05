package com.ghosts.abyss.tenshadows;

import net.mcreator.jujutsucraft.entity.RoundDeerEntity;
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

/** Constant positive energy for Round Deer and its tamed summoner. */
@Mod.EventBusSubscriber(modid = "abyss", bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class RoundDeerBehavior {
    public static final double AURA_RADIUS = 6.0D;
    // Minecraft effect amplifiers are zero-based: 1 = II, 2 = III.
    public static final int OWNER_RCT_AMPLIFIER = 1;
    public static final int DEER_RCT_AMPLIFIER = 2;
    private static final int SELF_HEAL_INTERVAL = 25;
    private static final int EFFECT_TICKS = 5;
    private static final int REFRESH_AT = 2;
    private static final String AURA_UNTIL = "abyss_round_deer_rct_until";
    private static final String REFUND_SNAPSHOT = "abyss_round_deer_refund_snapshot";
    private static final String BASE_CURSE_POWER = "BaseCursePower";

    private RoundDeerBehavior() {}

    private static MobEffect rct() {
        return JujutsucraftModMobEffects.REVERSE_CURSED_TECHNIQUE.get();
    }

    public static boolean isRoundDeer(Entity entity) {
        return entity instanceof RoundDeerEntity;
    }

    private static boolean active(RoundDeerEntity deer) {
        return deer.isAlive() && !deer.isRemoved()
                && !deer.getPersistentData().getBoolean("flag_despawn")
                && !deer.getPersistentData().getBoolean("Despawn");
    }

    /** Independent of JC AI, ownership, fatigue, and ritual target state. */
    @SubscribeEvent
    public static void onLivingTick(LivingEvent.LivingTickEvent event) {
        if (!(event.getEntity() instanceof RoundDeerEntity deer)
                || !(deer.level() instanceof ServerLevel level) || !active(deer)) return;

        CompoundTag data = deer.getPersistentData();
        data.putBoolean("PRESS_M", false);
        data.putDouble("cnt_reverse_lim", 0D);
        data.putDouble("cnt_reverse", 0D);

        // Keep the native RCT effect for HUD/visuals. Actual self-healing is
        // handled here, even if an addon removes or refuses the effect.
        MobEffectInstance effect = deer.getEffect(rct());
        if (effect != null && (effect.getAmplifier() != DEER_RCT_AMPLIFIER
                || effect.isInfiniteDuration() || effect.getDuration() > EFFECT_TICKS)) {
            deer.removeEffect(rct());
        }
        refresh(deer, DEER_RCT_AMPLIFIER);

        // Same fixed formula as JC's RCT III. JC's jjc_heal command uses
        // setHealth directly; doing so here avoids command/AI dependencies.
        if (deer.getHealth() < deer.getMaxHealth()
                && deer.tickCount % SELF_HEAL_INTERVAL == 0) {
            float amount = 12.5F + DEER_RCT_AMPLIFIER * 7.5F;
            float heal = deer.getMaxHealth() / 160F * amount * 0.1F;
            deer.setHealth(Math.min(deer.getMaxHealth(), deer.getHealth() + heal));

            // Preserve JC's normal RCT particles and stun/slowness recovery.
            level.sendParticles(JujutsucraftModParticleTypes.PARTICLE_CURSE_POWER_WHITE.get(),
                    deer.getX(), deer.getY() + deer.getBbHeight() * 0.5D, deer.getZ(),
                    1, deer.getBbWidth() * 0.25D, deer.getBbHeight() * 0.25D,
                    deer.getBbWidth() * 0.25D, 0.025D);
            int recovery = Math.round(4F * amount * 0.1F);
            if (!deer.hasEffect(JujutsucraftModMobEffects.CURSED_TECHNIQUE.get())) {
                shortenEffect(deer, MobEffects.MOVEMENT_SLOWDOWN, recovery);
            }
            shortenEffect(deer, JujutsucraftModMobEffects.STUN.get(), recovery);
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

    /** Before JC's normal AI tick: protect its refundable CE and manual RCT state. */
    public static void beforeNativeAI(Entity entity) {
        if (!(entity instanceof RoundDeerEntity deer) || !(deer.level() instanceof ServerLevel)) return;
        CompoundTag data = deer.getPersistentData();
        // JC's final AI block deducts 1 BaseCursePower whenever RCT is present.
        // Save only that field so the original AI, following, ritual and recall
        // behavior remain intact. An absent BaseCursePower must stay absent.
        CompoundTag snapshot = new CompoundTag();
        if (data.contains(BASE_CURSE_POWER)) {
            snapshot.put(BASE_CURSE_POWER, data.get(BASE_CURSE_POWER).copy());
        }
        data.put(REFUND_SNAPSHOT, snapshot);
        data.putBoolean("PRESS_M", false);
        data.putDouble("cnt_reverse_lim", 0D);
        data.putDouble("cnt_reverse", 0D);
    }

    /** After native AI: undo only its RCT refund deduction, then supply the aura. */
    public static void afterNativeAI(Entity entity) {
        if (!(entity instanceof RoundDeerEntity deer) || !(deer.level() instanceof ServerLevel level)) return;
        CompoundTag data = deer.getPersistentData();
        if (data.contains(REFUND_SNAPSHOT)) {
            CompoundTag snapshot = data.getCompound(REFUND_SNAPSHOT);
            if (snapshot.contains(BASE_CURSE_POWER)) {
                data.put(BASE_CURSE_POWER, snapshot.get(BASE_CURSE_POWER).copy());
            } else {
                data.remove(BASE_CURSE_POWER);
            }
            data.remove(REFUND_SNAPSHOT);
        }
        data.putBoolean("PRESS_M", false);
        if (!active(deer) || !data.getBoolean("Ambush")) return;
        LivingEntity owner = resolveOwner(level, deer);
        if (owner == null || deer.distanceToSqr(owner) > AURA_RADIUS * AURA_RADIUS) return;
        supplyOwner(level, owner);
    }

    private static LivingEntity resolveOwner(ServerLevel level, RoundDeerEntity deer) {
        CompoundTag data = deer.getPersistentData();
        String uuid = data.getString("OWNER_UUID");
        if (uuid.isEmpty()) return null;
        Entity entity;
        try {
            entity = level.getEntity(UUID.fromString(uuid));
        } catch (IllegalArgumentException ignored) {
            return null;
        }
        if (!(entity instanceof LivingEntity owner) || !owner.isAlive() || owner.isRemoved()
                || owner == deer || (owner instanceof Player player && player.isSpectator())) return null;
        double friend = data.getDouble("friend_num");
        if (friend == 0D || friend != owner.getPersistentData().getDouble("friend_num")) return null;
        // JC positive RCT damages cursed spirits, so do not harm a friendly
        // owner using an unusual cursed-spirit/technique combination.
        if (owner.getPersistentData().getBoolean("CursedSpirit")) return null;
        return owner;
    }

    private static void supplyOwner(ServerLevel level, LivingEntity owner) {
        CompoundTag data = owner.getPersistentData();
        // Never convert independently activated personal RCT into free RCT.
        // JC also refuses to start manual RCT while an external effect exists.
        if (data.getBoolean("PRESS_M")) return;
        MobEffectInstance existing = owner.getEffect(rct());
        boolean ours = isAuraRct(owner);
        if (!ours && existing != null && (existing.getAmplifier() > OWNER_RCT_AMPLIFIER
                || (existing.getAmplifier() == OWNER_RCT_AMPLIFIER
                && (existing.isInfiniteDuration() || existing.getDuration() >= EFFECT_TICKS)))) {
            return;
        }
        if (existing == null || existing.getAmplifier() < OWNER_RCT_AMPLIFIER
                || (existing.getAmplifier() == OWNER_RCT_AMPLIFIER && existing.getDuration() <= REFRESH_AT)) {
            owner.addEffect(new MobEffectInstance(rct(), EFFECT_TICKS, OWNER_RCT_AMPLIFIER,
                    false, false, true));
            MobEffectInstance applied = owner.getEffect(rct());
            if (applied != null && applied.getAmplifier() == OWNER_RCT_AMPLIFIER
                    && applied.getDuration() == EFFECT_TICKS) {
                data.putLong(AURA_UNTIL, level.getGameTime() + EFFECT_TICKS);
            }
        }
    }

    private static void refresh(LivingEntity entity, int amplifier) {
        MobEffectInstance current = entity.getEffect(rct());
        if (current == null || current.getDuration() <= REFRESH_AT) {
            entity.addEffect(new MobEffectInstance(rct(), EFFECT_TICKS, amplifier, false, false, true));
        }
    }

    /** Excludes the deer's externally supplied RCT from player-owned RCT perks. */
    public static boolean isAuraRct(LivingEntity entity) {
        if (!(entity.level() instanceof ServerLevel level)) return false;
        CompoundTag data = entity.getPersistentData();
        MobEffectInstance effect = entity.getEffect(rct());
        return data.contains(AURA_UNTIL) && data.getLong(AURA_UNTIL) >= level.getGameTime()
                && !data.getBoolean("PRESS_M") && effect != null
                && effect.getAmplifier() == OWNER_RCT_AMPLIFIER
                && effect.getDuration() > 0 && effect.getDuration() <= EFFECT_TICKS;
    }
}
