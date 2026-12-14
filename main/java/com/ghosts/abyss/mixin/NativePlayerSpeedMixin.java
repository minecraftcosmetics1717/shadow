package com.ghosts.abyss.mixin;

import com.ghosts.abyss.movement.MovementReinforcement;
import net.mcreator.jujutsucraft.procedures.PlayerPhysicalAbilityProcedure;
import net.mcreator.jujutsucraft.procedures.PlayerTickEvent2Procedure;
import net.mcreator.jujutsucraft.procedures.DeathPaintingBloodOnEffectActiveTickProcedure;
import net.mcreator.jujutsucraft.procedures.JackpotOnEffectActiveTickProcedure;
import net.mcreator.jujutsucraft.procedures.MythicalBeastAmberEffectOnEffectActiveTickProcedure;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Group;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Intercept only native passive speed grants/removal, not potions from other sources. */
public final class NativePlayerSpeedMixin {
    private NativePlayerSpeedMixin() {}
    @Mixin(value = PlayerPhysicalAbilityProcedure.class, remap = false)
    public static abstract class Physical {
        // The JC mirror uses SRG method names, as in Abyss's existing health mixin.
        // Accept either declaring receiver owner; at least one must match the installed JC.
        @Group(name = "abyss$physicalSpeed", min = 1)
        @Redirect(method = "execute(Lnet/minecraftforge/eventbus/api/Event;Lnet/minecraft/world/entity/Entity;)V",
                at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerPlayer;m_7292_(Lnet/minecraft/world/effect/MobEffectInstance;)Z", remap = false),
                require = 0, remap = false)
        private static boolean abyss$playerAdd(ServerPlayer player, MobEffectInstance effect) { return MovementReinforcement.addNativePassiveEffect(player, effect); }
        @Group(name = "abyss$physicalSpeed", min = 1)
        @Redirect(method = "execute(Lnet/minecraftforge/eventbus/api/Event;Lnet/minecraft/world/entity/Entity;)V",
                at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;m_7292_(Lnet/minecraft/world/effect/MobEffectInstance;)Z", remap = false),
                require = 0, remap = false)
        private static boolean abyss$livingAdd(LivingEntity player, MobEffectInstance effect) { return MovementReinforcement.addNativePassiveEffect(player, effect); }
    }
    @Mixin(value = PlayerTickEvent2Procedure.class, remap = false)
    public static abstract class Sneak {
        @Group(name = "abyss$sneakSpeed", min = 1)
        @Redirect(method = "execute(Lnet/minecraftforge/eventbus/api/Event;Lnet/minecraft/world/level/LevelAccessor;DDDLnet/minecraft/world/entity/Entity;)V",
                at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerPlayer;m_21195_(Lnet/minecraft/world/effect/MobEffect;)Z", remap = false), require = 0, remap = false)
        private static boolean abyss$playerRemove(ServerPlayer player, MobEffect effect) {
            return effect != MobEffects.MOVEMENT_SPEED && player.removeEffect(effect);
        }
        @Group(name = "abyss$sneakSpeed", min = 1)
        @Redirect(method = "execute(Lnet/minecraftforge/eventbus/api/Event;Lnet/minecraft/world/level/LevelAccessor;DDDLnet/minecraft/world/entity/Entity;)V",
                at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;m_21195_(Lnet/minecraft/world/effect/MobEffect;)Z", remap = false), require = 0, remap = false)
        private static boolean abyss$livingRemove(LivingEntity player, MobEffect effect) {
            return (!(player instanceof ServerPlayer) || effect != MobEffects.MOVEMENT_SPEED) && player.removeEffect(effect);
        }
    }
    @Mixin(value = {DeathPaintingBloodOnEffectActiveTickProcedure.class, JackpotOnEffectActiveTickProcedure.class,
            MythicalBeastAmberEffectOnEffectActiveTickProcedure.class}, remap = false)
    public static abstract class Temporary {
        @Redirect(method = "execute",
                at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;m_7292_(Lnet/minecraft/world/effect/MobEffectInstance;)Z", remap = false),
                require = 1, remap = false)
        private static boolean abyss$temporarySpeed(LivingEntity entity, MobEffectInstance effect) { return MovementReinforcement.addNativePassiveEffect(entity, effect); }
    }
}
