package com.ghosts.abyss.mixin;

import com.ghosts.abyss.technique.shrine.slash.SlashTerrainEngine;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = "net.mcreator.jujutsucraft.procedures.AIProjectileSlashProcedure", remap = false)
public abstract class SlashDestructionPassMixin {
    @Inject(method = "execute(Lnet/minecraft/world/level/LevelAccessor;Lnet/minecraft/world/entity/Entity;)V",
            at = @At("HEAD"), remap = false, require = 1)
    private static void abyss$terrainBegin(LevelAccessor world, Entity entity, CallbackInfo ci) {
        SlashTerrainEngine.begin(world, entity);
    }
    @Redirect(method = "execute(Lnet/minecraft/world/level/LevelAccessor;Lnet/minecraft/world/entity/Entity;)V",
            at = @At(value = "INVOKE", target = "Lnet/mcreator/jujutsucraft/procedures/BlockDestroyAllDirectionProcedure;execute(Lnet/minecraft/world/level/LevelAccessor;DDDLnet/minecraft/world/entity/Entity;)V", remap = false),
            require = 1, remap = false)
    private static void abyss$terrainStep(LevelAccessor world, double x, double y, double z, Entity entity) {
        SlashTerrainEngine.destroy(world, x, y, z, entity);
    }
    @Inject(method = "execute(Lnet/minecraft/world/level/LevelAccessor;Lnet/minecraft/world/entity/Entity;)V",
            at = @At("RETURN"), remap = false, require = 1)
    private static void abyss$terrainEnd(LevelAccessor world, Entity entity, CallbackInfo ci) {
        SlashTerrainEngine.end(world, entity);
    }
}
