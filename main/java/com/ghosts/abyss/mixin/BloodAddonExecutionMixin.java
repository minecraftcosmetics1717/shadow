package com.ghosts.abyss.mixin;

import com.ghosts.abyss.blood.BloodAddonSkills;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** JJSK handles these skills before JC's Choso procedure is reached. */
@Pseudo
@Mixin(targets = "net.mcreator.jujutsucrafts.procedures.ChosoSkillProcedure", remap = false)
public abstract class BloodAddonExecutionMixin {
    @Inject(method = "execute", at = @At("HEAD"), cancellable = true, require = 0, remap = false)
    private static void abyss$gateAddonBlood(LevelAccessor world, double x, double y, double z,
                                             LivingEntity entity, int skill, CallbackInfoReturnable<Boolean> cir) {
        if (!(entity instanceof ServerPlayer player) || !BloodAddonSkills.isAddonSkill(skill)) return;
        if (!BloodAddonSkills.beforeExecution(player, skill)) {
            // Report handled so the JC fallback does not execute the skill.
            cir.setReturnValue(true);
        }
    }
}
