package com.ghosts.abyss.mixin.dash;

import com.ghosts.abyss.combat.CombatProfiles;
import com.ghosts.abyss.movement.dash.DashController;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value=CombatProfiles.class,remap=false)
public abstract class DashCombatGateMixin {
    @Inject(method="canGuard",at=@At("HEAD"),cancellable=true,remap=false)
    private static void abyss$dashLock(Player p,CallbackInfoReturnable<Boolean> cir){
        if(p instanceof ServerPlayer sp&&DashController.active(sp))cir.setReturnValue(false);
    }
}
