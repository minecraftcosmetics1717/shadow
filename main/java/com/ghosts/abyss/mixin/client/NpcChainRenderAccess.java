package com.ghosts.abyss.mixin.client;

import com.ghosts.abyss.client.combat.chain.ChainVisuals;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Static accessor mixin, kept separate from injection mixins for Mixin's accessor postprocessor. */
@Mixin(value=ChainVisuals.class,remap=false)
public interface NpcChainRenderAccess {
    @Accessor(value="BUFFERS",remap=false)
    static MultiBufferSource.BufferSource abyss$buffers(){throw new AssertionError();}
    @Invoker(value="drawLink",remap=false)
    static void abyss$drawLink(VertexConsumer out,PoseStack.Pose pose,Vec3 camera,Vec3 center,Vec3 direction,boolean flip,int light){throw new AssertionError();}
    @Invoker(value="drawSpear",remap=false)
    static void abyss$drawSpear(PoseStack pose,Vec3 camera,Vec3 anchor,Vec3 end){throw new AssertionError();}
}
