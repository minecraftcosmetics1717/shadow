package com.ghosts.abyss.mixin;
import com.ghosts.abyss.domain.surehit.HollowWickerBasketEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Ordinary cursed-tool/technique effects must not be suppressed by HWB. */
@Mixin(targets="net.mcreator.jujutsucraft.procedures.EffectCharactorProcedure",remap=false)
public abstract class HollowWickerBasketMixin {
    @Inject(method="execute",at=@At("HEAD"),cancellable=true,remap=false)
    private static void abyss$protect(LevelAccessor world,Entity source,Entity target,CallbackInfo ci){
        if(HollowWickerBasketEvents.protects(target)&&HollowWickerBasketEvents.explicitSureHit(source))ci.cancel();
    }
}
