package com.ghosts.abyss.mixin;

import com.ghosts.abyss.blood.AbyssPiercingBlood;
import com.ghosts.abyss.vessel.VesselAwakening;
import com.ghosts.abyss.vessel.VesselPossession;
import com.ghosts.abyss.vessel.YujiProgression;
import com.ghosts.abyss.vessel.YujiShrineMoves;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = "net.mcreator.jujutsucraft.procedures.CursedTechniqueItadoriProcedure", priority = 20000, remap = false)
public abstract class VesselNativeExecutionMixin {
    @Inject(method = "execute", at = @At("HEAD"), cancellable = true, remap = false)
    private static void abyss$gate(LevelAccessor world, double x, double y, double z, Entity entity, CallbackInfo ci) {
        if (!(entity instanceof ServerPlayer player)) return;
        int skill = (int) Math.round(player.getPersistentData().getDouble("skill"));
        if (skill == 2119) {
            VesselPossession.tickActivation(player);
            ci.cancel();
            return;
        }
        if (VesselPossession.isActive(player) || (skill >= 2103 && skill < 2120
                && !YujiProgression.allowed(player, skill - 2100))) {
            VesselAwakening.clearCast(player);
            ci.cancel();
        } else if (skill == AbyssPiercingBlood.YUJI_SKILL) {
            // The shared server tick owns this move; never run the native release attack.
            AbyssPiercingBlood.execute(world, x, y, z, player);
            ci.cancel();
        } else if (YujiShrineMoves.execute(world, x, y, z, player, skill)) {
            ci.cancel();
        }
    }
}
