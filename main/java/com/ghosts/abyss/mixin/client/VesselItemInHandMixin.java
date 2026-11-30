package com.ghosts.abyss.mixin.client;

import com.ghosts.abyss.client.VesselRenderContext;
import com.ghosts.abyss.entity.VesselBodyEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.util.Mth;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Hook the renderer itself, leaving Oculus's GameRenderer redirect untouched. */
@Mixin(ItemInHandRenderer.class)
public abstract class VesselItemInHandMixin {
    @Unique private float[] abyss$oldHandRotation;
    @Unique private boolean abyss$ownsHandScope;

    @Inject(method = "renderHandsWithItems", at = @At("HEAD"))
    private void abyss$beginVesselHandRotation(float partialTick, PoseStack pose,
                                              MultiBufferSource.BufferSource buffers,
                                              LocalPlayer player, int light,
                                              CallbackInfo ci) {
        if (player == null || !VesselRenderContext.isLocal(player)) return;

        // Oculus may call this renderer without going through GameRenderer.renderItemInHand.
        // Only close the scope here if this hook opened it.
        VesselBodyEntity body = VesselRenderContext.handBody();
        if (body == null) {
            if (!VesselRenderContext.isViewing()) return;
            VesselRenderContext.beginHand();
            body = VesselRenderContext.handBody();
            if (body == null) return;
            abyss$ownsHandScope = true;
        }

        abyss$oldHandRotation = new float[] {
                player.getYRot(), player.getXRot(), player.yRotO, player.xRotO,
                player.xBob, player.yBob, player.xBobO, player.yBobO
        };

        float yaw = body.getViewYRot(partialTick);
        float pitch = body.getViewXRot(partialTick);
        float previousYaw = yaw + Mth.wrapDegrees(body.getViewYRot(0.0F) - yaw);
        float previousPitch = body.getViewXRot(0.0F);

        player.setYRot(yaw);
        player.setXRot(pitch);
        player.yRotO = yaw;
        player.xRotO = pitch;
        player.xBob = previousPitch;
        player.xBobO = previousPitch;
        player.yBob = previousYaw;
        player.yBobO = previousYaw;
    }

    @Inject(method = "renderHandsWithItems", at = @At("RETURN"))
    private void abyss$endVesselHandRotation(float partialTick, PoseStack pose,
                                            MultiBufferSource.BufferSource buffers,
                                            LocalPlayer player, int light,
                                            CallbackInfo ci) {
        float[] old = abyss$oldHandRotation;
        if (old != null) {
            abyss$oldHandRotation = null;
            player.setYRot(old[0]);
            player.setXRot(old[1]);
            player.yRotO = old[2];
            player.xRotO = old[3];
            player.xBob = old[4];
            player.yBob = old[5];
            player.xBobO = old[6];
            player.yBobO = old[7];
        }
        if (abyss$ownsHandScope) {
            abyss$ownsHandScope = false;
            VesselRenderContext.endHand();
        }
    }
}
