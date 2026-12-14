package com.ghosts.abyss.mixin.dash;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.LevelAccessor;
import net.minecraftforge.eventbus.api.Event;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Both native callers ultimately enter this overload; NPCs retain their original dodge. */
@Mixin(targets="net.mcreator.jujutsucraft.procedures.WhenBackStepProcedure", remap=false)
public abstract class NativeBackstepMixin {
    @Inject(method="execute(Lnet/minecraftforge/eventbus/api/Event;Lnet/minecraft/world/level/LevelAccessor;Lnet/minecraft/world/entity/Entity;)V",
            at=@At("HEAD"), cancellable=true, remap=false)
    private static void abyss$replacePlayerBackstep(Event event, LevelAccessor world, Entity entity, CallbackInfo ci) {
        if(entity instanceof Player){entity.getPersistentData().putBoolean("PRESS_S",false);ci.cancel();}
    }
}
