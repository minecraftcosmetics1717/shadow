package com.ghosts.abyss.mixin.heavenlyrestriction;

import com.ghosts.abyss.heavenlyrestriction.HeavenlyRestriction;
import net.mcreator.jujutsucraft.network.JujutsucraftModVariables;
import net.mcreator.jujutsucraft.procedures.LogicAttackDomainProcedure;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.LevelAccessor;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = LogicAttackDomainProcedure.class, priority = 1600, remap = false)
public abstract class HeavenlySureHitMixin {
    @Inject(method = "execute", at = @At("HEAD"), cancellable = true, remap = false)
    private static void abyss$ignorePhysicalRestriction(LevelAccessor world, Entity source, Entity target, CallbackInfoReturnable<Boolean> cir) {
        if (HeavenlyRestriction.full(target) && !HeavenlyRestriction.shrine(source)) cir.setReturnValue(false);
    }
    // For Shrine only, skip JC's zero-CE exclusion test, without bypassing any subsequent
    // anti-domain, ally, adaptation, creative-mode or other targeting checks.
    @Redirect(method = "execute", at = @At(value = "FIELD",
            target = "Lnet/mcreator/jujutsucraft/network/JujutsucraftModVariables$PlayerVariables;PlayerCursePowerFormer:D",
            opcode = Opcodes.GETFIELD), remap = false)
    private static double abyss$shrineCanTargetPlayer(JujutsucraftModVariables.PlayerVariables vars,
                                                       LevelAccessor world, Entity source, Entity target) {
        return HeavenlyRestriction.full(target) && HeavenlyRestriction.shrine(source) ? 1D : vars.PlayerCursePowerFormer;
    }
    // The first tag check is forge:no_curse_power (not the later forge:not_living check).
    @Redirect(method = "execute", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/EntityType;is(Lnet/minecraft/tags/TagKey;)Z",
            ordinal = 0, remap = true), remap = false, require = 0)
    private static boolean abyss$shrineCanTargetNpc(EntityType<?> type, TagKey<EntityType<?>> tag,
                                                     LevelAccessor world, Entity source, Entity target) {
        if (tag.location().toString().equals("forge:no_curse_power") && HeavenlyRestriction.full(target)
                && HeavenlyRestriction.shrine(source)) return false;
        return type.is(tag);
    }
}
