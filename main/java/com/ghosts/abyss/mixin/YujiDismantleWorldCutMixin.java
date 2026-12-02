package com.ghosts.abyss.mixin;

import com.ghosts.abyss.vessel.YujiShrineMoves;
import net.minecraft.advancements.AdvancementProgress;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Ordinary Yuji Dismantle must not inherit the World Cutting Slash advancement. */
@Mixin(targets = "net.mcreator.jujutsucraft.procedures.DismantleProcedure", remap = false)
public abstract class YujiDismantleWorldCutMixin {
    @Redirect(method = "execute", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/advancements/AdvancementProgress;isDone()Z", remap = true), remap = false)
    private static boolean abyss$ordinaryDismantle(AdvancementProgress progress) {
        return !YujiShrineMoves.executingYujiDismantle() && progress.isDone();
    }
}
