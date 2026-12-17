package com.ghosts.abyss.mixin.domain;

import com.ghosts.abyss.domain.core.AbyssDomainCast;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(value = AbyssDomainCast.class, remap = false)
public interface OpeningDomainCastAccessor {
    /** Run the same final charge/CE/commit logic as the ordinary domain cast. */
    @Invoker("tickCustomDomain")
    static void abyss$finishCounter(LevelAccessor world, LivingEntity caster, double domainId) {
        throw new AssertionError("Mixin invoker was not applied");
    }
}
