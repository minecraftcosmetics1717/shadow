package com.ghosts.abyss.mixin;

import com.ghosts.abyss.tenshadows.TenShadowsAddonSkills;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** JJSK listens to 625 but its wheel selects 622. Handle the actual selected ID. */
@Mixin(targets = "net.mcreator.jujutsucraft.procedures.CursedTechniqueFushiguroProcedure", remap = false)
public abstract class TenShadowsAddonExecutionMixin {
    @Inject(method = "execute", at = @At("HEAD"), cancellable = true, remap = false)
    private static void abyss$cancelSavageJaw(LevelAccessor world, double x, double y, double z,
                                               Entity entity, CallbackInfo ci) {
        if (!TenShadowsAddonSkills.isLoaded() || !(entity instanceof ServerPlayer player)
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
}
