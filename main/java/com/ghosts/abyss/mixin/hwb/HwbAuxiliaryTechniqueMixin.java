package com.ghosts.abyss.mixin.hwb;
import com.ghosts.abyss.domain.surehit.HollowWickerBasketEvents;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
@Mixin(targets={"net.mcreator.jujutsucraft.procedures.KeyReverseCursedTechniqueOnKeyPressedProcedure","net.mcreator.jujutsucraft.procedures.KeyDomainAmplificationOnKeyPressedProcedure"},remap=false)
public abstract class HwbAuxiliaryTechniqueMixin {
    @Inject(method="execute(Lnet/minecraft/world/entity/Entity;)V",at=@At("HEAD"),cancellable=true,remap=false)
    private static void abyss$lock(Entity e,CallbackInfo ci){if(HollowWickerBasketEvents.locksActions(e))ci.cancel();}
}
