package com.ghosts.abyss.mixin;

import net.mcreator.jujutsucraft.procedures.PlayerPhysicalAbilityProcedure;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Replace JC's periodic generic magic cooldown with Abyss's skill-specific
 * weather gate. This does NOT change actual entity wetness or blood projectiles. */
@Mixin(value = PlayerPhysicalAbilityProcedure.class, remap = false)
public abstract class BloodWeatherCooldownMixin {
    @Redirect(
            method = "execute(Lnet/minecraftforge/eventbus/api/Event;Lnet/minecraft/world/entity/Entity;)V",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/world/entity/Entity;m_20071_()Z",
                    remap = false),
            require = 1, allow = 1, remap = false
    )
    private static boolean abyss$skipGenericWetCooldown(Entity entity) {
        return !(entity instanceof ServerPlayer) && entity.isInWaterOrRain();
    }
}
