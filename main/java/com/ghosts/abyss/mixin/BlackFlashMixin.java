package com.ghosts.abyss.mixin;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Pseudo
@Mixin(targets = "net.mcreator.jujutsucraft.procedures.RangeAttackProcedure", remap = false)
public class BlackFlashMixin {
    // The inspected JC RangeAttack has one Math.random() call: the native BF roll.
    // Limit the redirect to that call and avoid state leaking across nested attacks.
    @Redirect(method = "execute", at = @At(value = "INVOKE", target = "Ljava/lang/Math;random()D", ordinal = 0), remap = false)
    private static double abyss$disableRandomBlackFlash(LevelAccessor world, double x, double y, double z, Entity entity) {
        return entity instanceof Player ? 0.0D : Math.random();
    }
}
