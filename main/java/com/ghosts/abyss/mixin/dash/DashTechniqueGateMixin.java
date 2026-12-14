package com.ghosts.abyss.mixin.dash;

import com.ghosts.abyss.movement.dash.DashController;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** No overlapping start of a native cast in the middle of the six-tick movement. */
@Mixin(targets={"net.mcreator.jujutsucraft.procedures.StartCursedTechniqueProcedure","net.mcreator.jujutsucraft.procedures.KeyStartTechniqueOnKeyPressedProcedure"},remap=false,priority=32000)
public abstract class DashTechniqueGateMixin {
    @Inject(method="execute(Lnet/minecraft/world/level/LevelAccessor;DDDLnet/minecraft/world/entity/Entity;)V",at=@At("HEAD"),cancellable=true,remap=false)
    private static void abyss$blockDuringDash(LevelAccessor world,double x,double y,double z,Entity e,CallbackInfo ci){
        if(e instanceof ServerPlayer p&&DashController.active(p))ci.cancel();
    }
}
