package com.ghosts.abyss.mixin.client;

import com.ghosts.abyss.heavenlyrestriction.HeavenlyRestriction;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.mcreator.jujutsucraft.init.JujutsucraftModMobEffects;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArgs;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.spongepowered.asm.mixin.injection.invoke.arg.Args;

/** Translucent base player skin only. Equipment, held items, nameplates and true invisibility stay native. */
@Mixin(LivingEntityRenderer.class)
public abstract class HeavenlyRestrictionRenderMixin extends EntityRenderer<LivingEntity> {
    @Unique private static final float ABYSS_HEAVENLY_OPACITY = .50F;
    protected HeavenlyRestrictionRenderMixin(EntityRendererProvider.Context context) { super(context); }
    @Unique private static boolean abyss$translucent(LivingEntity entity) {
        if (!(entity instanceof Player p) || p.isInvisible()) return false;
        // The physical-gifted effect is tracked by vanilla even on remote players.
        // The local player's capability can additionally verify the full restriction.
        if (p == Minecraft.getInstance().player) return HeavenlyRestriction.full(p);
        var effect = p.getEffect(JujutsucraftModMobEffects.PHYSICAL_GIFTED_EFFECT.get());
        return effect != null && effect.getAmplifier() >= 4;
    }
    @Inject(method = "getRenderType", at = @At("HEAD"), cancellable = true)
    private void abyss$chooseTranslucentType(LivingEntity entity, boolean visible, boolean translucent,
                                            boolean glowing, CallbackInfoReturnable<RenderType> cir) {
        if (visible && abyss$translucent(entity)) cir.setReturnValue(RenderType.entityTranslucent(getTextureLocation(entity)));
    }
    @ModifyArgs(method = "render(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/model/EntityModel;renderToBuffer(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;IIFFFF)V"))
    private void abyss$skinOpacity(Args args, LivingEntity entity, float yaw, float partialTick,
                                    PoseStack pose, MultiBufferSource buffers, int packedLight) {
        if (abyss$translucent(entity)) args.set(7, ((Float)args.get(7)) * ABYSS_HEAVENLY_OPACITY);
    }
}
