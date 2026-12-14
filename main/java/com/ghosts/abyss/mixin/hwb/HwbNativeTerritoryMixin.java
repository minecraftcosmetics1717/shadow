package com.ghosts.abyss.mixin.hwb;
import com.ghosts.abyss.domain.surehit.HollowWickerBasketEvents;
import net.mcreator.jujutsucraft.procedures.EffectCharactorProcedure;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
/** JC's periodic domain effects also run outside the DomainAttack flag. Only skip that call site. */
@Mixin(targets="net.mcreator.jujutsucraft.procedures.DomainExpansionOnEffectActiveTickProcedure",remap=false)
public abstract class HwbNativeTerritoryMixin {
    @Redirect(method="execute(Lnet/minecraft/world/level/LevelAccessor;DDDLnet/minecraft/world/entity/Entity;)V",at=@At(value="INVOKE",target="Lnet/mcreator/jujutsucraft/procedures/EffectCharactorProcedure;execute(Lnet/minecraft/world/level/LevelAccessor;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/entity/Entity;)V",remap=false),remap=false,require=1)
    private static void abyss$ignoreTerritoryEffect(LevelAccessor world,Entity caster,Entity target){if(!HollowWickerBasketEvents.protects(target))EffectCharactorProcedure.execute(world,caster,target);}
}
