package com.ghosts.abyss.mixin;

import com.ghosts.abyss.vessel.YujiSoulHits;
import net.mcreator.jujutsucraft.procedures.RangeAttackProcedure;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Wrap only the native Itadori sure-hit, retaining JC targeting and domain checks. */
@Mixin(targets = "net.mcreator.jujutsucraft.procedures.ItadoriDomainActiveProcedure", remap = false)
public abstract class YujiDomainSoulDamageMixin {
    @Redirect(method = "execute", at = @At(value = "INVOKE",
            target = "Lnet/mcreator/jujutsucraft/procedures/RangeAttackProcedure;execute(Lnet/minecraft/world/level/LevelAccessor;DDDLnet/minecraft/world/entity/Entity;)V",
            remap = false), remap = false)
    private static void abyss$yujiDomainSoulHit(LevelAccessor world, double x, double y, double z, Entity caster) {
        if (caster instanceof LivingEntity living && !living.level().isClientSide()) {
            YujiSoulHits.runDomain(living, () -> RangeAttackProcedure.execute(world, x, y, z, caster));
        } else {
            RangeAttackProcedure.execute(world, x, y, z, caster);
        }
    }
}
