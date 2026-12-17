package com.ghosts.abyss.mixin.domain;

import com.ghosts.abyss.domain.core.DomainInstance;
import com.ghosts.abyss.domain.core.AbyssDomainCast;
import net.minecraft.world.level.LevelAccessor;
import com.ghosts.abyss.domain.arena.DomainArenaService;
import com.ghosts.abyss.domain.clash.DomainClash;
import net.minecraft.server.level.ServerLevel;
import java.util.UUID;
import com.ghosts.abyss.domain.core.DomainLifecycle;
import com.ghosts.abyss.domain.expansion.DomainCastWarning;
import com.ghosts.abyss.domain.open.OpeningDomainClash;
import com.ghosts.abyss.domain.surehit.DomainSureHit;
import com.ghosts.abyss.technique.TechniqueCooldownManager;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = DomainCastWarning.class, remap = false)
public abstract class OpeningDomainClashMixin {
    @Inject(method = "charging", at = @At("TAIL"), remap = false)
    private static void abyss$observeCharge(LivingEntity caster, double domainId, CallbackInfo ci) {
        OpeningDomainClash.observe(caster, domainId);
    }

    @Mixin(value = AbyssDomainCast.class, remap = false)
    public static abstract class PaidHold {
        @Inject(method = "tickCustomDomain", at = @At("RETURN"), remap = false)
        private static void abyss$keepPaidCastBusy(LevelAccessor world, LivingEntity caster,
                                                    double domainId, CallbackInfo ci) {
            OpeningDomainClash.keepPaidCast(caster, domainId);
        }
    }

    @Mixin(value = DomainLifecycle.class, priority = 1100, remap = false)
    public static abstract class Lifecycle {
        @Inject(method = "startAbyssDomain", at = @At("HEAD"), cancellable = true, remap = false)
        private static void abyss$reservePaidCast(LivingEntity caster, double domainId, Vec3 center,
                                                   double catchRadius, CallbackInfo ci) {
            if (OpeningDomainClash.reserve(caster, domainId, center, catchRadius)) ci.cancel();
        }
        @Redirect(method = "endByOwnerId", at = @At(value = "INVOKE", target = "Lcom/ghosts/abyss/technique/TechniqueCooldownManager;startPostDomainCooldown(Lnet/minecraft/world/entity/LivingEntity;)V"), remap = false)
        private static void abyss$preserveWinner(LivingEntity caster) {
            if (!OpeningDomainClash.convertingWinner(caster)) TechniqueCooldownManager.startPostDomainCooldown(caster);
        }
    }

    @Mixin(value = DomainSureHit.class, remap = false)
    public static abstract class SureHit {
        @Redirect(method = "tick", at = @At(value = "INVOKE", target = "Lcom/ghosts/abyss/domain/clash/DomainClash;findActiveDomainInArena(Lnet/minecraft/server/level/ServerLevel;Lcom/ghosts/abyss/domain/core/DomainInstance;Ljava/util/UUID;)Lnet/minecraft/world/entity/LivingEntity;"), remap = false)
        private static LivingEntity abyss$keepSureHitsOff(ServerLevel level, DomainInstance inst, UUID excluding) {
            LivingEntity opponent = DomainClash.findActiveDomainInArena(level, inst, excluding);
            // Only this dispatcher's non-null check is affected. Preserve its normal
            // clash cleanup and the decoration updates above the check.
            return opponent == null && OpeningDomainClash.suppressSureHit(inst)
                    ? DomainArenaService.findLivingIn(level, inst.ownerId) : opponent;
        }
    }
}
