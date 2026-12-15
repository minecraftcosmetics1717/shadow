package com.ghosts.abyss.client;

import com.ghosts.abyss.client.domain.HwbVisuals;
import com.ghosts.abyss.sukuna.PerfectBodySync;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.PlayerModelPart;

public class FourArmLayer extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
    private static final float SPREAD_Z = (float) Math.toRadians(40.0D);
    private static final float FORWARD_TILT = (float) Math.toRadians(25.0D);
    private static final double LOWER_ARM_OFFSET = 0.125D;
    private static final double SIGN_ARM_OFFSET = 0.22D;

    // Independent baked geometry: never render or modify the live animated arm parts.
    private ArmParts regularParts;
    private ArmParts slimParts;

    public FourArmLayer(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent) {
        super(parent);
    }

    private record ArmParts(ModelPart left, ModelPart right, ModelPart leftSleeve, ModelPart rightSleeve) {
        static ArmParts bake(boolean slim) {
            ModelPart root = Minecraft.getInstance().getEntityModels().bakeLayer(
                    slim ? ModelLayers.PLAYER_SLIM : ModelLayers.PLAYER);
            return new ArmParts(root.getChild("left_arm"), root.getChild("right_arm"),
                    root.getChild("left_sleeve"), root.getChild("right_sleeve"));
        }
    }

    private ArmParts parts(AbstractClientPlayer player) {
        if ("slim".equals(player.getModelName())) {
            if (slimParts == null) slimParts = ArmParts.bake(true);
            return slimParts;
        }
        if (regularParts == null) regularParts = ArmParts.bake(false);
        return regularParts;
    }

    private static void poseArm(ModelPart extra, ModelPart primary, boolean left, boolean sign) {
        extra.copyFrom(primary);
        extra.visible = true;
        extra.skipDraw = false;
        if (sign) {
            extra.xRot = (float) Math.toRadians(-79.0D);
            extra.yRot = (float) Math.toRadians(left ? 28.0D : -28.0D);
            extra.zRot = (float) Math.toRadians(left ? 5.0D : -5.0D);
        } else {
            extra.xRot -= FORWARD_TILT;
            extra.zRot += left ? -SPREAD_Z : SPREAD_Z;
        }
    }

    @Override
    public void render(PoseStack poseStack, MultiBufferSource buffers, int packedLight,
                       AbstractClientPlayer player, float limbSwing, float limbSwingAmount,
                       float partialTick, float ageInTicks, float netHeadYaw, float headPitch) {
        if (!hasPerfectBody(player) || player.isSpectator() || player.isInvisible()) return;

        PlayerModel<AbstractClientPlayer> model = getParentModel();
        ArmParts extra = parts(player);
        boolean sign = HwbVisuals.extraArmSign(player);
        ResourceLocation skin = getTextureLocation(player);

        poseArm(extra.left(), model.leftArm, true, sign);
        poseArm(extra.right(), model.rightArm, false, sign);
        // Match each sleeve to its own extra arm, not to the animated primary sleeve.
        extra.leftSleeve().copyFrom(extra.left());
        extra.rightSleeve().copyFrom(extra.right());
        extra.leftSleeve().visible = player.isModelPartShown(PlayerModelPart.LEFT_SLEEVE);
        extra.rightSleeve().visible = player.isModelPartShown(PlayerModelPart.RIGHT_SLEEVE);
        extra.leftSleeve().skipDraw = false;
        extra.rightSleeve().skipDraw = false;

        poseStack.pushPose();
        try {
            // Keep the two pairs physically separate even when their rotations approach each other.
            poseStack.translate(0.0D, sign ? SIGN_ARM_OFFSET : LOWER_ARM_OFFSET, 0.0D);
            VertexConsumer arms = buffers.getBuffer(RenderType.entityCutoutNoCull(skin));
            extra.left().render(poseStack, arms, packedLight, OverlayTexture.NO_OVERLAY);
            extra.right().render(poseStack, arms, packedLight, OverlayTexture.NO_OVERLAY);

            VertexConsumer sleeves = buffers.getBuffer(RenderType.entityTranslucent(skin));
            extra.leftSleeve().render(poseStack, sleeves, packedLight, OverlayTexture.NO_OVERLAY);
            extra.rightSleeve().render(poseStack, sleeves, packedLight, OverlayTexture.NO_OVERLAY);
        } finally {
            poseStack.popPose();
        }
    }

    private static boolean hasPerfectBody(AbstractClientPlayer player) {
        Minecraft mc = Minecraft.getInstance();
        Boolean synced = PerfectBodySync.MAP.get(player.getUUID());
        if (synced != null) return synced;
        return mc.player != null && player.getUUID().equals(mc.player.getUUID())
                && player.getPersistentData().getBoolean("perfect_body");
    }
}
