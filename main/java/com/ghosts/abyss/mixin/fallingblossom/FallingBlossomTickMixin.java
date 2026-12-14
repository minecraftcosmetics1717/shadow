package com.ghosts.abyss.mixin.fallingblossom;

import com.ghosts.abyss.domain.surehit.FallingBlossomController;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets="net.mcreator.jujutsucraft.procedures.FallingBlossomEmotionOnEffectActiveTickProcedure",remap=false)
public abstract class FallingBlossomTickMixin {
    @Inject(method="execute(Lnet/minecraft/world/level/LevelAccessor;Lnet/minecraft/world/entity/Entity;)V",at=@At("HEAD"),cancellable=true,remap=false)
    private static void abyss$playerTick(LevelAccessor world,Entity entity,CallbackInfo ci){
        if(entity instanceof Player){if(entity instanceof ServerPlayer p)FallingBlossomController.tick(p);ci.cancel();}
    }
}
