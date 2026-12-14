package com.ghosts.abyss.mixin.fallingblossom;

import com.ghosts.abyss.domain.surehit.FallingBlossomController;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Group;
import org.spongepowered.asm.mixin.injection.Redirect;

/** The shared SD/FBE key applies a 20-tick slowness burst; skip only FBE's burst. */
@Mixin(targets="net.mcreator.jujutsucraft.procedures.KeySimpleDomainOnKeyPressedProcedure",remap=false)
public abstract class FallingBlossomActivationMixin {
    @Group(name="abyss$fbeActivation",min=1)
    @Redirect(method="execute(Lnet/minecraft/world/level/LevelAccessor;DDDLnet/minecraft/world/entity/Entity;)V",at=@At(value="INVOKE",target="Lnet/minecraft/world/entity/LivingEntity;m_7292_(Lnet/minecraft/world/effect/MobEffectInstance;)Z",remap=false),remap=false,require=0)
    private static boolean abyss$srg(LivingEntity target,MobEffectInstance effect){return add(target,effect);}
    @Group(name="abyss$fbeActivation",min=1)
    @Redirect(method="execute(Lnet/minecraft/world/level/LevelAccessor;DDDLnet/minecraft/world/entity/Entity;)V",at=@At(value="INVOKE",target="Lnet/minecraft/world/entity/LivingEntity;addEffect(Lnet/minecraft/world/effect/MobEffectInstance;)Z",remap=false),remap=false,require=0)
    private static boolean abyss$mapped(LivingEntity target,MobEffectInstance effect){return add(target,effect);}
    @org.spongepowered.asm.mixin.Unique
    private static boolean add(LivingEntity target,MobEffectInstance effect){
        if(target instanceof Player&&FallingBlossomController.active(target)&&effect.getEffect()==MobEffects.MOVEMENT_SLOWDOWN)return false;
        return target.addEffect(effect);
    }
}
