package com.ghosts.abyss.mixin;

import net.mcreator.jujutsucraft.network.JujutsucraftModVariables;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Slot 2119 is an ordinary cursed technique, not a physical or passive skill. */
@Mixin(targets = "net.mcreator.jujutsucraft.procedures.TechniqueDecideProcedure", remap = false)
public abstract class VesselPossessionDisplayMixin {
    @Inject(method = "execute", at = @At("RETURN"), remap = false)
    private static void abyss$possessionIcon(Entity entity, boolean passive, boolean physical,
                                             double cost, double playerCT, double playerSelect,
                                             String name, CallbackInfo ci) {
        if (!(entity instanceof Player) || playerCT != 21.0D || playerSelect != 19.0D) return;
        var vars = entity.getCapability(JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY).orElse(null);
        if (vars == null || (!vars.PhysicalAttack && !vars.PassiveTechnique)) return;
        vars.PhysicalAttack = false;
        vars.PassiveTechnique = false;
        vars.syncPlayerVariables(entity);
    }
}
