package com.ghosts.abyss.mixin.client;

import com.ghosts.abyss.optimization.slash.AreaSlashBatchRenderer;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Replace JC-S's 250 immediate draws per area emitter with two texture batches. */
@Pseudo
@Mixin(targets = "net.mcreator.jujutsucrafts.procedures.RenderSlashProcedure", remap = false)
public abstract class JcSAreaSlashBatchMixin {
    @Inject(method = "renderLevel(Lnet/minecraftforge/client/event/RenderLevelStageEvent;)V",
            at = @At("HEAD"), cancellable = true, require = 0, remap = false)
    private static void abyss$batchAreaSlashes(RenderLevelStageEvent event, CallbackInfo ci) {
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_SKY) {
            ci.cancel();
        } else if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_PARTICLES
                && AreaSlashBatchRenderer.render(event)) {
            ci.cancel();
        }
    }
}
