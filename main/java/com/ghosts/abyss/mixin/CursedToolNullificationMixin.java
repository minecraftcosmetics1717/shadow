package com.ghosts.abyss.mixin;

import com.ghosts.abyss.rct.CursedToolNullification;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LevelAccessor;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Use the precise native tool branches, not every attack with a held tool. */
@Mixin(targets = "net.mcreator.jujutsucraft.procedures.CursedToolsAbilityProcedure", remap = false)
public abstract class CursedToolNullificationMixin {
    @Inject(method = "execute", at = @At(value = "FIELD", opcode = Opcodes.GETSTATIC,
            target = "Lnet/mcreator/jujutsucraft/init/JujutsucraftModMobEffects;CANCEL_CURSED_TECHNIQUE:Lnet/minecraftforge/registries/RegistryObject;"),
            remap = false)
    private static void abyss$toolContact(Entity attacker, Entity victim, CallbackInfo ci) {
        CursedToolNullification.onContact(victim);
    }

    @Mixin(targets = "net.mcreator.jujutsucraft.procedures.EffectAttackProcedure", remap = false)
    public static abstract class EffectAttack {
        @Inject(method = "execute", at = @At(value = "FIELD", opcode = Opcodes.GETSTATIC,
                target = "Lnet/mcreator/jujutsucraft/init/JujutsucraftModMobEffects;CANCEL_CURSED_TECHNIQUE:Lnet/minecraftforge/registries/RegistryObject;"),
                remap = false)
        private static void abyss$toolEffect(LevelAccessor world, Entity victim, Entity attacker, CallbackInfo ci) {
            CursedToolNullification.onContact(victim);
        }
    }
}
