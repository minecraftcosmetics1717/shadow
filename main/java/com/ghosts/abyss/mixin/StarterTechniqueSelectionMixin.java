package com.ghosts.abyss.mixin;

import com.ghosts.abyss.ability.AbilityScanHandler;
import com.ghosts.abyss.technique.TechniqueIds;
import net.mcreator.jujutsucraft.network.JujutsucraftModVariables;
import net.mcreator.jujutsucraft.procedures.TechniqueDecideProcedure;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** No-innate-technique starter has only the universal Attack skill. */
@Pseudo
@Mixin(targets = "net.mcreator.jujutsucraft.procedures.KeyChangeTechniqueOnKeyPressedProcedure", remap = false)
public abstract class StarterTechniqueSelectionMixin {
    @Inject(method = "execute", at = @At("HEAD"), cancellable = true, remap = false)
    private static void abyss$starterSelection(LevelAccessor world, double x, double y, double z,
                                               Entity entity, CallbackInfo ci) {
        if (!(entity instanceof Player)) return;
        var vars = entity.getCapability(JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY).orElse(null);
        if (vars == null) return;
        double ct = vars.SecondTechnique ? vars.PlayerCurseTechnique2 : vars.PlayerCurseTechnique;
        if (ct != TechniqueIds.NO_INNATE_TECHNIQUE) return;
        if (!AbilityScanHandler.isPermissive() || vars.PlayerSelectCurseTechnique == 0D) {
            TechniqueDecideProcedure.execute(entity, false, true, 0D, TechniqueIds.NO_INNATE_TECHNIQUE,
                    0D, Component.translatable("jujutsu.technique.attack1").getString());
        }
        ci.cancel();
    }
}
