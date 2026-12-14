package com.ghosts.abyss.mixin.client.dash;

import com.ghosts.abyss.client.movement.DashClient;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Replace only the old backstep charge text, not the shared guard/jump/flight overlay. */
@Mixin(targets="net.mcreator.jujutsucraft.procedures.OBackstepProcedure",remap=false)
public abstract class DashBackstepHudMixin {
    @Inject(method="execute",at=@At("HEAD"),cancellable=true,remap=false)
    private static void abyss$dashCooldown(Entity e,CallbackInfoReturnable<String> cir){if(e!=null&&e==Minecraft.getInstance().player)cir.setReturnValue(DashClient.cooldownText());}
}
