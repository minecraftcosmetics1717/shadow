package com.ghosts.abyss.mixin;

import com.ghosts.abyss.vessel.MegumiTransfer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.mcreator.jujutsucraft.init.JujutsucraftModItems;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Override the hardcoded native 20 only on an NPC created by Enchain. */
public final class TransferredSukunaFingerCountMixin {
    private TransferredSukunaFingerCountMixin() {}

    @Mixin(targets = "net.mcreator.jujutsucraft.procedures.GetSukunaLevelProcedure", remap = false)
    public static abstract class Level {
        @Inject(method = "execute", at = @At("HEAD"), cancellable = true, remap = false)
        private static void abyss$count(Entity entity, CallbackInfoReturnable<Double> cir) {
            if (entity instanceof LivingEntity living) {
                int count = MegumiTransfer.npcFingers(living);
                if (count > 0) cir.setReturnValue((double) count);
            }
        }
    }

    @Mixin(targets = "net.mcreator.jujutsucraft.procedures.ReturnInsideItemProcedure", remap = false)
    public static abstract class BodyItem {
        @Inject(method = "execute", at = @At("HEAD"), cancellable = true, remap = false)
        private static void abyss$inside(Entity entity, CallbackInfoReturnable<ItemStack> cir) {
            if (entity instanceof LivingEntity living) {
                int count = MegumiTransfer.npcFingers(living);
                if (count > 0) cir.setReturnValue(new ItemStack(JujutsucraftModItems.SUKUNA_FINGER.get(), count));
            }
        }
    }
}
