package com.ghosts.abyss.mixin.client;

import com.ghosts.abyss.ishigori.beam.DischargeBeamEntity;
import com.ghosts.abyss.ishigori.beam.MultipleDischargeEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Scale actual mouse-look deltas, without touching the saved sensitivity option. */
@Mixin(Entity.class)
public abstract class DischargeBeamTurnMixin {
    @ModifyVariable(method = "turn(DD)V", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private double abyss$slowDischargeYaw(double value) {
        return value * abyss$dischargeTurnScale();
    }

    @ModifyVariable(method = "turn(DD)V", at = @At("HEAD"), argsOnly = true, ordinal = 1)
    private double abyss$slowDischargePitch(double value) {
        return value * abyss$dischargeTurnScale();
    }

    @Unique
    private double abyss$dischargeTurnScale() {
        Minecraft mc = Minecraft.getInstance();
        var player = mc.player;
        if (player == null || (Object) this != player || mc.getCameraEntity() != player) return 1D;
        double scale = 1D;
        for (DischargeBeamEntity beam : player.level().getEntitiesOfClass(DischargeBeamEntity.class,
                player.getBoundingBox().inflate(3D), e -> e.isOwnedBy(player) && !e.isRemoved())) {
            double charge = Math.max(0D, Math.min(1D, (beam.beamRadius() - .225D) / (1.5D - .225D)));
            scale = Math.min(scale, .60D - .35D * charge);
        }
        for (MultipleDischargeEntity beam : player.level().getEntitiesOfClass(MultipleDischargeEntity.class,
                player.getBoundingBox().inflate(12D), e -> e.isOwnedBy(player) && !e.isRemoved() && e.isLaunching())) {
            scale = Math.min(scale, .60D - .35D * beam.charge());
        }
        return scale;
    }
}
