package com.ghosts.abyss.ishigori.beam;

import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.MovementInputUpdateEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Prevent local walking and jumping without changing mouse aim or camera settings. */
@Mod.EventBusSubscriber(modid = "abyss", bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class DischargeBeamClientMovement {
    private DischargeBeamClientMovement() {}

    @SubscribeEvent
    public static void onMovementInput(MovementInputUpdateEvent event) {
        if (!DischargeBeamMovement.isFiring(event.getEntity())) return;
        var input = event.getInput();
        input.forwardImpulse = 0F;
        input.leftImpulse = 0F;
        input.up = false;
        input.down = false;
        input.left = false;
        input.right = false;
        input.jumping = false;
        event.getEntity().setSprinting(false);
    }
}
