package com.ghosts.abyss.client.combat;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderHandEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Render the modern vanilla non-shield block pose immediately while guarding. */
@Mod.EventBusSubscriber(modid = "abyss", bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class ClassicBlockRenderer {
    // Offsets relative to the normal first-person held position (1.21.11 reference).
    public static final float X = -.14142136F, Y = .08F, Z = .14142136F;
    public static final float YAW = 13.365F, PITCH = -102.25F, ROLL = 78.05F;
    private ClassicBlockRenderer() {}

    @SubscribeEvent
    public static void onRenderHand(RenderHandEvent event) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || !mc.options.getCameraType().isFirstPerson()
                || event.getHand() != InteractionHand.MAIN_HAND || event.getItemStack().isEmpty()
                || player.isUsingItem() || event.getItemStack().getItem() != player.getMainHandItem().getItem()
                || !CombatAnimationPreview.isClassicWeaponBlocking(player)) return;
        boolean left = player.getMainArm() == HumanoidArm.LEFT;
        float side = left ? -1F : 1F;
        ItemDisplayContext display = left ? ItemDisplayContext.FIRST_PERSON_LEFT_HAND : ItemDisplayContext.FIRST_PERSON_RIGHT_HAND;
        PoseStack pose = event.getPoseStack();
        event.setCanceled(true);
        pose.pushPose();
        try {
            // Preserve the vanilla held-item/equip transform.
            pose.translate(side * .56F, -.52F - .6F * event.getEquipProgress(), -.72F);
            // Apply the full block pose immediately, in vanilla X/Y/Z order.
            pose.translate(side * X, Y, Z);
            pose.mulPose(Axis.XP.rotationDegrees(PITCH));
            pose.mulPose(Axis.YP.rotationDegrees(side * YAW));
            pose.mulPose(Axis.ZP.rotationDegrees(side * ROLL));
            mc.getItemRenderer().renderStatic(player, event.getItemStack(), display, left, pose,
                    event.getMultiBufferSource(), player.level(), event.getPackedLight(),
                    OverlayTexture.NO_OVERLAY, player.getId() + display.ordinal());
        } finally { pose.popPose(); }
    }
}