package com.ghosts.abyss.mixin.hwb;
import com.ghosts.abyss.combat.CombatProfiles;
import com.ghosts.abyss.domain.surehit.HollowWickerBasketEvents;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
@Mixin(value=CombatProfiles.class,remap=false)
public abstract class HwbCombatGateMixin {
    @Inject(method="canGuard",at=@At("HEAD"),cancellable=true,remap=false)
    private static void abyss$lock(Player p,CallbackInfoReturnable<Boolean> cir){if(HollowWickerBasketEvents.locksActions(p))cir.setReturnValue(false);}
}
