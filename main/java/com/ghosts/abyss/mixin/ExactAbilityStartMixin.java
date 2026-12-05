package com.ghosts.abyss.mixin;

import com.ghosts.abyss.ability.ExactAbilitySlots;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "net.mcreator.jujutsucraft.procedures.StartCursedTechniqueProcedure", priority = 21000, remap = false)
public abstract class ExactAbilityStartMixin {
    @Inject(method = "execute", at = @At("HEAD"), cancellable = true, remap = false)
    private static void abyss$rejectUnrelatedItem(LevelAccessor world, double x, double y, double z, Entity entity, CallbackInfo ci) {
        if (entity instanceof ServerPlayer p && ExactAbilitySlots.rejectItemCast(p)) ci.cancel();
    }
    @Inject(method = "execute", at = @At(value = "INVOKE", target = "Lnet/mcreator/jujutsucraft/procedures/KeyChangeTechniqueOnKeyPressedProcedure;execute(Lnet/minecraft/world/level/LevelAccessor;DDDLnet/minecraft/world/entity/Entity;)V", shift = At.Shift.AFTER, remap = false), cancellable = true, remap = false)
    private static void abyss$rejectSubstitute(LevelAccessor world, double x, double y, double z, Entity entity, CallbackInfo ci) {
        if (entity instanceof ServerPlayer p && ExactAbilitySlots.rejectReselection(p)) ci.cancel();
    }
    @Mixin(targets = "net.mcreator.jujutsucraft.procedures.KeyChangeTechniqueOnKeyPressedProcedure", priority = 21000, remap = false)
    public static abstract class CsmSelection {
        @Inject(method = "execute", at = @At("HEAD"), cancellable = true, remap = false)
        private static void abyss$exactSpiritSelection(LevelAccessor world, double x, double y, double z, Entity entity, CallbackInfo ci) {
            if (entity instanceof ServerPlayer p && ExactAbilitySlots.forceSpiritSelection(p)) ci.cancel();
        }
    }
    @Mixin(targets = "net.mcreator.jujutsucraft.procedures.Test2Procedure", priority = 21000, remap = false)
    public static abstract class Csm {
        @Inject(method = "execute", at = @At("HEAD"), cancellable = true, remap = false)
        private static void abyss$exactSpirit(LevelAccessor world, double x, double y, double z, Entity entity, CallbackInfo ci) {
            if (entity instanceof ServerPlayer p && ExactAbilitySlots.rejectCsmSummon(p)) ci.cancel();
        }
    }
}
