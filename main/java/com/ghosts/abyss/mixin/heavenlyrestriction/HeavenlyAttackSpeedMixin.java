package com.ghosts.abyss.mixin.heavenlyrestriction;

import com.ghosts.abyss.combat.CombatTraits;
import com.ghosts.abyss.heavenlyrestriction.HeavenlyRestriction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = CombatTraits.class, remap = false)
public abstract class HeavenlyAttackSpeedMixin {
    private static final int ABYSS_HEAVENLY_MIN_ATTACK_TICKS = 3;
    @Inject(method = "scaleDuration", at = @At("HEAD"), cancellable = true, remap = false)
    private static void abyss$fasterPhysicalAttacks(Player p, double ticks, CallbackInfoReturnable<Integer> cir) {
        if (!(p instanceof ServerPlayer) || !HeavenlyRestriction.full(p)) return;
        if (!Double.isFinite(ticks) || ticks <= 0D) ticks = CombatTraits.MAX_ATTACK_TICKS;
        cir.setReturnValue(Math.max(ABYSS_HEAVENLY_MIN_ATTACK_TICKS, Math.min(CombatTraits.MAX_ATTACK_TICKS,
                (int)Math.ceil(ticks / CombatTraits.speedMultiplier(p)))));
    }
}
