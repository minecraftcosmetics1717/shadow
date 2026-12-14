package com.ghosts.abyss.mixin;

import com.ghosts.abyss.blood.AbyssPiercingBlood;
import com.ghosts.abyss.reinforcement.CeEfficiency;
import net.mcreator.jujutsucraft.network.JujutsucraftModVariables;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Existing native activation redirect, extended to avoid competing field redirects.
 * PB remains free here because its own charge is handled separately. */
@Mixin(targets = "net.mcreator.jujutsucraft.procedures.StartCursedTechniqueProcedure", remap = false)
public class PiercingBloodCostMixin {
    @Redirect(method = "execute", at = @At(value = "FIELD",
            target = "Lnet/mcreator/jujutsucraft/network/JujutsucraftModVariables$PlayerVariables;PlayerSelectCurseTechniqueCost:D",
            opcode = 180), remap = false)
    private static double abyss$replaceInitialCost(JujutsucraftModVariables.PlayerVariables vars,
            LevelAccessor world, double x, double y, double z, Entity entity) {
        double technique = vars.SecondTechnique ? vars.PlayerCurseTechnique2 : vars.PlayerCurseTechnique;
        double skill = technique * 100.0D + vars.PlayerSelectCurseTechnique;
        if (AbyssPiercingBlood.supportsSkill((int) skill)) return 0.0D;
        // JC's selected cost already includes Six Eyes/Sukuna. DomainActivationCostMixin
        // temporarily sets this field to zero for separately paid Abyss domains.
        return CeEfficiency.cost(entity, vars.PlayerSelectCurseTechniqueCost);
    }
}
