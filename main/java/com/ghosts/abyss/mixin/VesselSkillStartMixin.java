package com.ghosts.abyss.mixin;

import com.ghosts.abyss.vessel.VesselAwakening;
import com.ghosts.abyss.vessel.VesselPossession;
import com.ghosts.abyss.vessel.YujiProgression;
import net.mcreator.jujutsucraft.network.JujutsucraftModVariables;
import net.mcreator.jujutsucraft.init.JujutsucraftModMobEffects;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = "net.mcreator.jujutsucraft.procedures.StartCursedTechniqueProcedure", priority = 20000, remap = false)
public abstract class VesselSkillStartMixin {
    @Inject(method = "execute", at = @At("HEAD"), cancellable = true, remap = false)
    private static void abyss$gate(LevelAccessor world, double x, double y, double z, Entity entity, CallbackInfo ci) {
        if (!(entity instanceof ServerPlayer player)) return;
        var vars = player.getCapability(JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY).orElse(null);
        if (vars == null) return;
        double ct = vars.SecondTechnique ? vars.PlayerCurseTechnique2 : vars.PlayerCurseTechnique;
        int slot = (int) vars.PlayerSelectCurseTechnique;
        if (VesselAwakening.isAwakening(player) || VesselPossession.isActive(player)
                || (ct == 21 && slot != 20 && slot != 21 && !YujiProgression.allowed(player, slot))
                || (VesselAwakening.isItadori(player) && player.hasEffect(JujutsucraftModMobEffects.SUKUNA_EFFECT.get()))) {
            player.getPersistentData().putBoolean("PRESS_Z", false);
            ci.cancel();
        }
    }
}
