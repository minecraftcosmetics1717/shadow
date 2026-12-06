package com.ghosts.abyss.rct;

import com.ghosts.abyss.effect.ModEffects;
import net.mcreator.jujutsucraft.init.JujutsucraftModMobEffects;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.living.MobEffectEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = "abyss", bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class RctSuppression {
    public static final int DURATION_TICKS = 160;
    private RctSuppression() {}

    public static boolean blocked(Entity entity) {
        return entity instanceof LivingEntity living
                && living.hasEffect(ModEffects.RCT_SUPPRESSED.get());
    }

    public static void apply(LivingEntity target) {
        if (target.level().isClientSide || !target.isAlive()) return;
        // Identical amplifier refreshes duration; never add durations together.
        MobEffectInstance previous = target.getEffect(ModEffects.RCT_SUPPRESSED.get());
        if (previous != null && (previous.getAmplifier() != 0
                || previous.isInfiniteDuration() || previous.getDuration() > DURATION_TICKS)) {
            target.removeEffect(ModEffects.RCT_SUPPRESSED.get());
        }
        target.addEffect(new MobEffectInstance(ModEffects.RCT_SUPPRESSED.get(),
                DURATION_TICKS, 0, false, false, true));
        stop(target);
    }

    public static void stop(LivingEntity target) {
        target.removeEffect(JujutsucraftModMobEffects.REVERSE_CURSED_TECHNIQUE.get());
        target.getPersistentData().putBoolean("PRESS_M", false);
        target.getPersistentData().putDouble("cnt_reverse", 0D);
        // Do not erase fatigue or unrelated technique cooldowns.
        if (target instanceof ServerPlayer player) {
            RctEventHandler.setHoldingRctOutput(player, false);
            RctBurnout.setHolding(player, false);
        }
    }

    /** Reject incoming RCT, including external output, before it can heal. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onApplicable(MobEffectEvent.Applicable event) {
        if (blocked(event.getEntity()) && event.getEffectInstance().getEffect()
                == JujutsucraftModMobEffects.REVERSE_CURSED_TECHNIQUE.get()) {
            event.setResult(Event.Result.DENY);
        }
    }

    /** Also remove effects restored by load/commands or other unusual paths. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onTick(LivingEvent.LivingTickEvent event) {
        LivingEntity target = event.getEntity();
        if (!target.level().isClientSide && blocked(target)) stop(target);
    }
}
