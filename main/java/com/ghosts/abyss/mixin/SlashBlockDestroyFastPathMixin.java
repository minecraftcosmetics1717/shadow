package com.ghosts.abyss.mixin;

import com.ghosts.abyss.optimization.slash.SlashBlockQueries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = "net.mcreator.jujutsucraft.procedures.BlockDestroyAllDirectionProcedure", remap = false, priority = 900)
public class SlashBlockDestroyFastPathMixin {
    @Inject(method = "execute(Lnet/minecraft/world/level/LevelAccessor;DDDLnet/minecraft/world/entity/Entity;)V",
            at = @At("HEAD"), cancellable = true, require = 0, remap = false)
    private static void abyss$skipEmptySlashVolume(LevelAccessor world, double x, double y, double z,
                                                  Entity entity, CallbackInfo ci) {
        if (!(world instanceof ServerLevel level) || !SlashBlockQueries.safeThread(level)
                || !SlashBlockQueries.isSlash(entity)) return;
        // Defer to the existing domain/quest guard, including its original NBT behavior.
        if (SlashBlockQueries.protectedWorld(level) || SlashBlockQueries.protectedWorld(entity.level())) return;
        if (!level.getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING)) return;
        CompoundTag data = entity.getPersistentData();
        if (!SlashBlockQueries.destructionCubeIsAir(level, x, y, z, data.getDouble("BlockRange"))) return;
        // Match JC's cleanup on its server-side return. There is no block, debris or sound to process.
        data.putDouble("BlockRange", 0D);
        data.putDouble("BlockDamage", 0D);
        data.putDouble("effect", 0D);
        data.putBoolean("noParticle", false);
        data.putBoolean("noEffect", false);
        data.putBoolean("ExtinctionBlock", false);
        ci.cancel();
    }
}
