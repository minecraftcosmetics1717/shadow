package com.ghosts.abyss.mixin;

import com.ghosts.abyss.soul.SoulDamage;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LevelAccessor;
import net.minecraftforge.eventbus.api.Event;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** JC otherwise processes attacker-attributed soul damage as a new ordinary attack. */
@Mixin(targets = "net.mcreator.jujutsucraft.procedures.WhenEntityAttacked2Procedure", remap = false)
public abstract class SoulDamageNativeCombatMixin {
    @Inject(method = "execute(Lnet/minecraftforge/eventbus/api/Event;Lnet/minecraft/world/level/LevelAccessor;Lnet/minecraft/world/damagesource/DamageSource;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/entity/Entity;D)V",
            at = @At("HEAD"), cancellable = true, remap = false)
    private static void abyss$preserveSoulDamage(Event event, LevelAccessor world, DamageSource source,
                                                Entity target, Entity directSource, Entity attacker,
                                                double amount, CallbackInfo ci) {
        if (source != null && SoulDamage.isSoulDamage(source)) ci.cancel();
    }
}
