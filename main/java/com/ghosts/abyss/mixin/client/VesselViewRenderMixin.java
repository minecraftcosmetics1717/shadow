package com.ghosts.abyss.mixin.client;

import com.ghosts.abyss.client.VesselRenderContext;
import com.ghosts.abyss.entity.VesselBodyEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Camera;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.util.Mth;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameRenderer.class)
public abstract class VesselViewRenderMixin {
    @Inject(method = "render", at = @At("HEAD"))
    private void abyss$resetRenderScope(float partialTick, long nanoTime, boolean renderLevel, CallbackInfo ci) {
        VesselRenderContext.reset();
    }

    /** Wrap the entire GUI, including Forge and Jujutsucraft overlay callbacks. */
    @Redirect(method = "render", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/Gui;render(Lnet/minecraft/client/gui/GuiGraphics;F)V"))
    private void abyss$renderVesselHud(Gui gui, GuiGraphics graphics, float partialTick) {
        VesselRenderContext.beginHud();
        try {
            gui.render(graphics, partialTick);
        } finally {
            VesselRenderContext.endHud();
        }
    }

    @Inject(method = "renderItemInHand", at = @At("HEAD"))
    private void abyss$beginVesselHands(PoseStack pose, Camera camera, float partialTick, CallbackInfo ci) {
        VesselRenderContext.beginHand();
    }

    @Inject(method = "renderItemInHand", at = @At("RETURN"))
    private void abyss$endVesselHands(PoseStack pose, Camera camera, float partialTick, CallbackInfo ci) {
        VesselRenderContext.endHand();
    }

    @Redirect(method = "renderItemInHand", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/ItemInHandRenderer;" +
                    "renderHandsWithItems(FLcom/mojang/blaze3d/vertex/PoseStack;" +
                    "Lnet/minecraft/client/renderer/MultiBufferSource$BufferSource;" +
                    "Lnet/minecraft/client/player/LocalPlayer;I)V"))
    private void abyss$renderVesselHandRotation(ItemInHandRenderer renderer, float partialTick,
                                               PoseStack pose, MultiBufferSource.BufferSource buffers,
                                               LocalPlayer player, int light) {
        VesselBodyEntity body = VesselRenderContext.handBody();
        if (body == null) {
            renderer.renderHandsWithItems(partialTick, pose, buffers, player, light);
            return;
        }

        float oldYaw = player.getYRot();
        float oldPitch = player.getXRot();
        float oldYawO = player.yRotO;
        float oldPitchO = player.xRotO;
        float oldXBob = player.xBob;
        float oldYBob = player.yBob;
        float oldXBobO = player.xBobO;
        float oldYBobO = player.yBobO;

        float yaw = body.getViewYRot(partialTick);
        float pitch = body.getViewXRot(partialTick);
        float previousYaw = yaw + Mth.wrapDegrees(body.getViewYRot(0.0F) - yaw);
        float previousPitch = body.getViewXRot(0.0F);

        try {
            player.setYRot(yaw);
            player.setXRot(pitch);
            player.yRotO = yaw;
            player.xRotO = pitch;
            player.xBob = previousPitch;
            player.xBobO = previousPitch;
            player.yBob = previousYaw;
            player.yBobO = previousYaw;
            renderer.renderHandsWithItems(partialTick, pose, buffers, player, light);
        } finally {
            player.setYRot(oldYaw);
            player.setXRot(oldPitch);
            player.yRotO = oldYawO;
            player.xRotO = oldPitchO;
            player.xBob = oldXBob;
            player.yBob = oldYBob;
            player.xBobO = oldXBobO;
            player.yBobO = oldYBobO;
        }
    }
}
