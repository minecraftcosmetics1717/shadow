package com.ghosts.abyss.mixin.hwb;
import com.ghosts.abyss.domain.surehit.HollowWickerBasketEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
@Mixin(targets={"net.mcreator.jujutsucraft.procedures.StartCursedTechniqueProcedure","net.mcreator.jujutsucraft.procedures.KeyStartTechniqueOnKeyPressedProcedure"},remap=false,priority=31000)
public abstract class HwbNativeStartMixin {
    @Inject(method="execute(Lnet/minecraft/world/level/LevelAccessor;DDDLnet/minecraft/world/entity/Entity;)V",at=@At("HEAD"),cancellable=true,remap=false)
    private static void abyss$lock(LevelAccessor world,double x,double y,double z,Entity e,CallbackInfo ci){if(HollowWickerBasketEvents.locksActions(e))ci.cancel();}
}
