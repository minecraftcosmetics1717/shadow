package com.ghosts.abyss.vessel;

import com.ghosts.abyss.soul.SoulDamage;
import net.mcreator.jujutsucraft.init.JujutsucraftModMobEffects;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/** Capture accepted native hits, then apply their separate soul component outside the damage event. */
@Mod.EventBusSubscriber(modid = "abyss", bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class YujiSoulHits {
    private static final String CUT_TARGETS = "abyss_yuji_soul_cut_targets";
    private static final String DOMAIN_TARGETS = "abyss_yuji_domain_soul_targets";
    private static final float CUT_MULTIPLIER = 0.25F;
    private static final float DOMAIN_MULTIPLIER = 0.10F;
    private static final long DOMAIN_INTERVAL_TICKS = 20L;
    private static final ResourceKey<DamageType> COMBAT = ResourceKey.create(
            Registries.DAMAGE_TYPE, new ResourceLocation("jujutsucraft", "damage_combat"));
    private static final ResourceKey<DamageType> CURSE = ResourceKey.create(
            Registries.DAMAGE_TYPE, new ResourceLocation("jujutsucraft", "damage_curse"));

    private static final ThreadLocal<Scope> ACTIVE = new ThreadLocal<>();
    private record Scope(LivingEntity caster, boolean domain, Map<UUID, LivingEntity> hits) {}

    private YujiSoulHits() {}

    public static void resetCut(LivingEntity caster) {
        caster.getPersistentData().remove(CUT_TARGETS);
    }

    public static void runCut(LivingEntity caster, Runnable nativeAttack) {
        run(caster, false, nativeAttack);
    }

    public static void runDomain(LivingEntity caster, Runnable nativeAttack) {
        run(caster, true, nativeAttack);
    }

    private static void run(LivingEntity caster, boolean domain, Runnable nativeAttack) {
        if (caster.level().isClientSide()) {
            nativeAttack.run();
            return;
        }
        Scope previous = ACTIVE.get();
        Scope scope = new Scope(caster, domain, new LinkedHashMap<>());
        ACTIVE.set(scope);
        try {
            nativeAttack.run();
        } finally {
            // The subsequent soul damage events must not be captured as native hits.
            if (previous == null) ACTIVE.remove(); else ACTIVE.set(previous);
        }
        flush(scope);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onNativeDamage(LivingDamageEvent event) {
        if (!event.isCanceled()) record(event.getSource(), event.getEntity(), event.getAmount());
    }

    /** Called only by Mahito's defense when it absorbs the entire native hit. */
    public static void recordAbsorbed(LivingHurtEvent event) {
        if (!event.isCanceled()) record(event.getSource(), event.getEntity(), event.getAmount());
    }

    private static boolean eligible(Scope scope, LivingEntity target) {
        LivingEntity caster = scope.caster();
        if (caster == target || !caster.isAlive() || !target.isAlive()
                || caster.level() != target.level() || VesselGhostState.hidden(caster)
                || VesselGhostState.hidden(target)
                || caster.hasEffect(JujutsucraftModMobEffects.DOMAIN_AMPLIFICATION.get())) return false;
        if (target instanceof Player p && (p.isCreative() || p.isSpectator())) return false;
        if (target.hasEffect(JujutsucraftModMobEffects.INFINITY_EFFECT.get())
                && (!scope.domain() || !target.hasEffect(JujutsucraftModMobEffects.NEUTRALIZATION.get()))) return false;
        // Preserve Soul-Cutting Dismantle's existing six-block contact restriction.
        return scope.domain() || caster.distanceToSqr(target) <= 36D;
    }

    private static void record(DamageSource source, LivingEntity target, float amount) {
        Scope scope = ACTIVE.get();
        if (scope == null || !Float.isFinite(amount) || amount <= 0F
                || source.getEntity() != scope.caster()
                || (!source.is(COMBAT) && !source.is(CURSE))
                || !eligible(scope, target)) return;
        scope.hits().putIfAbsent(target.getUUID(), target);
    }

    private static void flush(Scope scope) {
        LivingEntity caster = scope.caster();
        if (!caster.isAlive()) return;
        CompoundTag data = caster.getPersistentData();
        String storage = scope.domain() ? DOMAIN_TARGETS : CUT_TARGETS;
        CompoundTag hits = data.getCompound(storage);
        long now = caster.level().getGameTime();
        if (scope.domain()) {
            // The native domain procedure can run on several adjacent ticks. Bound
            // the extra component independently, and remove expired target entries.
            for (String key : new ArrayList<>(hits.getAllKeys())) {
                long last = hits.getLong(key);
                if (now < last || now - last >= DOMAIN_INTERVAL_TICKS) hits.remove(key);
            }
        }
        for (LivingEntity target : scope.hits().values()) {
            String key = target.getStringUUID();
            if (hits.contains(key) || !eligible(scope, target)) continue;
            float multiplier = scope.domain() ? DOMAIN_MULTIPLIER : CUT_MULTIPLIER;
            if (SoulDamage.applyBonus(caster, target, multiplier)) {
                if (scope.domain()) hits.putLong(key, now); else hits.putBoolean(key, true);
            }
        }
        if (hits.isEmpty()) data.remove(storage); else data.put(storage, hits);
    }
}
