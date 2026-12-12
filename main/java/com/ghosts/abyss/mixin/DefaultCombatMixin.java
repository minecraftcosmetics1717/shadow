package com.ghosts.abyss.mixin;

import com.ghosts.abyss.ability.AbilityScanHandler;
import com.ghosts.abyss.combat.CombatManager;
import com.ghosts.abyss.combat.CombatProfiles;
import net.mcreator.jujutsucraft.network.JujutsucraftModVariables;
import net.mcreator.jujutsucraft.procedures.ChangeTechniqueTestProcedure;
import net.mcreator.jujutsucraft.procedures.TechniqueDecideProcedure;
import net.mcreator.jujutsucraft.procedures.StartCursedTechniqueProcedure;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Retire the two universal basic-attack slots, without changing NPC abilities. */
@Mixin(value = ChangeTechniqueTestProcedure.class, priority = 30000, remap = false)
public abstract class DefaultCombatMixin {
    @Inject(method = "execute", at = @At("HEAD"), cancellable = true, remap = false)
    private static void abyss$skipRetiredSlots(LevelAccessor world, double x, double y, double z,
                                               Entity entity, double ct, double slot,
                                               CallbackInfoReturnable<Boolean> cir) {
        if (entity instanceof Player && CombatProfiles.removedSlot(slot)) cir.setReturnValue(true);
    }

    /** Direct catalog probes may bypass the ordinary wheel predicate. */
    @Mixin(value = TechniqueDecideProcedure.class, priority = 30000, remap = false)
    public static abstract class Catalog {
        @Inject(method = "execute", at = @At("HEAD"), cancellable = true, remap = false)
        private static void abyss$hideRetiredSlots(Entity entity, boolean passive, boolean physical,
                                                   double cost, double ct, double slot, String name,
                                                   CallbackInfo ci) {
            if (entity instanceof Player && AbilityScanHandler.isPermissive()
                    && CombatProfiles.removedSlot(slot)) ci.cancel();
        }
    }

    /** Server fallback for native Start Technique calls, including stale selections. */
    @Mixin(value = StartCursedTechniqueProcedure.class, priority = 900, remap = false)
    public static abstract class NativeStart {
        @Inject(method = "execute", at = @At("HEAD"), cancellable = true, remap = false)
        private static void abyss$routeBasicAttack(LevelAccessor world, double x, double y, double z,
                                                     Entity entity, CallbackInfo ci) {
            if (!(entity instanceof ServerPlayer p) || CombatProfiles.nativeItemCast(p)) return;
            var v = p.getCapability(JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY).orElse(null);
            if (v == null) return;
            double slot = v.PlayerSelectCurseTechnique;
            if (CombatProfiles.removedSlot(slot)) {
                CombatProfiles.normalizeRemovedSelection(p);
                ci.cancel();
            } else if (slot == 0D) {
                CombatManager.queueNativeAttack(p);
                ci.cancel();
            }
        }
    }
}
