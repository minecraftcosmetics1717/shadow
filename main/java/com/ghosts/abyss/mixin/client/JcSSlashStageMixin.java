package com.ghosts.abyss.mixin.client;

import net.minecraftforge.client.event.RenderLevelStageEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** These two JC-S renderers only draw at AFTER_PARTICLES. Skip their redundant sky pass. */
@Pseudo
@Mixin(targets = {
        "net.mcreator.jujutsucrafts.procedures.RenderDismantleProcedure",
        "net.mcreator.jujutsucrafts.procedures.RenderDismantle2Procedure"
}, remap = false)
public abstract class JcSSlashStageMixin {
    @Inject(method = "renderLevel(Lnet/minecraftforge/client/event/RenderLevelStageEvent;)V",
            at = @At("HEAD"), cancellable = true, require = 0, remap = false)
    private static void abyss$skipUnusedStage(RenderLevelStageEvent event, CallbackInfo ci) {
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_SKY) ci.cancel();
    }
}
