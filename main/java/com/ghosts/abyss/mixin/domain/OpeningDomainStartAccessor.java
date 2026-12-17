package com.ghosts.abyss.mixin.domain;

import com.ghosts.abyss.domain.open.OpenDomainLifecycle;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;
import java.util.UUID;

@Mixin(value = OpenDomainLifecycle.class, remap = false)
public interface OpeningDomainStartAccessor {
    /** Reuse the real lifecycle once a previously paid opening can safely establish. */
    @Invoker("startInternal")
    static boolean abyss$startPaid(LivingEntity caster, UUID controllerId) {
        throw new AssertionError("Mixin invoker was not applied");
    }
}
