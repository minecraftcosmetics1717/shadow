package com.ghosts.abyss.mixin.dash;

import com.ghosts.abyss.movement.dash.DashLandingGuard;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LevelAccessor;
import net.minecraftforge.eventbus.api.Event;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

/** Keep the original fall event, fall immunity and real landing effects. */
@Mixin(targets = "net.mcreator.jujutsucraft.procedures.WhenEntityFallProcedure", remap = false)
public abstract class DashLandingEffectMixin {
    // JC computes distance_power = distance - 8.0 before its ground damage, sound and particle branch.
    // Both the Forge event and explicit calls use this private overload.
    @ModifyConstant(method = "execute(Lnet/minecraftforge/eventbus/api/Event;Lnet/minecraft/world/level/LevelAccessor;Lnet/minecraft/world/entity/Entity;D)V",
            constant = @Constant(doubleValue = 8.0D, ordinal = 0), require = 0, remap = false)
    private static double abyss$dashImpactThreshold(double original, Event event, LevelAccessor world,
            Entity entity, double distance) {
        return DashLandingGuard.impactThreshold(entity, distance, original);
    }
}
