package com.ghosts.abyss.adrenaline;

import com.ghosts.abyss.technique.TechniqueCooldownManager;
import com.ghosts.abyss.vessel.VesselAwakening;
import com.ghosts.abyss.vessel.VesselPossession;
import net.mcreator.jujutsucraft.init.JujutsucraftModMobEffects;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.item.Items;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Server-authoritative physical recovery. No purchase, CE cost or grade requirement. */
@Mod.EventBusSubscriber(modid = "abyss", bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class Adrenaline {
    public static final int EXTRA_TICKS = 4; // normal 1 + extra 4 = 5x
    public static final float INCOMING_DAMAGE_MULTIPLIER = 2.0F;
    private static final long HOLD_TIMEOUT = 30L;
    private static final Map<UUID, Long> HOLDING = new HashMap<>();
    private static final TagKey<DamageType> CURSE = TagKey.create(
            Registries.DAMAGE_TYPE, new ResourceLocation("forge", "curse"));
    private static final TagKey<DamageType> COMBAT = TagKey.create(
            Registries.DAMAGE_TYPE, new ResourceLocation("forge", "combat"));

    private Adrenaline() {}

    private static long now(ServerPlayer player) {
        return player.serverLevel().getServer().overworld().getGameTime();
    }

    private static boolean eligible(ServerPlayer player) {
        return player.isAlive() && !player.isSpectator()
                && !VesselPossession.isActive(player)
                && !VesselAwakening.isAwakening(player);
    }

    public static void setHolding(ServerPlayer player, boolean holding) {
        if (!holding || !eligible(player)) {
            clear(player);
            return;
        }
        HOLDING.put(player.getUUID(), now(player) + HOLD_TIMEOUT);
    }

    private static boolean holding(ServerPlayer player) {
        Long expiry = HOLDING.get(player.getUUID());
        return expiry != null && expiry > now(player) && eligible(player);
    }

    private static boolean hasPhysicalCooldown(ServerPlayer player) {
        var shared = player.getEffect(JujutsucraftModMobEffects.COOLDOWN_TIME_COMBAT.get());
        if (shared != null && shared.getDuration() > 0) return true;
        for (int id : TechniqueCooldownManager.getManagedSkillIds()) {
            if (TechniqueCooldownManager.usesCombatCooldown(id)
                    && TechniqueCooldownManager.getRemainingTicks(player, id) > 0) return true;
        }
        return false;
    }

    /** No vulnerability when merely holding the key without a recovering attack. */
    public static boolean isAccelerating(ServerPlayer player) {
        return holding(player) && hasPhysicalCooldown(player);
    }

    private static void clear(ServerPlayer player) {
        HOLDING.remove(player.getUUID());
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)) return;
        if (!holding(player)) {
            if (HOLDING.containsKey(player.getUUID())) clear(player);
            return;
        }
        if (!hasPhysicalCooldown(player)) return;

        TechniqueCooldownManager.acceleratePhysicalCooldowns(player, EXTRA_TICKS);
        accelerateSharedCooldown(player);
    }

    private static void accelerateSharedCooldown(ServerPlayer player) {
        var type = JujutsucraftModMobEffects.COOLDOWN_TIME_COMBAT.get();
        MobEffectInstance current = player.getEffect(type);
        if (current == null || current.getDuration() <= 0) return;
        int remaining = Math.max(0, current.getDuration() - EXTRA_TICKS);
        if (remaining == 0) {
            player.removeEffect(type);
            player.getCooldowns().removeCooldown(Items.CLOCK);
            return;
        }
        // Force the existing effect to its shorter duration instead of applying
        // a fresh JC cooldown through Abyss's normal cooldown-capture hook.
        player.forceAddEffect(new MobEffectInstance(type, remaining,
                current.getAmplifier(), current.isAmbient(), current.isVisible(), current.showIcon()), null);
        // JC's combat cooldown procedure also maintains a CLOCK item timer.
        player.getCooldowns().addCooldown(Items.CLOCK, remaining);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onDamage(LivingDamageEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !isAccelerating(player)) return;
        var source = event.getSource();
        if (source.getEntity() == player) return;
        // Includes attributed physical/projectile attacks, JC curse/combat
        // sources and anonymous vanilla magic used by custom Abyss beams.
        // Does not multiply direct health costs, fall damage, or starvation.
        if (source.getEntity() == null && source.getDirectEntity() == null
                && !source.is(CURSE) && !source.is(COMBAT) && !source.is(DamageTypes.MAGIC)) return;
        if (event.getAmount() > 0.0F) {
            event.setAmount(event.getAmount() * INCOMING_DAMAGE_MULTIPLIER);
        }
    }

    @SubscribeEvent
    public static void onMelee(AttackEntityEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && isAccelerating(player)) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) clear(player);
    }
    @SubscribeEvent
    public static void onClone(PlayerEvent.Clone event) {
        HOLDING.remove(event.getEntity().getUUID());
    }
    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) clear(player);
    }
    @SubscribeEvent
    public static void onDimensionChange(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) clear(player);
    }
}
