package com.ghosts.abyss.mixin;

import com.ghosts.abyss.quest.QuestDimension;
import net.mcreator.jujutsucraft.init.JujutsucraftModMobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = "net.mcreator.jujutsucraft.procedures.CursedTechniqueOnPotionActiveTickProcedure", remap = false)
public class QuestDomainTickGateMixin {
    @Inject(method = "execute", at = @At("HEAD"), cancellable = true, remap = false)
    private static void abyss$stopQuestDomain(LevelAccessor world, double x, double y, double z,
                                             Entity entity, CallbackInfo ci) {
        if (entity == null || !QuestDimension.isQuestWorld(entity.level())) return;
        int skill = (int) Math.round(entity.getPersistentData().getDouble("skill"));
        if (skill >= 100 && skill % 100 == 20) {
            if (!entity.level().isClientSide()) {
                entity.getPersistentData().putDouble("skill", 0.0D);
                entity.getPersistentData().putBoolean("PRESS_Z", false);
                if (entity instanceof LivingEntity living) {
                    living.removeEffect(JujutsucraftModMobEffects.CURSED_TECHNIQUE.get());
                }
            }
            ci.cancel();
        }
    }
}
