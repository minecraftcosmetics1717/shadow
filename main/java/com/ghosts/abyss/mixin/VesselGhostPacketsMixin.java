package com.ghosts.abyss.mixin;

import com.ghosts.abyss.vessel.VesselGhostState;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Server-authoritative input lock; observation, chat and teleport acknowledgements are not blocked. */
@Mixin(ServerGamePacketListenerImpl.class)
public abstract class VesselGhostPacketsMixin {
    @Shadow public ServerPlayer player;

    // The initial Netty-thread invocation must reach vanilla's thread handoff.
    // The re-entered invocation on the server thread performs the actual check.
    @Inject(method = {"handleMovePlayer", "handleMoveVehicle", "handlePlayerInput",
            "handlePlayerAction", "handlePlayerCommand", "handleUseItem", "handleUseItemOn",
            "handleInteract", "handleSetCarriedItem", "handleSwing", "handlePlayerAbilities",
            "handleContainerClick", "handleContainerButtonClick", "handlePlaceRecipe",
            "handleSetCreativeModeSlot"}, at = @At("HEAD"), cancellable = true)
    private void abyss$blockShellGameplay(CallbackInfo ci) {
        if (player.serverLevel().getServer().isSameThread() && VesselGhostState.hidden(player)) {
            ci.cancel();
        }
    }
}
