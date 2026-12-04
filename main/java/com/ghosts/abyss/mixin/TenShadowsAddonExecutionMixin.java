package com.ghosts.abyss.mixin;

import com.ghosts.abyss.tenshadows.TenShadowsAddonSkills;
import net.mcreator.jujutsucraft.procedures.PiercingBloodProcedure;
import net.mcreator.jujutsucraft.procedures.SummonMaxElephantProcedure;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Ten Shadows variants are locked at cast start, not based on later crouching. */
@Mixin(targets = "net.mcreator.jujutsucraft.procedures.CursedTechniqueFushiguroProcedure", remap = false)
public abstract class TenShadowsAddonExecutionMixin {
    @Inject(method = "execute", at = @At("HEAD"), cancellable = true, remap = false)
    private static void abyss$cancelSavageJaw(LevelAccessor world, double x, double y, double z,
                                               Entity entity, CallbackInfo ci) {
        if (!(entity instanceof ServerPlayer player)) return;
        if (TenShadowsAddonSkills.ownsElephantCast(player)) {
            TenShadowsAddonSkills.initializeNativeSummonCost(player);
            if (TenShadowsAddonSkills.isElephantPiercingCast(player)) {
                // Keep skill 611. JC's original procedure already uses WATER for CT 6.
                // Converting to 1007 would trigger Abyss's blood reserve/beam system.
                PiercingBloodProcedure.execute(world, x, y, z, player);
            } else {
                SummonMaxElephantProcedure.execute(world, x, y, z, player);
            }
            ci.cancel();
            return;
        }
        if (!TenShadowsAddonSkills.isLoaded()
                || player.getPersistentData().getDouble("skill") != TenShadowsAddonSkills.CANCEL_SAVAGE_JAW) return;
        var data = player.getPersistentData();
        double ticks = data.getDouble("cnt1") + 1D;
        data.putDouble("cnt1", ticks);
        if (ticks >= 5D || !TenShadowsAddonSkills.savageActive(player)) {
            data.putDouble("skill", 0D);
            var effect = TenShadowsAddonSkills.savageEffect();
            if (effect != null) player.removeEffect(effect);
            TenShadowsAddonSkills.refreshSavageSelection(player);
        }
        ci.cancel();
    }

    @Mixin(targets = "net.mcreator.jujutsucraft.procedures.StartCursedTechniqueProcedure", remap = false)
    public static abstract class Start {
        @Inject(method = "execute", at = @At("HEAD"), cancellable = true, remap = false)
        private static void abyss$validateVariant(LevelAccessor world, double x, double y, double z,
                                                  Entity entity, CallbackInfo ci) {
            if (entity instanceof ServerPlayer player
                    && !TenShadowsAddonSkills.validateSelectedVariant(player)) ci.cancel();
        }

        @Inject(method = "execute", at = @At(value = "INVOKE",
                target = "Lnet/mcreator/jujutsucraft/procedures/ResetCounterProcedure;execute(Lnet/minecraft/world/entity/Entity;)V",
                shift = At.Shift.AFTER, remap = false), remap = false)
        private static void abyss$captureVariant(LevelAccessor world, double x, double y, double z,
                                                 Entity entity, CallbackInfo ci) {
            if (entity instanceof ServerPlayer player) TenShadowsAddonSkills.captureCast(player);
        }
    }

    /** Also triggers the plugin's targeted guard for the two merged JJSK handlers. */
    @Mixin(targets = {
            "net.mcreator.jujutsucraft.procedures.SummonDivineDogTotalityProcedure",
            "net.mcreator.jujutsucraft.procedures.SummonToadProcedure"
    }, priority = 1000000, remap = false)
    public static abstract class SummonHooks {
        @Inject(method = "execute", at = @At("HEAD"), remap = false)
        private static void abyss$prepareVariant(LevelAccessor world, double x, double y, double z,
                                                 Entity entity, CallbackInfo ci) {
            if (TenShadowsAddonSkills.isLoaded()) TenShadowsAddonSkills.allowAddonSummon(entity);
        }
    }
}
