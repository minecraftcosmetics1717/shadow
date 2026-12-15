package com.ghosts.abyss.soul;

import com.ghosts.abyss.combat.CombatImpact;
import com.ghosts.abyss.vessel.VesselGhostState;
import net.mcreator.jujutsucraft.init.JujutsucraftModItems;
import net.mcreator.jujutsucraft.network.JujutsucraftModVariables;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Distinguish real melee hits from JC's reissued combat damage (which also carries spells). */
@Mod.EventBusSubscriber(modid = "abyss", bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class SoulPhysicalHits {
    private static final double ITADORI_TECHNIQUE = 21D;
    private static final float KATANA_SOUL_MULTIPLIER = 0.10F;
    private static final ResourceKey<DamageType> CURSE = ResourceKey.create(
            Registries.DAMAGE_TYPE, new ResourceLocation("jujutsucraft", "damage_curse"));
    private static final ThreadLocal<Entity> SWORD_CASTER = new ThreadLocal<>();
    private static final ThreadLocal<Hit> ACTIVE = new ThreadLocal<>();

    private static final class Hit {
        final LivingEntity attacker;
        final LivingEntity target;
        final DamageSource source;
        final boolean yuji;
        final boolean katana;
        boolean accepted;

        Hit(LivingEntity attacker, LivingEntity target, DamageSource source, boolean yuji, boolean katana) {
            this.attacker = attacker;
            this.target = target;
            this.source = source;
            this.yuji = yuji;
            this.katana = katana;
        }
    }

    private SoulPhysicalHits() {}

    private static boolean hasYujiTechnique(Entity entity) {
        if (!(entity instanceof ServerPlayer player) || VesselGhostState.hidden(player)) return false;
        var vars = player.getCapability(JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY).orElse(null);
        return vars != null && (vars.PlayerCurseTechnique == ITADORI_TECHNIQUE
                || vars.PlayerCurseTechnique2 == ITADORI_TECHNIQUE);
    }

    private static boolean directMelee(DamageSource source) {
        return source.getEntity() instanceof LivingEntity
                && source.getDirectEntity() == source.getEntity()
                && (source.is(DamageTypes.PLAYER_ATTACK) || source.is(DamageTypes.MOB_ATTACK)
                || source.is(DamageTypes.MOB_ATTACK_NO_AGGRO));
    }

    private static boolean nativePhysical(DamageSource source, LivingEntity attacker) {
        return source.is(CURSE) && source.getEntity() == attacker
                && source.getDirectEntity() == attacker
                && attacker.getPersistentData().getBoolean("attack")
                && !attacker.getPersistentData().getBoolean("DomainAttack");
    }

    private static boolean holdsKatana(LivingEntity attacker) {
        return attacker.getMainHandItem().is(JujutsucraftModItems.SPLIT_SOUL_KATANA.get());
    }

    /** Only actual sword attack procedures enter this scope, not a spell cast with a sword held. */
    public static void runSwordAttack(Entity caster, Runnable nativeAttack) {
        Entity previous = SWORD_CASTER.get();
        SWORD_CASTER.set(caster);
        try {
            nativeAttack.run();
        } finally {
            if (previous == null) SWORD_CASTER.remove(); else SWORD_CASTER.set(previous);
        }
    }

    /** Wrap the accepted JC combat reissue, retaining its original damage source and hit kind. */
    public static boolean applyNativeHit(Entity recipient, DamageSource converted, float amount,
                                         DamageSource original, Entity originalTarget, Entity originalAttacker) {
        if (!(recipient instanceof LivingEntity target) || !(originalAttacker instanceof LivingEntity attacker)
                || recipient != originalTarget || converted.getEntity() != attacker
                || attacker == target || target.level().isClientSide() || attacker.level() != target.level()
                || VesselGhostState.hidden(attacker) || VesselGhostState.hidden(target)
                || !Float.isFinite(amount) || amount <= 0F) return recipient.hurt(converted, amount);

        boolean melee = directMelee(original) && original.getEntity() == attacker;
        boolean physical = melee || nativePhysical(original, attacker);
        boolean yuji = physical && hasYujiTechnique(attacker);
        // Abyss uses its own swing resolver rather than JC's weak/strong sword
        // procedures. Its exact scoped contact is just as much a sword hit.
        // The offhand bridge makes holdsKatana read the actual attacking stack.
        boolean abyssSwing = attacker instanceof ServerPlayer player
                && CombatImpact.isResolvingHit(player, target);
        boolean katana = physical && holdsKatana(attacker)
                && (melee || SWORD_CASTER.get() == attacker || abyssSwing);
        if (!yuji && !katana) return recipient.hurt(converted, amount);

        Hit previous = ACTIVE.get();
        Hit hit = new Hit(attacker, target, converted, yuji, katana);
        ACTIVE.set(hit);
        boolean result;
        try {
            result = recipient.hurt(converted, amount);
        } finally {
            if (previous == null) ACTIVE.remove(); else ACTIVE.set(previous);
        }
        // Apply one separately attributed bonus after the ordinary hit resolves.
        // Fully CE-absorbed hits are accepted too; blocked/canceled hits are not.
        if (hit.katana && hit.accepted && target.isAlive() && attacker.isAlive()
                && SoulAwareness.get(attacker) > 0) {
            SoulDamage.applyBonus(attacker, target, KATANA_SOUL_MULTIPLIER);
        }
        return result;
    }

    private static Hit matching(DamageSource source, LivingEntity target) {
        Hit hit = ACTIVE.get();
        return hit != null && hit.source == source && hit.target == target ? hit : null;
    }

    /** This is a defense exemption, not a conversion of Yuji's whole hit to true damage. */
    public static boolean bypassesMahitoDefense(DamageSource source, LivingEntity target) {
        Hit hit = matching(source, target);
        if (hit != null) return hit.yuji;
        // Also handle direct physical hits that never enter JC's native conversion.
        return directMelee(source) && hasYujiTechnique(source.getEntity());
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onDamage(LivingDamageEvent event) {
        if (event.isCanceled() || !Float.isFinite(event.getAmount()) || event.getAmount() <= 0F) return;
        Hit hit = matching(event.getSource(), event.getEntity());
        if (hit != null) hit.accepted = true;
    }

    /** Called only when Abyss's CE defense absorbs a real hit completely. */
    public static void recordAbsorbed(LivingHurtEvent event) {
        if (event.isCanceled() || !Float.isFinite(event.getAmount()) || event.getAmount() <= 0F) return;
        Hit hit = matching(event.getSource(), event.getEntity());
        if (hit != null) hit.accepted = true;
    }
}
