package com.ghosts.abyss.mixin;

import com.ghosts.abyss.domain.core.DomainCooldown;
import com.ghosts.abyss.ishigori.RyuBurnout;
import net.mcreator.jujutsucraft.init.JujutsucraftModMobEffects;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.spongepowered.asm.mixin.injection.Group;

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

    // Only mask Unstable inside JC's start predicate. Never remove the actual effect,
    // and never return true for the entire predicate: all other restrictions remain.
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

    private static boolean abyss$hasEffect(LivingEntity living, MobEffect effect) {
        if (effect == JujutsucraftModMobEffects.UNSTABLE.get()
                && living instanceof Player player && RyuBurnout.isDischargeSelected(player)) {
            return false;
        }
        return living.hasEffect(effect);
    }
}
