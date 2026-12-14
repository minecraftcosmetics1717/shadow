package com.ghosts.abyss.mixin.simpledomain;

import net.mcreator.jujutsucraft.init.JujutsucraftModMobEffects;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Group;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Ignore legacy Simple Domain and Falling Blossom cast restrictions for players.
 * The actual effect is retained for sure-hit protection, expiry and the anchor.
 */
@Mixin(targets="net.mcreator.jujutsucraft.procedures.LogicStartPassiveProcedure", remap=false)
public abstract class SimpleDomainPassiveGateMixin {
    // JC's production procedure uses SRG names; mapped dev jars may use Mojmap.
    // At least one of these redirects must match, rather than silently doing nothing.
    @Group(name="abyss$legacySimpleDomainGate", min=1)
    @Redirect(method="execute(Lnet/minecraft/world/entity/Entity;)Z",
            at=@At(value="INVOKE", target="Lnet/minecraft/world/entity/LivingEntity;m_21023_(Lnet/minecraft/world/effect/MobEffect;)Z", remap=false),
            remap=false, require=0)
    private static boolean abyss$allowSrg(LivingEntity entity, MobEffect effect) {
        if (entity instanceof Player && (effect == JujutsucraftModMobEffects.SIMPLE_DOMAIN.get()
                || effect == JujutsucraftModMobEffects.FALLING_BLOSSOM_EMOTION.get())) return false;
        return entity.hasEffect(effect);
    }

    @Group(name="abyss$legacySimpleDomainGate", min=1)
    @Redirect(method="execute(Lnet/minecraft/world/entity/Entity;)Z",
            at=@At(value="INVOKE", target="Lnet/minecraft/world/entity/LivingEntity;hasEffect(Lnet/minecraft/world/effect/MobEffect;)Z", remap=false),
            remap=false, require=0)
    private static boolean abyss$allowMapped(LivingEntity entity, MobEffect effect) {
        if (entity instanceof Player && (effect == JujutsucraftModMobEffects.SIMPLE_DOMAIN.get()
                || effect == JujutsucraftModMobEffects.FALLING_BLOSSOM_EMOTION.get())) return false;
        return entity.hasEffect(effect);
    }
}
