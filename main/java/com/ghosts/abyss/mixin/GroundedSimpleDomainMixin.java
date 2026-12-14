package com.ghosts.abyss.mixin;

import net.mcreator.jujutsucraft.init.JujutsucraftModMobEffects;
import net.mcreator.jujutsucraft.network.JujutsucraftModVariables;
import net.mcreator.jujutsucraft.procedures.KeySimpleDomainOnKeyPressedProcedure;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Ground requirement for the native player key. Preserve FBE and cancellation. */
@Mixin(value=KeySimpleDomainOnKeyPressedProcedure.class, remap=false)
public abstract class GroundedSimpleDomainMixin {
    @Inject(method="execute(Lnet/minecraft/world/level/LevelAccessor;DDDLnet/minecraft/world/entity/Entity;)V",
            at=@At("HEAD"), cancellable=true, remap=false)
    private static void abyss$grounded(LevelAccessor world, double x, double y, double z, Entity entity, CallbackInfo ci) {
        if (!(entity instanceof ServerPlayer p) || p.onGround()) return;
        // JC selects FBE on the same key when crouching and mastery is unlocked.
        if (p.isShiftKeyDown()) {
            var adv = p.server.getAdvancements().getAdvancement(new ResourceLocation("jujutsucraft", "mastery_falling_blossom_emotion"));
            boolean enoughCE = p.getCapability(JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY)
                    .map(v -> v.PlayerCursePowerFormer > 50D).orElse(false);
            if (adv != null && enoughCE && p.getAdvancements().getOrStartProgress(adv).isDone()) return;
        }
        var current = p.getEffect(JujutsucraftModMobEffects.SIMPLE_DOMAIN.get());
        if (current != null && current.getAmplifier() > 0) return; // allow toggling off in air
        ci.cancel();
    }
}
