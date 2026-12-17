package com.ghosts.abyss.mixin.hwb;

import com.ghosts.abyss.domain.surehit.NpcHollowWickerBasket;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

public final class NpcHwbMixin {
    private NpcHwbMixin(){}
    @Mixin(targets="net.mcreator.jujutsucraft.procedures.KeySimpleDomainOnKeyPressedProcedure",remap=false,priority=30010)
    public static class Key {
        @Inject(method="execute(Lnet/minecraft/world/level/LevelAccessor;DDDLnet/minecraft/world/entity/Entity;)V",at=@At("HEAD"),cancellable=true,remap=false)
        private static void abyss$basket(LevelAccessor world,double x,double y,double z,Entity e,CallbackInfo ci){if(NpcHollowWickerBasket.handleNativeKey(e))ci.cancel();}
    }
    @Mixin(targets={"net.mcreator.jujutsucraft.procedures.LogicStartProcedure","net.mcreator.jujutsucraft.procedures.LogicStartPassiveProcedure"},remap=false,priority=1500)
    public static class Technique {
        @Inject(method="execute(Lnet/minecraft/world/entity/Entity;)Z",at=@At("HEAD"),cancellable=true,remap=false)
        private static void abyss$lock(Entity e,CallbackInfoReturnable<Boolean> cir){if(NpcHollowWickerBasket.locksActions(e))cir.setReturnValue(false);}
    }
    @Mixin(targets="net.mcreator.jujutsucraft.procedures.CalculateAttackProcedure",remap=false,priority=1500)
    public static class Attack {
        @Inject(method="execute(Lnet/minecraft/world/level/LevelAccessor;Lnet/minecraft/world/entity/Entity;)V",at=@At("HEAD"),cancellable=true,remap=false)
        private static void abyss$lock(LevelAccessor world,Entity e,CallbackInfo ci){if(NpcHollowWickerBasket.locksActions(e))ci.cancel();}
    }
    @Pseudo
    @Mixin(targets="net.mcreator.jujutsucrafts.procedures.HollowWickerProcedure",remap=false,priority=1500)
    public static class Jcs {
        @Inject(method="execute(Lnet/minecraft/world/level/LevelAccessor;Lnet/minecraft/world/entity/Entity;)V",at=@At("HEAD"),cancellable=true,remap=false,require=0)
        private static void abyss$noLegacyExtend(LevelAccessor world,Entity e,CallbackInfo ci){if(NpcHollowWickerBasket.knows(e))ci.cancel();}
    }
}
