package com.ghosts.abyss.mixin;

import com.ghosts.abyss.vessel.VesselAwakening;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LevelAccessor;
import net.minecraftforge.eventbus.api.Event;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Stop the old fame/forced-level Modulo unlock, including the advancement listener. */
@Pseudo
@Mixin(targets = "net.mcreator.jujutsucrafts.procedures.GrantItadoriProcedure", remap = false)
public abstract class YujiDisableModuloGrantMixin {
    @Inject(method = "execute(Lnet/minecraftforge/eventbus/api/Event;Lnet/minecraft/world/level/LevelAccessor;Lnet/minecraft/world/entity/Entity;)V", at = @At("HEAD"), cancellable = true, remap = false, require = 0)
    private static void abyss$stopOldGrant(Event event, LevelAccessor world, Entity entity, CallbackInfo ci) {
        if (entity instanceof ServerPlayer player && VesselAwakening.isItadori(player)) ci.cancel();
    }
}
