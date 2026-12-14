package com.ghosts.abyss.mixin.client;

import com.ghosts.abyss.client.combat.chain.ChainVisuals;
import com.ghosts.abyss.client.combat.chain.NpcChainVisuals;
import com.ghosts.abyss.combat.chain.ChainNetwork;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Reuse the player's actual link mesh and spear renderer without invoking PlayerAnimator on mobs. */
@Mixin(value=ChainVisuals.class,remap=false)
public abstract class NpcChainVisualMixin {
    @Inject(method="receive",at=@At("HEAD"),cancellable=true,remap=false)
    private static void abyss$receiveNpcChain(ChainNetwork.Pose pose,CallbackInfo ci){
        if(NpcChainVisuals.receive(pose))ci.cancel();
    }
    @Inject(method="isDeployed",at=@At("HEAD"),cancellable=true,remap=false)
    private static void abyss$hideDuplicateTip(ItemStack stack,CallbackInfoReturnable<Boolean> cir){
        if(NpcChainVisuals.isDeployed(stack))cir.setReturnValue(true);
    }
}
