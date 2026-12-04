package com.ghosts.abyss.mixin;

import com.ghosts.abyss.vessel.VesselAwakening;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Optional target: JJSK handles 2107 before JC's normal Itadori dispatcher. */
@Pseudo
@Mixin(targets = "net.mcreator.jujutsucrafts.procedures.AttackBlackFlashProcedure", remap = false)
public abstract class JjskVesselBlackFlashMixin {
    @Inject(method = "execute", at = @At("HEAD"), cancellable = true, remap = false, require = 0)
    private static void abyss$disable(LevelAccessor world, double x, double y, double z, Entity entity, CallbackInfo ci) {
        if (entity instanceof ServerPlayer player && player.getPersistentData().getDouble("skill") == 2107) {
            VesselAwakening.clearCast(player);
            ci.cancel();
        }
    }
}
