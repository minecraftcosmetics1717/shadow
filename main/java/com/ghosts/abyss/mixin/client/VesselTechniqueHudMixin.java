package com.ghosts.abyss.mixin.client;

import com.ghosts.abyss.client.VesselRenderContext;
import net.mcreator.jujutsucraft.network.JujutsucraftModVariables;
import net.mcreator.jujutsucraft.procedures.OverlayHaveTechniqueProcedure;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = OverlayHaveTechniqueProcedure.class, remap = false)
public abstract class VesselTechniqueHudMixin {
    @Inject(method = "execute", at = @At("HEAD"), cancellable = true, remap = false)
    private static void abyss$showPossessionTechniqueHud(Entity entity, CallbackInfoReturnable<Boolean> cir) {
        if (entity == null || VesselRenderContext.hudBody() == null || !VesselRenderContext.isLocal(entity)) {
            return;
        }
        JujutsucraftModVariables.PlayerVariables vars = entity.getCapability(
                JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY, null
        ).orElse(new JujutsucraftModVariables.PlayerVariables());
        cir.setReturnValue(vars.PlayerCurseTechnique != 0.0D);
    }
}
