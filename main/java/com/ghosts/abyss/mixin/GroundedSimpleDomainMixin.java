package com.ghosts.abyss.mixin;

import com.ghosts.abyss.domain.surehit.SimpleDomainController;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Ground requirement now applies regardless of crouch; FBE owns a separate key. */
@Mixin(targets="net.mcreator.jujutsucraft.procedures.KeySimpleDomainOnKeyPressedProcedure",remap=false)
public abstract class GroundedSimpleDomainMixin {
    @Inject(method="execute(Lnet/minecraft/world/level/LevelAccessor;DDDLnet/minecraft/world/entity/Entity;)V",at=@At("HEAD"),cancellable=true,remap=false)
    private static void abyss$grounded(LevelAccessor world,double x,double y,double z,Entity e,CallbackInfo ci){
        if(e instanceof ServerPlayer p&&!p.onGround()&&!SimpleDomainController.nativeCast(p))ci.cancel();
    }
}
