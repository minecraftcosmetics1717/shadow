package com.ghosts.abyss.mixin;

import com.ghosts.abyss.grab.GrabConfig;
import com.ghosts.abyss.grab.GrabManager;
import com.ghosts.abyss.grab.ScriptedGrab;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Extend the existing reservation check to the scripted grab system. */
@Mixin(value = GrabManager.class, remap = false)
public abstract class ScriptedGrabReservationMixin {
    @Inject(method = "tryStart", at = @At("HEAD"), cancellable = true, remap = false)
    private static void abyss$reserve(ServerPlayer grabber, LivingEntity target, GrabConfig config,
                                      CallbackInfoReturnable<Boolean> cir) {
        if (grabber != null && (ScriptedGrab.isHeld(grabber) || ScriptedGrab.isHolding(grabber))
                || target != null && (ScriptedGrab.isHeld(target) || ScriptedGrab.isHolding(target))) {
            cir.setReturnValue(false);
        }
    }
    @Inject(method = "isGrabbed", at = @At("HEAD"), cancellable = true, remap = false)
    private static void abyss$held(LivingEntity target, CallbackInfoReturnable<Boolean> cir) {
        if (target != null && ScriptedGrab.isHeld(target)) cir.setReturnValue(true);
    }
}
