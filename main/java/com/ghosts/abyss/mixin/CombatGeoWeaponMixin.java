package com.ghosts.abyss.mixin;

import com.ghosts.abyss.combat.CombatManager;
import net.mcreator.jujutsucraft.item.BlackRopeItem;
import net.mcreator.jujutsucraft.item.PlayfulCloudItem;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** JC's idle trigger runs every inventory tick. Do not let it interrupt Abyss's
 * current item animation. Native combat, NPCs, and other item copies are unchanged. */
@Mixin(value = {BlackRopeItem.class, PlayfulCloudItem.class}, remap = false)
public abstract class CombatGeoWeaponMixin {
    @Inject(method = {"inventoryTick", "m_6883_"}, at = @At("HEAD"), cancellable = true,
            require = 1, remap = false)
    private void abyss$keepSwing(ItemStack stack, Level level, Entity entity, int slot,
                                 boolean selected, CallbackInfo ci) {
        if (selected && entity instanceof ServerPlayer player && CombatManager.ownsGeoSwing(player, stack)) ci.cancel();
    }

    @Inject(method = "onEntitySwing", at = @At("HEAD"), cancellable = true, remap = false)
    private void abyss$skipDuplicateSwing(ItemStack stack, LivingEntity entity, CallbackInfoReturnable<Boolean> cir) {
        if (entity instanceof ServerPlayer player && CombatManager.ownsGeoSwing(player, stack)) cir.setReturnValue(true);
    }
}
