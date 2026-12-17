package com.ghosts.abyss.mixin.simpledomain;

import com.ghosts.abyss.domain.surehit.NewShadowStyleRings;
import com.ghosts.abyss.domain.surehit.SimpleDomainController;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Both skills retain their native procedure; snapshot the radius after the effect is updated. */
@Mixin(targets={"net.mcreator.jujutsucraft.procedures.TechniqueKusakabe1Procedure",
        "net.mcreator.jujutsucraft.procedures.TechniqueIaiYudukiProcedure"},remap=false)
public abstract class NewShadowStyleRingMixin {
    @Inject(method="execute(Lnet/minecraft/world/level/LevelAccessor;DDDLnet/minecraft/world/entity/Entity;)V",at=@At("HEAD"),remap=false)
    private static void abyss$separateBarrier(LevelAccessor world,double x,double y,double z,Entity entity,CallbackInfo ci){
        if(entity instanceof LivingEntity e)SimpleDomainController.beforeStyle(e);
    }
    @Inject(method="execute(Lnet/minecraft/world/level/LevelAccessor;DDDLnet/minecraft/world/entity/Entity;)V",at=@At("RETURN"),remap=false)
    private static void abyss$syncRange(LevelAccessor world,double x,double y,double z,Entity entity,CallbackInfo ci){
        if(entity instanceof LivingEntity e)NewShadowStyleRings.update(e);
    }
}
