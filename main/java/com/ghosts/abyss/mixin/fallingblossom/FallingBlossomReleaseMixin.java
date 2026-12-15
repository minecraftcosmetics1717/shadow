package com.ghosts.abyss.mixin.fallingblossom;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
/** Releasing Simple Domain no longer touches a player's independent FBE toggle. */
@Mixin(targets="net.mcreator.jujutsucraft.procedures.KeySimpleDomainOnKeyReleasedProcedure",remap=false)
public abstract class FallingBlossomReleaseMixin {
    @Inject(method="execute(Lnet/minecraft/world/entity/Entity;)V",at=@At("HEAD"),cancellable=true,remap=false)
    private static void abyss$independent(Entity e,CallbackInfo ci){if(e instanceof Player)ci.cancel();}
}
