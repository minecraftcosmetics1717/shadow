package com.ghosts.abyss.mixin.domain;

import com.ghosts.abyss.domain.core.AbyssDomainCast;
import com.ghosts.abyss.domain.core.DomainLifecycle;
import com.ghosts.abyss.domain.open.OpenDomainDominance;
import com.ghosts.abyss.domain.open.OpenDomainLifecycle;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.UUID;

/** Preserve the existing open Shrine implementation and register only real successful sessions. */
@Mixin(value = OpenDomainLifecycle.class, remap = false)
public abstract class OpenDomainDominanceMixin {
    @Inject(method = "startInternal", at = @At("RETURN"), remap = false)
    private static void abyss$registerTerritory(LivingEntity caster, UUID controllerId,
                                                 CallbackInfoReturnable<Boolean> cir) {
        if (cir.getReturnValueZ()) OpenDomainDominance.established(caster);
    }

    @Inject(method = "overlapsDomain", at = @At("HEAD"), cancellable = true, remap = false)
    private static void abyss$closedBarriersDoNotEndVesselShrine(UUID self, ResourceKey<Level> dimension,
                                                                 Vec3 center, CallbackInfoReturnable<Boolean> cir) {
        // Preserve the existing vessel exclusion against OTHER established open
        // domains; a closed shell is now something Shrine destroys, not a reason
        // to reject or cancel its own session.
        cir.setReturnValue(OpenDomainDominance.overlapsOpen(self, dimension, center, OpenDomainLifecycle.RADIUS));
    }

    @Mixin(value = DomainLifecycle.class, remap = false)
    public static abstract class ClosedStart {
        @Inject(method = "startAbyssDomain", at = @At("HEAD"), cancellable = true, remap = false)
        private static void abyss$rejectCustomClosed(LivingEntity owner, double skillDomain,
                                                     Vec3 overCenter, double catchRadius, CallbackInfo ci) {
            if (OpenDomainDominance.rejectsClosed(owner, skillDomain, overCenter, AbyssDomainCast.OVERWORLD_RADIUS)) {
                OpenDomainDominance.rejectClosed(owner);
                ci.cancel();
            }
        }

        @Inject(method = "tryStart", at = @At("HEAD"), cancellable = true, remap = false)
        private static void abyss$rejectNativeClosed(LivingEntity owner, CallbackInfo ci) {
            var d = owner.getPersistentData();
            if (d.getBoolean("abyss_domain_handled") || d.getBoolean("abyss_domain_transferring")) return;
            double id = d.getDouble("skill_domain");
            if (id == 0D) id = d.getDouble("select");
            Vec3 center = new Vec3(d.getDouble("x_pos_doma"), d.getDouble("y_pos_doma"), d.getDouble("z_pos_doma"));
            // Native tryStart waits for the center; mirror that behavior.
            if (center.lengthSqr() == 0D) return;
            if (OpenDomainDominance.rejectsClosed(owner, id, center, AbyssDomainCast.OVERWORLD_RADIUS)) {
                OpenDomainDominance.rejectClosed(owner);
                ci.cancel();
            }
        }
    }
}
