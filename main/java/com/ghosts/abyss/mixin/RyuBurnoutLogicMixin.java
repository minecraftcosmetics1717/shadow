package com.ghosts.abyss.mixin;

import com.ghosts.abyss.domain.core.DomainCooldown;
import com.ghosts.abyss.ishigori.RyuBurnout;
import net.mcreator.jujutsucraft.init.JujutsucraftModMobEffects;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.spongepowered.asm.mixin.injection.Group;

/** One owner of LogicStartProcedure's hasEffect redirects. Keep the native
 * predicate and all unrelated checks intact. */
@Mixin(targets = "net.mcreator.jujutsucraft.procedures.LogicStartProcedure", remap = false)
public abstract class RyuBurnoutLogicMixin {
    @Inject(method = "execute", at = @At("HEAD"), cancellable = true, remap = false)
    private static void abyss$preserveDomainAndOtherTechniqueLocks(Entity entity,
                                                                   CallbackInfoReturnable<Boolean> cir) {
        if (!(entity instanceof Player player)) return;
        if (RyuBurnout.isDomainSelected(player)
                && (RyuBurnout.isDomainBurnoutLocked(player) || DomainCooldown.cannotExpand(player))) {
            cir.setReturnValue(false);
        } else if (RyuBurnout.isUnrelatedSecondaryMagic(player)
                && player.hasEffect(JujutsucraftModMobEffects.UNSTABLE.get())) {
            cir.setReturnValue(false);
        }
    }

    // Both mapped and SRG variants use the same predicate. Do not register a
    // second redirect for Simple Domain or Falling Blossom on this procedure.
    @Group(name = "abyss$ryuUnstable", min = 1)
    @Redirect(method = "execute", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/LivingEntity;m_21023_(Lnet/minecraft/world/effect/MobEffect;)Z",
            remap = false), require = 0, remap = false)
    private static boolean abyss$unstableSrg(LivingEntity living, MobEffect effect) {
        return abyss$hasEffect(living, effect);
    }

    @Group(name = "abyss$ryuUnstable", min = 1)
    @Redirect(method = "execute", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/LivingEntity;hasEffect(Lnet/minecraft/world/effect/MobEffect;)Z",
            remap = false), require = 0, remap = false)
    private static boolean abyss$unstableMapped(LivingEntity living, MobEffect effect) {
        return abyss$hasEffect(living, effect);
    }

    @Unique
    private static boolean abyss$hasEffect(LivingEntity living, MobEffect effect) {
        if (living instanceof Player player) {
            // Mask the legacy cast-only restrictions; never remove the effects
            // themselves, which are still required by the defensive systems.
            if (effect == JujutsucraftModMobEffects.SIMPLE_DOMAIN.get()
                    || effect == JujutsucraftModMobEffects.FALLING_BLOSSOM_EMOTION.get()) {
                return false;
            }
            // Retain Ryu's pre-existing discharge exception to burnout.
            if (effect == JujutsucraftModMobEffects.UNSTABLE.get()
                    && RyuBurnout.isDischargeSelected(player)) {
                return false;
            }
        }
        return living.hasEffect(effect);
    }
}
