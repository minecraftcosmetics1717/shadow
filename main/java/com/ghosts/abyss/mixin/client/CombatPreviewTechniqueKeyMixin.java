package com.ghosts.abyss.mixin.client;

import com.ghosts.abyss.client.combat.CombatAnimationPreview;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Only the opt-in preview intercepts JC's Start Technique input. */
@Pseudo
@Mixin(targets = "net.mcreator.jujutsucraft.init.JujutsucraftModKeyMappings$2", remap = false)
public abstract class CombatPreviewTechniqueKeyMixin {
    @Shadow(remap = false) private boolean isDownOld;

    // Native override is named setDown in a mapped development environment and
    // m_7249_ in the Forge SRG runtime. Only one is present in a given environment.
    @Inject(method = {"setDown(Z)V", "m_7249_(Z)V"}, at = @At("HEAD"),
            cancellable = true, remap = false, require = 1)
    private void abyss$previewTechniqueKey(boolean down, CallbackInfo ci) {
        if (CombatAnimationPreview.handleTechniqueKey(down, isDownOld)) ci.cancel();
    }
}
