package com.ghosts.abyss.mixin;

import net.mcreator.jujutsucraft.procedures.ChangeTechniqueTestProcedure;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Player validation belongs to JC/Abyss. Preserve the original JJSK path for nonplayers. */
@Pseudo
@Mixin(targets = "net.mcreator.jujutsucrafts.procedures.ChangeTechniqueProcedure", priority = 20000, remap = false)
public abstract class JjskPlayerValidationBypassMixin {
    @Inject(method = "execute(Lnet/minecraft/world/level/LevelAccessor;DDDLnet/minecraft/world/entity/Entity;DD)Z",
            at = @At("HEAD"), cancellable = true, remap = false, require = 1)
    private static void abyss$nativePlayerValidation(LevelAccessor world, double x, double y, double z,
                                                    Entity entity, double ct, double slot,
                                                    CallbackInfoReturnable<Boolean> cir) {
        if (!(entity instanceof Player)) return;
        cir.setReturnValue(ChangeTechniqueTestProcedure.execute(world, x, y, z, entity, ct, slot));
    }
}
