package com.ghosts.abyss.mixin.hwb;
import com.ghosts.abyss.domain.surehit.HollowWickerBasketEvents;
import com.ghosts.abyss.rct.RctEventHandler;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
@Mixin(value=RctEventHandler.class,remap=false)
public abstract class HwbRctOutputMixin {
    @Inject(method="setHoldingRctOutput",at=@At("HEAD"),cancellable=true,remap=false)
    private static void abyss$lock(ServerPlayer p,boolean holding,CallbackInfo ci){if(holding&&HollowWickerBasketEvents.locksActions(p))ci.cancel();}
}
