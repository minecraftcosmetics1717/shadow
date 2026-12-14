package com.ghosts.abyss.mixin.fallingblossom;

import net.mcreator.jujutsucraft.init.JujutsucraftModMobEffects;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Group;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Disable JC's old flat damage deduction for players, not NPCs. */
@Mixin(targets="net.mcreator.jujutsucraft.procedures.WhenEntityAttacked2Procedure",remap=false)
public abstract class FallingBlossomNativeCounterMixin {
    @Group(name="abyss$nativeFbe",min=1)
    @Redirect(method="execute(Lnet/minecraftforge/eventbus/api/Event;Lnet/minecraft/world/level/LevelAccessor;Lnet/minecraft/world/damagesource/DamageSource;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/entity/Entity;D)V",at=@At(value="INVOKE",target="Lnet/minecraft/world/entity/LivingEntity;m_21023_(Lnet/minecraft/world/effect/MobEffect;)Z",remap=false),remap=false,require=0)
    private static boolean abyss$srg(LivingEntity target,MobEffect effect){return !(target instanceof Player&&effect==JujutsucraftModMobEffects.FALLING_BLOSSOM_EMOTION.get())&&target.hasEffect(effect);}
    @Group(name="abyss$nativeFbe",min=1)
    @Redirect(method="execute(Lnet/minecraftforge/eventbus/api/Event;Lnet/minecraft/world/level/LevelAccessor;Lnet/minecraft/world/damagesource/DamageSource;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/entity/Entity;D)V",at=@At(value="INVOKE",target="Lnet/minecraft/world/entity/LivingEntity;hasEffect(Lnet/minecraft/world/effect/MobEffect;)Z",remap=false),remap=false,require=0)
    private static boolean abyss$mapped(LivingEntity target,MobEffect effect){return !(target instanceof Player&&effect==JujutsucraftModMobEffects.FALLING_BLOSSOM_EMOTION.get())&&target.hasEffect(effect);}
}
