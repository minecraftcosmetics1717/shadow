package com.ghosts.abyss.mixin;

import com.ghosts.abyss.vessel.VesselGhostState;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin({ItemEntity.class, ExperienceOrb.class})
public abstract class VesselGhostPickupMixin {
    @Inject(method = "playerTouch", at = @At("HEAD"), cancellable = true)
    private void abyss$preventShellPickup(Player player, CallbackInfo ci) {
        if (VesselGhostState.hidden(player)) ci.cancel();
    }
}
