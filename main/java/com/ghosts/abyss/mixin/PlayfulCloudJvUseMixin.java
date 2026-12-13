package com.ghosts.abyss.mixin;

import com.ghosts.abyss.combat.PlayfulCloudSharpening;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** JV's crouching branch sharpens main-hand Playful Cloud, damages it,
 * and starts a vanilla item cooldown. Keep its other weapons untouched. */
@Pseudo
@Mixin(targets = "net.mcreator.jujutsucraftv.procedures.WeaponUseProcedure", remap = false)
public abstract class PlayfulCloudJvUseMixin {
    @Inject(method = "execute", at = @At("HEAD"), cancellable = true, remap = false, require = 0)
    private static void abyss$disableSharpening(LevelAccessor world, Entity entity, CallbackInfo ci) {
        if (entity instanceof Player player && player.isShiftKeyDown()
                && PlayfulCloudSharpening.isNormal(player.getMainHandItem())) ci.cancel();
    }
}
