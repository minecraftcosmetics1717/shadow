package com.ghosts.abyss.mixin.hwb;
import com.ghosts.abyss.domain.surehit.HollowWickerBasketEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
@Mixin(targets="net.mcreator.jujutsucraft.procedures.KeySimpleDomainOnKeyPressedProcedure",remap=false,priority=1500)
public abstract class HwbOtherBarrierMixin {
    @Inject(method="execute",at=@At("HEAD"),cancellable=true,remap=false)
    private static void abyss$exclusive(LevelAccessor world,double x,double y,double z,Entity e,CallbackInfo ci){if(HollowWickerBasketEvents.protects(e))ci.cancel();}
}
