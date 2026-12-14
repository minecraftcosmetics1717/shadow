package com.ghosts.abyss.mixin;

import com.ghosts.abyss.combat.CombatTraits;
import com.ghosts.abyss.grade.GradeHealthCalculator;
import com.ghosts.abyss.reinforcement.ReinforcementData;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Health is earned only through reinforcement; swing upgrades multiply existing timing. */
public final class ReinforcementStatsMixin {
    private ReinforcementStatsMixin() {}
    @Mixin(value=GradeHealthCalculator.class, remap=false)
    public static abstract class Health {
        @Inject(method="calculateBonus", at=@At("HEAD"), cancellable=true, remap=false)
        private static void abyss$reinforcedHealth(ServerPlayer player, CallbackInfoReturnable<Double> cir) {
            cir.setReturnValue(ReinforcementData.healthBonus(player));
        }
    }
    @Mixin(value=CombatTraits.class, remap=false)
    public static abstract class Swing {
        @Inject(method="speedMultiplier", at=@At("RETURN"), cancellable=true, remap=false)
        private static void abyss$reinforcedSwing(Player player, CallbackInfoReturnable<Double> cir) {
            if (player instanceof ServerPlayer serverPlayer)
                cir.setReturnValue(cir.getReturnValue() * ReinforcementData.attackSpeedMultiplier(serverPlayer));
        }
    }
}
