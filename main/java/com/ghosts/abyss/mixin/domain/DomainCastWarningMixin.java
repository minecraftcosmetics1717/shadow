package com.ghosts.abyss.mixin.domain;

import com.ghosts.abyss.domain.core.AbyssDomainCast;
import com.ghosts.abyss.domain.core.DomainCooldown;
import com.ghosts.abyss.domain.core.DomainInstanceManager;
import com.ghosts.abyss.domain.expansion.DomainCastWarning;
import com.ghosts.abyss.domain.open.OpenDomainLifecycle;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Hooks the existing cast without replacing it or bypassing its cost/activation checks. */
@Mixin(value = AbyssDomainCast.class, remap = false)
public abstract class DomainCastWarningMixin {
    @Inject(method = "tickCustomDomain", at = @At("HEAD"), remap = false)
    private static void abyss$fastDomainCharge(LevelAccessor world, LivingEntity entity,
                                                double domainId, CallbackInfo ci) {
        if (!(entity.level() instanceof ServerLevel) || !DomainCastWarning.fastDomain(domainId)
                || !abyss$eligibleCharge(entity)) return;
        var data = entity.getPersistentData();
        // Advance only the ordinary hold counter; Abyss still commits the cast itself.
        // In particular, a released player key must never be converted into a cast.
        if (data.getDouble("cnt3") < AbyssDomainCast.LONG_PRESS_MAX) {
            data.putDouble("cnt3", AbyssDomainCast.LONG_PRESS_MAX - 1D);
        }
    }

    @Inject(method = "tickCustomDomain", at = @At("RETURN"), remap = false)
    private static void abyss$syncWarning(LevelAccessor world, LivingEntity entity,
                                          double domainId, CallbackInfo ci) {
        if (!(entity.level() instanceof ServerLevel)) return;
        double charge = entity.getPersistentData().getDouble("cnt3");
        if (!DomainCastWarning.fastDomain(domainId) && abyss$eligibleCharge(entity)
                && charge > 0D && charge < AbyssDomainCast.LONG_PRESS_MAX) {
            DomainCastWarning.charging(entity, domainId);
        } else {
            DomainCastWarning.clear(entity);
        }
    }

    @org.spongepowered.asm.mixin.Unique
    private static boolean abyss$eligibleCharge(LivingEntity entity) {
        var data = entity.getPersistentData();
        return entity.isAlive() && !entity.isRemoved()
                && !(entity instanceof Player player && player.isSpectator())
                && (!(entity instanceof Player) || data.getBoolean("PRESS_Z"))
                && data.getDouble("skill") != 0D
                && !data.getBoolean("abyss_domain_committed")
                && DomainInstanceManager.getByOwner(entity.getUUID()) == null
                && !OpenDomainLifecycle.isActive(entity.getUUID())
                && !DomainCooldown.cannotExpand(entity);
    }
}
