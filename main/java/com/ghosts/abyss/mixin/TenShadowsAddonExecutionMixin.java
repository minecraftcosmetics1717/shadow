package com.ghosts.abyss.mixin;

import com.ghosts.abyss.tenshadows.MaxElephantDrop;
import com.ghosts.abyss.tenshadows.TenShadowsAddonMoves;
import com.ghosts.abyss.tenshadows.TenShadowsAddonSkills;
import com.ghosts.abyss.tenshadows.TenShadowsSlotBindings;
import net.mcreator.jujutsucraft.network.JujutsucraftModVariables;
import net.mcreator.jujutsucraft.procedures.SummonDivineDogTotalityProcedure;
import net.mcreator.jujutsucraft.procedures.SummonMaxElephantProcedure;
import net.mcreator.jujutsucraft.procedures.SummonNueProcedure;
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
                // Preserve the existing native-summon compatibility path for JJSK.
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
        // The independent water beam is handled by the same AbyssPiercingBlood tick.
        // Do not let JC remove the effect or convert the cast to blood skill 1007.
        if (skill == TenShadowsAddonSkills.ELEPHANT_PIERCING
                && (TenShadowsAddonSkills.hasCapturedCast(player, skill)
                    || TenShadowsAddonSkills.activeTenShadows(player))) {
            if (!TenShadowsAddonSkills.isElephantPiercingCast(player)) {
                data.putDouble("skill", 0D);
                player.removeEffect(net.mcreator.jujutsucraft.init.JujutsucraftModMobEffects.CURSED_TECHNIQUE.get());
            }
            ci.cancel();
            return;
        }
        if (TenShadowsAddonSkills.ownsElephantCast(player)) {
            TenShadowsAddonSkills.initializeNativeSummonCost(player);
            if (TenShadowsAddonSkills.isCapturedVariant(player, skill)) {
                MaxElephantDrop.summon(player, world, x, y, z);
            } else {
                SummonMaxElephantProcedure.execute(world, x, y, z, player);
            }
            ci.cancel();
            return;
        }
        // JC reads Nue's selected name on the first summon tick. Supply the accepted
        // name, even if the player has since released crouch or changed the wheel.
        if (skill == 608 && data.getDouble("cnt1") == 0D && TenShadowsAddonSkills.hasCapturedCast(player, skill)) {
            var vars = player.getCapability(JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY).orElse(null);
            if (vars != null) {
                TenShadowsAddonSkills.initializeNativeSummonCost(player);
                String original = vars.PlayerSelectCurseTechniqueName;
                String accepted = (TenShadowsAddonSkills.isCapturedVariant(player, skill)
                        ? TenShadowsSlotBindings.variant(8) : TenShadowsSlotBindings.normal(player, 8)).name();
                vars.PlayerSelectCurseTechniqueName = accepted;
                try {
                    SummonNueProcedure.execute(world, x, y, z, player);
                } finally {
                    if (accepted.equals(vars.PlayerSelectCurseTechniqueName)) vars.PlayerSelectCurseTechniqueName = original;
                }
                ci.cancel();
                return;
            }
        }
        // JC's own dispatcher uses cnt9=1 for summoning Mahoraga and 2 for
        // equipping the wheel. Initialize from the accepted cast, not current crouch.
        if (skill == 618 && data.getDouble("cnt9") == 0D && TenShadowsAddonSkills.hasCapturedCast(player, skill)) {
            data.putDouble("cnt9", TenShadowsAddonSkills.isCapturedVariant(player, skill) ? 2D : 1D);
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

    /** Prevent native follow-teleporting from cancelling a targeted aerial descent. */
    @Mixin(targets = "net.mcreator.jujutsucraft.procedures.FollowEntityProcedure", remap = false)
    public static abstract class DropFollow {
        @Inject(method = "execute", at = @At("HEAD"), cancellable = true, remap = false)
        private static void abyss$holdDrop(LevelAccessor world, Entity entity, CallbackInfo ci) {
            if (MaxElephantDrop.pauseFollow(entity)) ci.cancel();
        }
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
