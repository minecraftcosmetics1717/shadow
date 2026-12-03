package com.ghosts.abyss.mixin;

import com.ghosts.abyss.domain.arena.DomainArenaService;
import com.ghosts.abyss.domain.core.DomainLifecycle;
import com.ghosts.abyss.domain.surehit.DomainNeutralization;
import com.ghosts.abyss.vessel.VesselGhostState;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import java.util.function.Predicate;

/** Prevent the hidden controller from being captured, evacuated or counted as a participant. */
public final class VesselGhostDomainMixin {
    private VesselGhostDomainMixin() {}
    private static final String QUERY = "Lnet/minecraft/server/level/ServerLevel;getEntitiesOfClass(Ljava/lang/Class;Lnet/minecraft/world/phys/AABB;Ljava/util/function/Predicate;)Ljava/util/List;";

    @Mixin(value = DomainLifecycle.class, remap = false)
    public static abstract class Lifecycle {
        @ModifyArg(method = {"hasLivingEntitiesInArena", "softAbort", "pullOthers"},
                at = @At(value = "INVOKE", target = QUERY, remap = true), index = 2, remap = false)
        private static Predicate<LivingEntity> abyss$skipController(Predicate<LivingEntity> original) {
            return original.and(entity -> !VesselGhostState.hidden(entity));
        }
    }

    @Mixin(value = DomainArenaService.class, remap = false)
    public static abstract class Arena {
        @ModifyArg(method = "evacuateArena",
                at = @At(value = "INVOKE", target = QUERY, remap = true), index = 2, remap = false)
        private static Predicate<LivingEntity> abyss$skipController(Predicate<LivingEntity> original) {
            return original.and(entity -> !VesselGhostState.hidden(entity));
        }
    }

    @Mixin(value = DomainNeutralization.class, remap = false)
    public static abstract class Neutralization {
        @ModifyArg(method = "refresh",
                at = @At(value = "INVOKE", target = QUERY, remap = true), index = 2, remap = false)
        private static Predicate<LivingEntity> abyss$skipController(Predicate<LivingEntity> original) {
            return original.and(entity -> !VesselGhostState.hidden(entity));
        }
    }
}
