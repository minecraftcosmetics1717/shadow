package com.ghosts.abyss.client.combat;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderHandEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Blend from the vanilla first-person held position into a classic diagonal guard. */
@Mod.EventBusSubscriber(modid = "abyss", bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class ClassicBlockRenderer {
    // Camera-space guard target. Keep the tip clear of the middle of the screen.
    public static final float X = .30F, Y = -.37F, Z = -.86F;
    public static final float YAW = 24F, PITCH = -20F, ROLL = 42F;
    public static final float BLEND_STEP = .25F;
    private static LocalPlayer owner;
    private static ItemStack held = ItemStack.EMPTY;
    private static float previous, progress;
    private ClassicBlockRenderer() {}

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (p == null || !mc.options.getCameraType().isFirstPerson() || p != owner) {
            previous = progress = 0F;
            owner = p;
            held = p == null ? ItemStack.EMPTY : p.getMainHandItem();
            return;
        }
        if (p.getMainHandItem().getItem() != held.getItem() || p.isUsingItem()) {
            previous = progress = 0F;
            held = p.getMainHandItem();
            return;
        }
        previous = progress;
        boolean blocking = CombatAnimationPreview.isClassicWeaponBlocking(p);
        progress = Mth.clamp(progress + (blocking ? BLEND_STEP : -BLEND_STEP), 0F, 1F);
    }

    @SubscribeEvent
    public static void onRenderHand(RenderHandEvent event) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || player != owner || !mc.options.getCameraType().isFirstPerson()
                || event.getHand() != InteractionHand.MAIN_HAND || event.getItemStack().isEmpty()
                || player.isUsingItem() || event.getItemStack().getItem() != held.getItem()) return;
        boolean blocking = CombatAnimationPreview.isClassicWeaponBlocking(player);
        // Do not draw a lingering static item over an immediate attack animation.
        if (!blocking && event.getSwingProgress() > .001F) { previous = progress = 0F; return; }
        float t = Mth.clamp(Mth.lerp(event.getPartialTick(), previous, progress), 0F, 1F);
        t = t * t * (3F - 2F * t);
        if (t <= .001F) return;
        boolean left = player.getMainArm() == HumanoidArm.LEFT;
        float side = left ? -1F : 1F;
        ItemDisplayContext display = left ? ItemDisplayContext.FIRST_PERSON_LEFT_HAND : ItemDisplayContext.FIRST_PERSON_RIGHT_HAND;
        PoseStack pose = event.getPoseStack();
        event.setCanceled(true);
        pose.pushPose();
        try {
            // Vanilla's un-swung holding transform, blended into the guard.
            pose.translate(side * Mth.lerp(t, .56F, X),
                    Mth.lerp(t, -.52F, Y) - event.getEquipProgress() * .6F * (1F - t),
                    Mth.lerp(t, -.72F, Z));
            pose.mulPose(Axis.YP.rotationDegrees(side * YAW * t));
            pose.mulPose(Axis.XP.rotationDegrees(PITCH * t));
            pose.mulPose(Axis.ZP.rotationDegrees(side * ROLL * t));
            mc.getItemRenderer().renderStatic(player, event.getItemStack(), display, left, pose,
                    event.getMultiBufferSource(), player.level(), event.getPackedLight(),
                    OverlayTexture.NO_OVERLAY, player.getId() + display.ordinal());
        } finally { pose.popPose(); }
    }
}
