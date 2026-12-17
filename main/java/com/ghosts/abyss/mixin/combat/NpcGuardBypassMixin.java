package com.ghosts.abyss.mixin.combat;

import com.ghosts.abyss.combat.CombatTraits;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraftforge.registries.ForgeRegistries;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Use the existing player guard-bypass rule for the corresponding native NPCs. */
@Mixin(value = CombatTraits.class, remap = false)
public abstract class NpcGuardBypassMixin {
    @Inject(method = "bypassesBlock(Lnet/minecraft/world/entity/LivingEntity;)Z",
            at = @At("HEAD"), cancellable = true, remap = false)
    private static void abyss$npcBypass(LivingEntity attacker, CallbackInfoReturnable<Boolean> cir) {
        if (!(attacker instanceof Mob)) return;
        ResourceLocation id = ForgeRegistries.ENTITY_TYPES.getKey(attacker.getType());
        if (id == null) return;
        String name = id.toString();
        if (name.equals("jujutsucraft:hakari_kinji")
                || name.equals("jujutsucraft:kashimo_hajime")
                || name.equals("jujutsucrafts:kashimo_old")) {
            cir.setReturnValue(true);
        }
    }
}
