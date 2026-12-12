package com.ghosts.abyss.mixin;

import com.ghosts.abyss.combat.CombatImpact;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Bridge native JC main-hand item queries during an actual Abyss off-hand hit. */
@Mixin(LivingEntity.class)
public abstract class CombatOffHandItemMixin {
    @Inject(method = "getMainHandItem()Lnet/minecraft/world/item/ItemStack;",
            at = @At("HEAD"), cancellable = true)
    private void abyss$resolveAttackingItem(CallbackInfoReturnable<ItemStack> cir) {
        ItemStack stack = CombatImpact.offHandOverride((LivingEntity)(Object)this);
        if (stack != null) cir.setReturnValue(stack);
    }
}
