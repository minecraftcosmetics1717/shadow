package com.ghosts.abyss.mixin;

import com.ghosts.abyss.soul.SoulPhysicalHits;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LevelAccessor;
import net.minecraftforge.eventbus.api.Event;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Capture the original hit kind before JC replaces it with its general combat source. */
@Mixin(targets = "net.mcreator.jujutsucraft.procedures.WhenEntityAttacked2Procedure", remap = false)
public abstract class SoulPhysicalHitMixin {
    @Redirect(method = "execute(Lnet/minecraftforge/eventbus/api/Event;Lnet/minecraft/world/level/LevelAccessor;Lnet/minecraft/world/damagesource/DamageSource;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/entity/Entity;D)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;hurt(Lnet/minecraft/world/damagesource/DamageSource;F)Z", remap = true),
            remap = false)
    private static boolean abyss$physicalHit(Entity recipient, DamageSource converted, float damage,
                                             Event event, LevelAccessor world, DamageSource original,
                                             Entity target, Entity directSource, Entity attacker, double originalAmount) {
        return SoulPhysicalHits.applyNativeHit(recipient, converted, damage, original, target, attacker);
    }
}
