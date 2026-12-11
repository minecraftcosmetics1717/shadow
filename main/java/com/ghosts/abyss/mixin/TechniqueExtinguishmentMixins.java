package com.ghosts.abyss.mixin;

import com.ghosts.abyss.angel.TechniqueExtinguishment;
import com.ghosts.abyss.gojo.GojoFlightHandler;
import com.ghosts.abyss.rct.RctSuppression;
import com.ghosts.abyss.technique.TechniqueCooldownManager;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Live pillar gates, separate from ordinary cooldown storage and domain burnout. */
@Mixin(targets = "net.mcreator.jujutsucraft.procedures.LogicStartProcedure", priority = 30000, remap = false)
public abstract class TechniqueExtinguishmentMixins {
    @Inject(method = "execute", at = @At("HEAD"), cancellable = true, remap = false)
    private static void abyss$extinguished(Entity entity, CallbackInfoReturnable<Boolean> cir) {
        if (entity instanceof Player player && TechniqueExtinguishment.blocksSelection(player)) {
            cir.setReturnValue(false);
        }
    }

    /** Before wheel-specific toggle handlers, such as Mahito's key handler. */
    @Mixin(targets = "net.mcreator.jujutsucraft.procedures.KeyStartTechniqueOnKeyPressedProcedure", priority = 30000, remap = false)
    public static abstract class Key {
        @Inject(method = "execute", at = @At("HEAD"), cancellable = true, remap = false)
        private static void abyss$blockKey(LevelAccessor world, double x, double y, double z,
                Entity entity, CallbackInfo ci) {
            if (entity instanceof ServerPlayer player && TechniqueExtinguishment.blocksSelection(player)) {
                // Do not clear PRESS_Z on unrelated basic attacks already in progress.
                ci.cancel();
            }
        }
    }

    /** Also covers StartCursedTechnique calls made directly by an item or addon. */
    @Mixin(targets = "net.mcreator.jujutsucraft.procedures.StartCursedTechniqueProcedure", priority = 30000, remap = false)
    public static abstract class Start {
        @Inject(method = "execute", at = @At("HEAD"), cancellable = true, remap = false)
        private static void abyss$blockStart(LevelAccessor world, double x, double y, double z,
                Entity entity, CallbackInfo ci) {
            if (!(entity instanceof ServerPlayer player) || !TechniqueExtinguishment.blocked(player)) return;
            var tag = player.getMainHandItem().getTag();
            if (tag != null && tag.getBoolean("used_item")) {
                // Item activations must not borrow the basic-attack exemption.
                tag.putBoolean("used_item", false);
                ci.cancel();
            } else if (TechniqueExtinguishment.blocksSelection(player)) ci.cancel();
        }
    }

    /** Enforce before native execution, including NPCs whose AI bypasses player key checks. */
    @Mixin(targets = "net.mcreator.jujutsucraft.procedures.CursedTechniqueOnPotionActiveTickProcedure", priority = 30000, remap = false)
    public static abstract class Active {
        @Inject(method = "execute", at = @At("HEAD"), cancellable = true, remap = false)
        private static void abyss$interrupt(LevelAccessor world, double x, double y, double z,
                Entity entity, CallbackInfo ci) {
            if (!(entity instanceof LivingEntity target) || target.level().isClientSide()
                    || !TechniqueExtinguishment.blocked(target)) return;
            // Let JC's existing skill=0 branch remove its own active effect.
            TechniqueExtinguishment.interruptCast(target, false);
        }
    }

    @Mixin(value = GojoFlightHandler.class, remap = false)
    public static abstract class Flight {
        @Inject(method = "eligible", at = @At("HEAD"), cancellable = true, remap = false)
        private static void abyss$blockFlight(ServerPlayer player, CallbackInfoReturnable<Boolean> cir) {
            if (TechniqueExtinguishment.blocked(player)) cir.setReturnValue(false);
        }
    }
    /** A virtual one-tick cooldown while the source still exists. Real timers are untouched. */
    @Mixin(value = TechniqueCooldownManager.class, remap = false)
    public static abstract class Cooldown {
        @Inject(method = "getRemainingTicks", at = @At("RETURN"), cancellable = true, remap = false)
        private static void abyss$temporaryCooldown(ServerPlayer player, int skillId, CallbackInfoReturnable<Integer> cir) {
            if (TechniqueExtinguishment.suppressesSkillFor(player, skillId) && TechniqueExtinguishment.blocked(player)) {
                cir.setReturnValue(Math.max(1, cir.getReturnValue()));
            }
        }
    }

    /** Ladder blocks RCT only during exposure; tool RCT suppression keeps its existing timer. */
    @Mixin(value = RctSuppression.class, remap = false)
    public static abstract class Rct {
        @Inject(method = "blocked", at = @At("HEAD"), cancellable = true, remap = false)
        private static void abyss$ladderRct(Entity entity, CallbackInfoReturnable<Boolean> cir) {
            if (TechniqueExtinguishment.blocked(entity)) cir.setReturnValue(true);
        }
    }
}
