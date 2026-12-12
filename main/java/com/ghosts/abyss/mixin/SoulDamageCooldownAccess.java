package com.ghosts.abyss.mixin;

import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Preserve vanilla's damage comparison when applying a separate soul component. */
@Mixin(LivingEntity.class)
public interface SoulDamageCooldownAccess {
    @Accessor("lastHurt")
    float abyss$getLastHurt();

    @Accessor("lastHurt")
    void abyss$setLastHurt(float amount);
}
