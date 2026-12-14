package com.ghosts.abyss.mixin.hwb;
import com.ghosts.abyss.ability.ExactAbilitySlots;
import com.ghosts.abyss.domain.surehit.HollowWickerBasketEvents;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
@Mixin(value=ExactAbilitySlots.class,remap=false)
public abstract class HwbAbilitySlotMixin {
    @Inject(method="canPress",at=@At("HEAD"),cancellable=true,remap=false)
    private static void abyss$lock(ServerPlayer p,CallbackInfoReturnable<Boolean> cir){if(HollowWickerBasketEvents.locksActions(p))cir.setReturnValue(false);}
}
