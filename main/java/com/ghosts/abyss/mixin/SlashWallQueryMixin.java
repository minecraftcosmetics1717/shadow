package com.ghosts.abyss.mixin;

import com.ghosts.abyss.optimization.slash.SlashBlockQueries;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets = "net.mcreator.jujutsucraft.procedures.ProjectileSlashInsideWallProcedure", remap = false)
public class SlashWallQueryMixin {
    @Inject(method = "execute(Lnet/minecraft/world/level/LevelAccessor;DDDLnet/minecraft/world/entity/Entity;Z)Z",
            at = @At("HEAD"), cancellable = true, require = 0, remap = false)
    private static void abyss$fastWallQuery(LevelAccessor world, double x, double y, double z,
                                            Entity entity, boolean vertical, CallbackInfoReturnable<Boolean> cir) {
        if (!(world instanceof Level level) || !SlashBlockQueries.safeThread(level)
                || !SlashBlockQueries.isSlash(entity)) return;
        Boolean hit = SlashBlockQueries.insideWall(level, x, y, z, entity, vertical);
        if (hit != null) cir.setReturnValue(hit);
    }
}
