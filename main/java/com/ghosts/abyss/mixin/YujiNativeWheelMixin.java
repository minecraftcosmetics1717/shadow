package com.ghosts.abyss.mixin;

import com.ghosts.abyss.vessel.YujiProgression;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "net.mcreator.jujutsucraft.procedures.KeyChangeTechniqueOnKeyPressed3Procedure", priority = 20000, remap = false)
public abstract class YujiNativeWheelMixin {
    @Inject(method = "execute", at = @At("HEAD"), cancellable = true, remap = false)
    private static void abyss$wheel(LevelAccessor world, double x, double y, double z, Entity entity,
                                    double ct, double slot, CallbackInfo ci) {
        if (entity instanceof ServerPlayer player && ct == 21D) {
            YujiProgression.selectNative(player, (int) slot);
            ci.cancel();
        }
    }
}
