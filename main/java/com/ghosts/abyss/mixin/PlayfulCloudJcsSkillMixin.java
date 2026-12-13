package com.ghosts.abyss.mixin;

import net.mcreator.jujutsucraft.init.JujutsucraftModMobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** An old queued JC-S sharpening skill cannot replace the player's item. */
@Pseudo
@Mixin(targets = "net.mcreator.jujutsucrafts.procedures.SkillPlayfulCloudProcedure", remap = false)
public abstract class PlayfulCloudJcsSkillMixin {
    @Inject(method = "execute", at = @At("HEAD"), cancellable = true, remap = false, require = 0)
    private static void abyss$disableLegacySkill(LevelAccessor world, double x, double y, double z, Entity entity, CallbackInfo ci) {
        if (!(entity instanceof Player player)) return;
        if (!player.level().isClientSide && player.getPersistentData().getDouble("skill") == 659D) {
            player.getPersistentData().putDouble("skill", 0D);
            player.getPersistentData().putBoolean("PRESS_Z", false);
            player.stopUsingItem();
            player.removeEffect(JujutsucraftModMobEffects.CURSED_TECHNIQUE.get());
        }
        ci.cancel();
    }
}
