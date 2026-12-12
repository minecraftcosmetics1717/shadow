package com.ghosts.abyss.client.combat;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderHandEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Classic-inspired held-item pose only during Abyss's confirmed weapon block. */
@Mod.EventBusSubscriber(modid = "abyss", bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class ClassicBlockRenderer {
    // Camera-space pose, adjustable without touching the third-person animation.
    private static final float X = 0.26F, Y = -0.29F, Z = -0.78F;
    private static final float YAW = 20F, PITCH = -25F, ROLL = 55F;
    private ClassicBlockRenderer() {}

    @SubscribeEvent
    public static void onRenderHand(RenderHandEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (!CombatAnimationPreview.isClassicWeaponBlocking(mc.player)
                || event.getHand() != InteractionHand.MAIN_HAND || event.getItemStack().isEmpty()) return;
        var player = mc.player;
        boolean left = player.getMainArm() == HumanoidArm.LEFT;
        float side = left ? -1F : 1F;
        ItemDisplayContext display = left ? ItemDisplayContext.FIRST_PERSON_LEFT_HAND
                : ItemDisplayContext.FIRST_PERSON_RIGHT_HAND;
        PoseStack pose = event.getPoseStack();
        event.setCanceled(true);
        pose.pushPose();
        try {
            pose.translate(side * X, Y, Z);
            pose.mulPose(Axis.YP.rotationDegrees(side * YAW));
            pose.mulPose(Axis.XP.rotationDegrees(PITCH));
            pose.mulPose(Axis.ZP.rotationDegrees(side * ROLL));
            mc.getItemRenderer().renderStatic(player, event.getItemStack(), display, left, pose,
                    event.getMultiBufferSource(), player.level(), event.getPackedLight(),
                    OverlayTexture.NO_OVERLAY, player.getId() + display.ordinal());
        } finally {
            pose.popPose();
        }
    }
}
