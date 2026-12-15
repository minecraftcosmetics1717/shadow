package com.ghosts.abyss.combat;

import com.ghosts.abyss.combat.chain.ChainController;
import com.ghosts.abyss.rct.CursedToolNullification;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.mcreator.jujutsucraft.init.JujutsucraftModMobEffects;
import net.mcreator.jujutsucraft.network.JujutsucraftModVariables;
import net.mcreator.jujutsucraft.procedures.DamageFixProcedure;
import net.mcreator.jujutsucraft.procedures.ChangeDamage1Procedure;
import net.mcreator.jujutsucraft.procedures.ChangeDamage2Procedure;
import net.mcreator.jujutsucraft.procedures.LogicAttackProcedure;
import net.mcreator.jujutsucraft.procedures.SetAttributeMainhandProcedure;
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
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraftforge.event.entity.living.MobEffectEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Server-owned impact. One resolution per animation, with a unique target list. */
@Mod.EventBusSubscriber(modid = "abyss", bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class CombatImpact {
    private static final double BASE_DAMAGE = 9.0D;
    // Modest explicit sharpened profile bonus. JC/JV's normal damage hooks still run.
    public static final double SHARPENED_CLOUD_DAMAGE_MULTIPLIER = 1.15D;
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
    /** Identify the exact synchronous damage event belonging to an Abyss swing. */
    public static boolean isResolvingHit(ServerPlayer attacker, LivingEntity target) {
        HandContext context = ATTACK_HAND.get();
        return context != null && context.attacker() == attacker && IMPACT_TARGET.get() == target;
    }
    private static final String[] TEMP_KEYS = {"Damage", "attack", "knockback", "cnt6", "skill",
            "ignore", "PASSIVE_POWERFIX", "effect"};
    private static final String[] CHAIN_TEMP_KEYS = {"onlyLiving", "onlyRanged", "DomainAttack",
            "target_type", "betrayal", "NameRanged", "NameRanged_ranged", "effectConfirm"};
    private static final boolean DEBUG_CHAIN = Boolean.getBoolean("abyss.debugChainHits");
    private static final boolean DEBUG_COMBAT = Boolean.getBoolean("abyss.debugCombatDamage");
    private static void debugChain(ServerPlayer player, LivingEntity target, String message) {
        if (DEBUG_CHAIN) com.mojang.logging.LogUtils.getLogger().info("[Abyss chain] {} -> {}: {}",
                player.getScoreboardName(), target.getScoreboardName(), message);
    }
    private CombatImpact() {}

    static boolean resolve(ServerPlayer player, int type, int index, boolean offHand) {
        if (!CombatProfiles.eligible(player) || CombatManager.phase(player) != CombatManager.Phase.ATTACKING) return false;
        boolean damaged = false;
        for (LivingEntity target : CombatHitboxes.findTargets(player, type, index)) {
            // A parry during target.hurt() changes the attacker to STAGGERED.
            // Never continue applying the canceled swing to remaining targets.
            if (!CombatProfiles.eligible(player) || CombatManager.phase(player) != CombatManager.Phase.ATTACKING) break;
            if (target.isAlive()) {
                ItemStack weapon = offHand ? player.getOffhandItem() : player.getMainHandItem();
                double base = CombatWeaponDamage.baseDamage(weapon, BASE_DAMAGE);
                if (type == CombatProfiles.SHARPENED_PLAYFUL_CLOUD) base *= SHARPENED_CLOUD_DAMAGE_MULTIPLIER;
                float health = target.getHealth(), absorption = target.getAbsorptionAmount();
                resolveTarget(player, target, offHand, base, false, false);
                // Include native JC damage reissues, but not canceled/parried contacts.
                damaged |= target.getHealth() < health || target.getAbsorptionAmount() < absorption;
            }
        }
        return damaged;
    }

    /** Only the active chain controller may resolve a chain contact. Reuse JC's damage
     * calculation and the same exact hit context as ordinary Abyss attacks. */
    public static boolean resolveChainHit(ServerPlayer player, LivingEntity target, boolean combined,
                                       double baseDamage, Vec3 motion, double knockback) {
        if (!ChainController.active(player) || !CombatProfiles.eligible(player)
                || !ChainController.isChain(player.getMainHandItem())
                || ChainController.isCombined(player.getMainHandItem()) != combined) return false;
        if (!resolveTarget(player, target, false, baseDamage, true, combined)) return false;
        if (target.isRemoved() || !target.isAlive() || !ChainController.active(player)) return true;
        double resistance = Math.max(0D, Math.min(1D, target.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE)));
        double strength = knockback * (1D - resistance);
        Vec3 horizontal = new Vec3(motion.x, 0D, motion.z);
        Vec3 push = horizontal.lengthSqr() > 1E-8D ? horizontal.normalize().scale(strength) : Vec3.ZERO;
        // Keep vertical swings distinct, while avoiding unbounded upward velocity.
        double lift = Math.max(-.25D, Math.min(.55D, .22D + motion.y * .45D)) * (1D-resistance);
        Vec3 old = target.getDeltaMovement();
        target.setDeltaMovement(old.x * .25D + push.x, Math.max(old.y * .25D, lift), old.z * .25D + push.z);
        target.hurtMarked = true;
        return true;
    }

    private static boolean resolveTarget(ServerPlayer player, LivingEntity target, boolean offHand,
                                         double baseDamage, boolean chain, boolean combined) {
        var holder = player.level().registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolder(CURSE);
        if (holder.isEmpty()) { if (chain) debugChain(player, target, "missing JC damage type"); return false; }
        if (chain) {
            // JC copies the held stack BEFORE its normal SetAttributeMainhand call.
            // Initialize old as well as new Abyss chains before JC sees that copy.
            var tool = player.getMainHandItem().getOrCreateTag();
            double power = tool.getDouble("CursePower");
            if (!Double.isFinite(power) || power <= 0D) tool.putDouble("CursePower", 1D);
        }
        CompoundTag data = player.getPersistentData();
        CompoundTag before = new CompoundTag();
        String[] keys = TEMP_KEYS;
        if (chain) {
            keys = java.util.Arrays.copyOf(TEMP_KEYS, TEMP_KEYS.length + CHAIN_TEMP_KEYS.length);
            System.arraycopy(CHAIN_TEMP_KEYS, 0, keys, TEMP_KEYS.length, CHAIN_TEMP_KEYS.length);
        } else {
            keys = java.util.Arrays.copyOf(TEMP_KEYS, TEMP_KEYS.length + 1);
            keys[TEMP_KEYS.length] = "DomainAttack";
        }
        for (String key : keys) {
            Tag value = data.get(key);
            if (value != null) before.put(key, value.copy());
        }
        LivingEntity priorTarget = IMPACT_TARGET.get();
        HandContext priorHand = ATTACK_HAND.get();
        ATTACK_HAND.set(new HandContext(player, offHand));
        try {
            if (chain) {
                // Do not inherit the target mode or projectile identity of an earlier technique.
                for (String key : CHAIN_TEMP_KEYS) data.remove(key);
                data.putDouble("PASSIVE_POWERFIX", 0D);
            }
            ItemStack weapon = player.getMainHandItem(); // scoped offhand bridge
            if (!chain && !weapon.isEmpty()) SetAttributeMainhandProcedure.execute(weapon);
            data.putBoolean("attack", true);
            data.putBoolean("DomainAttack", false);
            data.putDouble("Damage", baseDamage);
            data.putDouble("knockback", chain ? 0D : 0.25D);
            // A completed Abyss swing has reached its impact. JC ramps positive
            // tool Power from 0 to 100% over cnt6=0..5; use the completed value.
            // Chain contacts retain their own configured damage/charge behavior.
            data.putDouble("cnt6", chain ? 0D : 5D);
            data.putDouble("effect", 0D);
            data.putBoolean("ignore", false);
            double skill = player.getCapability(JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY)
                    .map(v -> (v.SecondTechnique ? v.PlayerCurseTechnique2 : v.PlayerCurseTechnique) * 100D)
                    .orElse(0D);
            data.putDouble("skill", skill);
            if (!LogicAttackProcedure.execute(player.level(), player, target)) {
                if (chain) debugChain(player, target, "JC targeting rules rejected contact");
                return false;
            }
            if (combined && CursedToolNullification.tryRemoveOrb(target)) return true;
            DamageFixProcedure.execute(player);
            // Vanilla sharpness/smite/bane are target-specific flat additions.
            // Do not add them to JC's fixed-damage execution sword or chain.
            double enchantment = !chain && !weapon.isEmpty()
                    && !weapon.is(net.mcreator.jujutsucraft.init.JujutsucraftModItems.EXECUTIONERS_SWORD.get())
                    ? EnchantmentHelper.getDamageBonus(weapon, target.getMobType()) : 0D;
            double damage = (data.getDouble("Damage") + enchantment)
                    * ChangeDamage1Procedure.execute(player.level(), player, target)
                    * ChangeDamage2Procedure.execute();
            if (!Double.isFinite(damage) || damage <= 0D) {
                if (chain) debugChain(player, target, "non-positive calculated damage: " + damage);
                return false;
            }
            IMPACT_TARGET.set(target);
            // The combined chain has the same contact-based Infinity removal as ISoH.
            if (combined) target.removeEffect(JujutsucraftModMobEffects.INFINITY_EFFECT.get());
            float oldHealth = target.getHealth(), oldAbsorption = target.getAbsorptionAmount();
            DamageSource source = new DamageSource(holder.get(), player);
            boolean accepted = chain ? target.hurt(source, (float)Math.min(damage, Float.MAX_VALUE))
                    : CombatComboDamage.hurt(player, target, source, (float)Math.min(damage, Float.MAX_VALUE));
            // JC may cancel the outer damage event and reissue its own damage.
            boolean hit = accepted || (target.getHealth() < oldHealth
                    || target.getAbsorptionAmount() < oldAbsorption);
            if (chain) debugChain(player, target, "damage=" + damage + ", accepted=" + accepted
                    + ", health " + oldHealth + " -> " + target.getHealth());
            if (!chain && DEBUG_COMBAT) com.mojang.logging.LogUtils.getLogger().info(
                    "[Abyss combat] {} -> {} hand={} item={} base={} JC={} enchantment={} requested={} health={} -> {} absorption={} -> {}",
                    player.getScoreboardName(), target.getScoreboardName(), offHand ? "off" : "main",
                    weapon.getItem(), baseDamage, data.getDouble("Damage"), enchantment, damage,
                    oldHealth, target.getHealth(), oldAbsorption, target.getAbsorptionAmount());
            if (hit && combined && !target.isRemoved() && target.isAlive() && ChainController.active(player)) {
                target.addEffect(new MobEffectInstance(JujutsucraftModMobEffects.CANCEL_CURSED_TECHNIQUE.get(), 1, 0));
                target.addEffect(new MobEffectInstance(JujutsucraftModMobEffects.UNSTABLE.get(), 10, 0));
                CursedToolNullification.onContact(target);
            }
            return hit;
        } finally {
            if (priorHand == null) ATTACK_HAND.remove(); else ATTACK_HAND.set(priorHand);
            if (priorTarget == null) IMPACT_TARGET.remove(); else IMPACT_TARGET.set(priorTarget);
            for (String key : keys) {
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
