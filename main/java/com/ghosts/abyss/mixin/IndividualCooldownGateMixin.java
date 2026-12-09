package com.ghosts.abyss.mixin;

import com.ghosts.abyss.adrenaline.Adrenaline;
import com.ghosts.abyss.ishigori.RyuBurnout;
import com.ghosts.abyss.technique.TechniqueCooldownManager;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = "net.mcreator.jujutsucraft.procedures.StartCursedTechniqueProcedure", remap = false)
public class IndividualCooldownGateMixin {
    @Inject(method = "execute", at = @At("HEAD"), cancellable = true, remap = false)
    private static void abyss$checkIndividualCooldown(LevelAccessor world, double x, double y, double z,
                                                       Entity entity, CallbackInfo ci) {
        if (!(entity instanceof ServerPlayer player)) return;
        if (Adrenaline.isAccelerating(player)) {
            ci.cancel();
            return;
        }
        if (RyuBurnout.blocksStart(player)) {
            ci.cancel();
            return;
        }
        int skillId = TechniqueCooldownManager.getSelectedSkill(player);
        if (!TechniqueCooldownManager.isManaged(skillId)) return;
        if (TechniqueCooldownManager.isOnCooldown(player, skillId)) ci.cancel();
    }

    // JC revalidates the wheel during activation. Recheck the restriction
    // before CE is deducted if validation has substituted a different skill.
    @Inject(method = "execute", at = @At(value = "INVOKE",
            target = "Lnet/mcreator/jujutsucraft/procedures/KeyChangeTechniqueOnKeyPressedProcedure;execute(Lnet/minecraft/world/level/LevelAccessor;DDDLnet/minecraft/world/entity/Entity;)V",
            shift = At.Shift.AFTER, remap = false), cancellable = true, remap = false)
    private static void abyss$checkBurnoutAfterSelection(LevelAccessor world, double x, double y, double z,
                                                         Entity entity, CallbackInfo ci) {
        if (entity instanceof ServerPlayer player && RyuBurnout.blocksStart(player)) ci.cancel();
    }
}
