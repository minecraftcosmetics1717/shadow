package com.ghosts.abyss.mixin;

import com.ghosts.abyss.domain.core.DomainDimension;
import com.ghosts.abyss.tenshadows.MahoragaAdaptation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Add exposure for eligible sure-hit targets in Abyss's closed arena without changing JC's immunity checks. */
@Mixin(targets = "net.mcreator.jujutsucraft.procedures.LogicAttackDomainProcedure", remap = false)
public abstract class MahoragaDomainAdaptationMixin {
    @Inject(method = "execute", at = @At("RETURN"), remap = false)
    private static void abyss$exposure(LevelAccessor world, Entity caster, Entity target, CallbackInfoReturnable<Boolean> cir) {
        if (!cir.getReturnValue() || !(world instanceof ServerLevel level) || !level.dimension().equals(DomainDimension.ID)
                || caster == null || !(target instanceof LivingEntity living)
                || !caster.getPersistentData().getBoolean("abyss_domain_handled")) return;
        long domain = Math.round(caster.getPersistentData().getDouble("skill_domain"));
        if (domain > 0) MahoragaAdaptation.expose(living, "domain" + domain);
    }

    /** Dagon's autonomous fish use ordinary target validation rather than LogicAttackDomain. */
    @Mixin(targets = "net.mcreator.jujutsucraft.procedures.LogicAttackProcedure", remap = false)
    public static abstract class DagonFish {
        @Inject(method = "execute", at = @At("RETURN"), cancellable = true, remap = false)
        private static void abyss$respectDagonAdaptation(LevelAccessor world, Entity source, Entity target, CallbackInfoReturnable<Boolean> cir) {
            if (cir.getReturnValue() && world instanceof ServerLevel && source != null
                    && source.getPersistentData().getBoolean("abyss_dagon_domain_fish")
                    && target instanceof LivingEntity living && MahoragaAdaptation.domainAdapted(living, 8)) cir.setReturnValue(false);
        }
    }
}
