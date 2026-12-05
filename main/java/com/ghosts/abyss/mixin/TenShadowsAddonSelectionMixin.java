package com.ghosts.abyss.mixin;

import com.ghosts.abyss.tenshadows.TenShadowsAddonSkills;
import com.ghosts.abyss.tenshadows.TenShadowsSlotBindings;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The global JJSK wheel stays bypassed; only CT 6 receives these entries. */
@Mixin(targets = "net.mcreator.jujutsucraft.procedures.KeyChangeTechniqueOnKeyPressedProcedure",
        priority = 20000, remap = false)
public abstract class TenShadowsAddonSelectionMixin {
    @Inject(method = "execute", at = @At("HEAD"), cancellable = true, remap = false)
    private static void abyss$tenShadowsWheel(LevelAccessor world, double x, double y, double z,
                                              Entity entity, CallbackInfo ci) {
        if (!(entity instanceof ServerPlayer player) || !TenShadowsAddonSkills.activeTenShadows(player)) return;
        // A virtual keybind forces only this synchronous selection/cast transaction.
        if (TenShadowsSlotBindings.applyForced(player)) {
            ci.cancel();
            return;
        }
        if (!TenShadowsAddonSkills.isLoaded()) return;
        TenShadowsAddonSkills.select(player, world, x, y, z);
        ci.cancel();
    }
}
