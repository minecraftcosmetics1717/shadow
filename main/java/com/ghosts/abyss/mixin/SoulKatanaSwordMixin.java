package com.ghosts.abyss.mixin;

import com.ghosts.abyss.soul.SoulPhysicalHits;
import net.mcreator.jujutsucraft.procedures.RangeAttackProcedure;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Attack, Knockback and Barrage all use the weak/strong sword hit routines. */
@Mixin(targets = {"net.mcreator.jujutsucraft.procedures.AttackWeakSwordProcedure",
        "net.mcreator.jujutsucraft.procedures.AttackStrongSwordProcedure"}, remap = false)
public abstract class SoulKatanaSwordMixin {
    @Redirect(method = "execute", at = @At(value = "INVOKE",
            target = "Lnet/mcreator/jujutsucraft/procedures/RangeAttackProcedure;execute(Lnet/minecraft/world/level/LevelAccessor;DDDLnet/minecraft/world/entity/Entity;)V",
            remap = false), remap = false)
    private static void abyss$swordHit(LevelAccessor world, double x, double y, double z, Entity caster) {
        SoulPhysicalHits.runSwordAttack(caster, () -> RangeAttackProcedure.execute(world, x, y, z, caster));
    }
}
