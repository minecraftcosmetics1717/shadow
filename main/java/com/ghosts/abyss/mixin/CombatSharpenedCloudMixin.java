package com.ghosts.abyss.mixin;

import com.ghosts.abyss.combat.CombatManager;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Optional JV compatibility. Its normal inventoryTick and sprint animation stay intact. */
@Pseudo
@Mixin(targets = "net.mcreator.jujutsucraftv.item.SharpenedPlayfulCloudItem", remap = false)
public abstract class CombatSharpenedCloudMixin {
    @Inject(method = "onEntitySwing", at = @At("HEAD"), cancellable = true, remap = false, require = 0)
    private void abyss$skipRandomSwing(ItemStack stack, LivingEntity entity, CallbackInfoReturnable<Boolean> cir) {
        if (entity instanceof ServerPlayer player && CombatManager.ownsGeoSwing(player, stack))
            cir.setReturnValue(true);
    }
}
