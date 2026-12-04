package com.ghosts.abyss.mixin;

import com.ghosts.abyss.blood.AbyssPiercingBlood;
import com.ghosts.abyss.vessel.VesselAwakening;
import com.ghosts.abyss.vessel.VesselPossession;
import com.ghosts.abyss.vessel.YujiProgression;
import com.ghosts.abyss.vessel.YujiShrineMoves;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets = "net.mcreator.jujutsucrafts.procedures.ItadoriSkillProcedure", remap = false)
public abstract class YujiAddonExecutionMixin {
    @Inject(method = "execute", at = @At("HEAD"), cancellable = true, remap = false, require = 0)
    private static void abyss$gate(LevelAccessor world, double x, double y, double z, LivingEntity entity,
                                    int skill, CallbackInfoReturnable<Boolean> cir) {
        if (!(entity instanceof ServerPlayer player) || skill < 2103 || skill >= 2120) return;
        if (VesselPossession.isActive(player) || !YujiProgression.allowed(player, skill - 2100)) {
            VesselAwakening.clearCast(player);
            cir.setReturnValue(true);
        } else if (YujiShrineMoves.execute(world, x, y, z, player, skill)) {
            cir.setReturnValue(true);
        } else if (skill == AbyssPiercingBlood.YUJI_SKILL) {
            // Neither the original release attack nor the Modulo homing attack runs for 2113.
            AbyssPiercingBlood.execute(world, x, y, z, player);
            cir.setReturnValue(true);
        }
    }
}
