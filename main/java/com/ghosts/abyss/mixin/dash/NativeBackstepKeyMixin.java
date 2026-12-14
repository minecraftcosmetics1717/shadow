package com.ghosts.abyss.mixin.dash;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets="net.mcreator.jujutsucraft.procedures.KeyBackstepOnKeyPressedProcedure",remap=false)
public abstract class NativeBackstepKeyMixin {
    @Inject(method="execute",at=@At("HEAD"),cancellable=true,remap=false)
    private static void abyss$disablePlayerKey(Entity e,CallbackInfo ci){
        if(e instanceof Player){e.getPersistentData().putBoolean("PRESS_S",false);ci.cancel();}
    }
}
