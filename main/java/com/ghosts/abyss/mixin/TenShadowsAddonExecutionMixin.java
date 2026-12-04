package com.ghosts.abyss.mixin;

import com.ghosts.abyss.tenshadows.TenShadowsAddonMoves;
import com.ghosts.abyss.tenshadows.TenShadowsAddonSkills;
import net.mcreator.jujutsucraft.procedures.SummonDivineDogTotalityProcedure;
import net.mcreator.jujutsucraft.procedures.SummonMaxElephantProcedure;
import net.mcreator.jujutsucraft.procedures.SummonToadProcedure;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Route player variants before reaching the original JJSK summon hooks. */
@Mixin(targets = "net.mcreator.jujutsucraft.procedures.CursedTechniqueFushiguroProcedure", priority = 20000, remap = false)
public abstract class TenShadowsAddonExecutionMixin {
    @Inject(method = "execute", at = @At("HEAD"), cancellable = true, remap = false)
    private static void abyss$executeVariant(LevelAccessor world, double x, double y, double z,
                                              Entity entity, CallbackInfo ci) {
        if (!(entity instanceof ServerPlayer player)) return;
        var data = player.getPersistentData();
        int skill = (int) data.getDouble("skill");
        if (TenShadowsAddonSkills.isLoaded() && TenShadowsAddonSkills.activeTenShadows(player)
                && (skill == TenShadowsAddonSkills.SHADOW_DOG || skill == TenShadowsAddonSkills.WELLS_ABYSS)) {
            TenShadowsAddonSkills.initializeNativeSummonCost(player);
            if (TenShadowsAddonSkills.isAddonSummonCast(player, skill)) {
                TenShadowsAddonMoves.summon(player, skill);
            } else {
                // JJSK's native mixins choose the alternate summon at cnt1 == 0
                // if sneaking. Temporarily suppress only that first-tick check;
                // the original ordinary summon procedure still runs normally.
                boolean first = data.getDouble("cnt1") == 0D;
                boolean wasSneaking = player.isShiftKeyDown();
                if (first) {
                    data.putDouble("cnt5", 0D);
                    if (wasSneaking) player.setShiftKeyDown(false);
                }
                try {
                    if (skill == TenShadowsAddonSkills.SHADOW_DOG) {
                        SummonDivineDogTotalityProcedure.execute(world, x, y, z, player);
                    } else SummonToadProcedure.execute(world, x, y, z, player);
                } finally {
                    if (first && wasSneaking) player.setShiftKeyDown(true);
                }
            }
            ci.cancel();
            return;
        }
        if (TenShadowsAddonSkills.ownsElephantCast(player)) {
            TenShadowsAddonSkills.initializeNativeSummonCost(player);
            if (!TenShadowsAddonSkills.isElephantPiercingCast(player)) {
                SummonMaxElephantProcedure.execute(world, x, y, z, player);
            }
            // Water beam: AbyssPiercingBlood's existing server tick owns skill 611.
            // Never convert it to the blood-reserve skill 1007.
            ci.cancel();
            return;
        }
        if (!TenShadowsAddonSkills.isLoaded() || skill != TenShadowsAddonSkills.CANCEL_SAVAGE_JAW) return;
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
}
