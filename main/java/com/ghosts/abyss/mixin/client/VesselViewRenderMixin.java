package com.ghosts.abyss.mixin.client;

import com.ghosts.abyss.client.VesselRenderContext;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Camera;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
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
}
