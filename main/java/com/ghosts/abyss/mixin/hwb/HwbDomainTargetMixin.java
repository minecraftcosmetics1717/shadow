package com.ghosts.abyss.mixin.hwb;
import com.ghosts.abyss.domain.surehit.HollowWickerBasketEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
@Mixin(targets="net.mcreator.jujutsucraft.procedures.LogicAttackDomainProcedure",remap=false,priority=1500)
public abstract class HwbDomainTargetMixin {
    @Inject(method="execute",at=@At("HEAD"),cancellable=true,remap=false)
    private static void abyss$ignoreProtected(LevelAccessor world,Entity source,Entity target,CallbackInfoReturnable<Boolean> cir){
        if(HollowWickerBasketEvents.protects(target))cir.setReturnValue(false);
    }
}
