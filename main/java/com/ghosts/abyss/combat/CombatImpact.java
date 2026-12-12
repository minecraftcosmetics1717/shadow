package com.ghosts.abyss.combat;

import net.mcreator.jujutsucraft.init.JujutsucraftModMobEffects;
import net.mcreator.jujutsucraft.network.JujutsucraftModVariables;
import net.mcreator.jujutsucraft.procedures.DamageFixProcedure;
import net.mcreator.jujutsucraft.procedures.ChangeDamage1Procedure;
import net.mcreator.jujutsucraft.procedures.ChangeDamage2Procedure;
import net.mcreator.jujutsucraft.procedures.LogicAttackProcedure;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.entity.living.MobEffectEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Server-owned impact. One resolution per animation, with a unique target list. */
@Mod.EventBusSubscriber(modid = "abyss", bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class CombatImpact {
    private static final double BASE_DAMAGE = 9.0D;
    private static final ResourceKey<DamageType> CURSE = ResourceKey.create(Registries.DAMAGE_TYPE,
            new ResourceLocation("jujutsucraft", "damage_curse"));
    private static final ThreadLocal<LivingEntity> IMPACT_TARGET = new ThreadLocal<>();
    private record HandContext(ServerPlayer attacker, boolean offHand) {}
    private static final ThreadLocal<HandContext> ATTACK_HAND = new ThreadLocal<>();

    /** Only during the synchronous Abyss hit, JC's main-hand reads see the attacking hand.
     * No inventory swapping or permanent equipment changes. Null means normal getter. */
    public static ItemStack offHandOverride(LivingEntity entity) {
        HandContext context = ATTACK_HAND.get();
        return context != null && context.offHand() && context.attacker() == entity
                ? context.attacker().getOffhandItem() : null;
    }
    private static final String[] TEMP_KEYS = {"Damage", "attack", "knockback", "cnt6", "skill",
            "ignore", "PASSIVE_POWERFIX", "effect"};
    private CombatImpact() {}

    static void resolve(ServerPlayer player, int type, int index, boolean offHand) {
        if (!CombatProfiles.eligible(player) || CombatManager.phase(player) != CombatManager.Phase.ATTACKING) return;
        for (LivingEntity target : CombatHitboxes.findTargets(player, type, index)) {
            // A parry during target.hurt() changes the attacker to STAGGERED.
            // Never continue applying the canceled swing to remaining targets.
            if (!CombatProfiles.eligible(player) || CombatManager.phase(player) != CombatManager.Phase.ATTACKING) break;
            if (target.isAlive()) resolveTarget(player, target, offHand);
        }
    }

    private static void resolveTarget(ServerPlayer player, LivingEntity target, boolean offHand) {
        var holder = player.level().registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolder(CURSE);
        if (holder.isEmpty()) return;
        CompoundTag data = player.getPersistentData();
        CompoundTag before = new CompoundTag();
        for (String key : TEMP_KEYS) {
            Tag value = data.get(key);
            if (value != null) before.put(key, value.copy());
        }
        LivingEntity priorTarget = IMPACT_TARGET.get();
        HandContext priorHand = ATTACK_HAND.get();
        ATTACK_HAND.set(new HandContext(player, offHand));
        try {
            data.putBoolean("attack", true);
            data.putDouble("Damage", BASE_DAMAGE);
            data.putDouble("knockback", 0.25D);
            data.putDouble("cnt6", 0D);
            data.putDouble("effect", 0D);
            data.putBoolean("ignore", false);
            double skill = player.getCapability(JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY)
                    .map(v -> (v.SecondTechnique ? v.PlayerCurseTechnique2 : v.PlayerCurseTechnique) * 100D)
                    .orElse(0D);
            data.putDouble("skill", skill);
            if (!LogicAttackProcedure.execute(player.level(), player, target)) return;
            DamageFixProcedure.execute(player);
            double damage = data.getDouble("Damage")
                    * ChangeDamage1Procedure.execute(player.level(), player, target)
                    * ChangeDamage2Procedure.execute();
            if (!Double.isFinite(damage) || damage <= 0D) return;
            IMPACT_TARGET.set(target);
            target.hurt(new DamageSource(holder.get(), player), (float)Math.min(damage, Float.MAX_VALUE));
        } finally {
            if (priorHand == null) ATTACK_HAND.remove(); else ATTACK_HAND.set(priorHand);
            if (priorTarget == null) IMPACT_TARGET.remove(); else IMPACT_TARGET.set(priorTarget);
            for (String key : TEMP_KEYS) {
                Tag value = before.get(key);
                if (value == null) data.remove(key); else data.put(key, value);
            }
        }
    }

    /** Do not erase existing effects. Only reject new native cooldown/stun applications
     * to the victim during this particular Abyss impact. Other attacks are untouched. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void preventNativeHitLock(MobEffectEvent.Applicable event) {
        if (event.getEntity() != IMPACT_TARGET.get()) return;
        var instance = event.getEffectInstance();
        if (instance == null) return;
        var effect = instance.getEffect();
        if (effect == JujutsucraftModMobEffects.COOLDOWN_TIME.get()
                || effect == JujutsucraftModMobEffects.COOLDOWN_TIME_COMBAT.get()
                || effect == JujutsucraftModMobEffects.STUN.get()) {
            event.setResult(Event.Result.DENY);
        }
    }
}
