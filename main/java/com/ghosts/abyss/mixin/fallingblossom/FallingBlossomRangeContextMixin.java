package com.ghosts.abyss.mixin.fallingblossom;

import com.ghosts.abyss.domain.surehit.FallingBlossomController;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Group;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Preserve domain provenance through JC's synchronous re-dispatch, including Dagon's fish. */
@Mixin(targets="net.mcreator.jujutsucraft.procedures.RangeAttackProcedure",remap=false)
public abstract class FallingBlossomRangeContextMixin {
    @Group(name="abyss$rangeDamage",min=1)
    @Redirect(method="execute(Lnet/minecraft/world/level/LevelAccessor;DDDLnet/minecraft/world/entity/Entity;)V",at=@At(value="INVOKE",target="Lnet/minecraft/world/entity/Entity;m_6469_(Lnet/minecraft/world/damagesource/DamageSource;F)Z",remap=false),remap=false,require=0)
    private static boolean abyss$srg(Entity target,DamageSource source,float amount,LevelAccessor world,double x,double y,double z,Entity attacker){return FallingBlossomController.rangeHurt(target,source,amount,attacker);}
    @Group(name="abyss$rangeDamage",min=1)
    @Redirect(method="execute(Lnet/minecraft/world/level/LevelAccessor;DDDLnet/minecraft/world/entity/Entity;)V",at=@At(value="INVOKE",target="Lnet/minecraft/world/entity/Entity;hurt(Lnet/minecraft/world/damagesource/DamageSource;F)Z",remap=false),remap=false,require=0)
    private static boolean abyss$mapped(Entity target,DamageSource source,float amount,LevelAccessor world,double x,double y,double z,Entity attacker){return FallingBlossomController.rangeHurt(target,source,amount,attacker);}
}
