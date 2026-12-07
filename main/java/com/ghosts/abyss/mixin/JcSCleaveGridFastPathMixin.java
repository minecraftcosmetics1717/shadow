package com.ghosts.abyss.mixin;

import com.ghosts.abyss.optimization.slash.CleaveGridFastPath;
import com.ghosts.abyss.optimization.slash.SlashBlockQueries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = "net.mcreator.jujutsucrafts.procedures.CleaveDestroyProcedure", remap = false)
public class JcSCleaveGridFastPathMixin {
    @Inject(method = "execute(Lnet/minecraft/world/level/LevelAccessor;DDDLnet/minecraft/world/entity/Entity;)V",
            at = @At("HEAD"), cancellable = true, require = 0, remap = false)
    private static void abyss$fastCleaveGrid(LevelAccessor world, double x, double y, double z,
                                             Entity entity, CallbackInfo ci) {
        if (entity == null || !(world instanceof ServerLevel level) || !SlashBlockQueries.safeThread(level)) return;
        if (CleaveGridFastPath.execute(level, entity)) ci.cancel();
    }
}
