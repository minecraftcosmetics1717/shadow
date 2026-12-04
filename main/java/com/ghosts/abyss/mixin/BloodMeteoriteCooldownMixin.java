package com.ghosts.abyss.mixin;

import net.mcreator.jujutsucraft.init.JujutsucraftModMobEffects;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** JJSK reapplies its shared magic cooldown each execution tick.
 * Abyss owns the individual timer, so do not continually reset it. */
@Pseudo
@Mixin(targets = "net.mcreator.jujutsucrafts.procedures.SkillBloodMeteoriteProcedure", remap = false)
public abstract class BloodMeteoriteCooldownMixin {
    @Redirect(method = "execute", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/LivingEntity;m_7292_(Lnet/minecraft/world/effect/MobEffectInstance;)Z",
            remap = false), require = 0, remap = false)
    private static boolean abyss$skipSharedMeteoriteCooldown(LivingEntity entity, MobEffectInstance effect) {
        if (entity instanceof ServerPlayer
                && effect.getEffect() == JujutsucraftModMobEffects.COOLDOWN_TIME.get()) {
            return false;
        }
        return entity.addEffect(effect);
    }
}
