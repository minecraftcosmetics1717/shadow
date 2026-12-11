package com.ghosts.abyss.mixin;

import net.mcreator.jujutsucraft.entity.Rika2Entity;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Rika after the curse is lifted is a shikigami, not a cursed spirit for RCT.
 * Leave JC's persistent classification intact outside this procedure. */
@Mixin(targets = "net.mcreator.jujutsucraft.procedures.ReverseCursedTechniqueOnEffectActiveTickProcedure", remap = false)
public abstract class RikaPositiveEnergyMixin {
    // All seven getPersistentData calls in this native procedure only read NBT.
    // Rika2 needs a different answer to CursedSpirit both for the recipient's
    // healing branch and for the native output target-selection branch.
    @Redirect(method = "execute", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/Entity;getPersistentData()Lnet/minecraft/nbt/CompoundTag;",
            remap = false), require = 1, remap = false)
    private static CompoundTag abyss$rctClassification(Entity entity) {
        CompoundTag actual = entity.getPersistentData();
        if (!(entity instanceof Rika2Entity) || !actual.getBoolean("CursedSpirit")) return actual;
        CompoundTag rctView = new CompoundTag();
        rctView.putBoolean("PRESS_M", actual.getBoolean("PRESS_M"));
        rctView.putBoolean("CursedSpirit", false);
        return rctView;
    }
}
