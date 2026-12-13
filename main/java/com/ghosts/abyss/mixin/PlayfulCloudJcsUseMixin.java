package com.ghosts.abyss.mixin;

import com.ghosts.abyss.combat.PlayfulCloudSharpening;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** JC-S starts skill 659 on use, and applies COOLDOWN_TICKS on release.
 * Block only Playful Cloud's player-specific calls. */
@Pseudo
@Mixin(targets = {
        "net.mcreator.jujutsucrafts.procedures.WeaponAbilityProcedure",
        "net.mcreator.jujutsucrafts.procedures.WeaponAbilityUsedProcedure"
}, remap = false)
public abstract class PlayfulCloudJcsUseMixin {
    @Inject(method = "execute", at = @At("HEAD"), cancellable = true, remap = false, require = 0)
    private static void abyss$disableNativeUse(LevelAccessor world, Entity entity, ItemStack stack, CallbackInfo ci) {
        if (entity instanceof Player && PlayfulCloudSharpening.isNormal(stack)) ci.cancel();
    }
}
