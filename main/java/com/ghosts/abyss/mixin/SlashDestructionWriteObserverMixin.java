package com.ghosts.abyss.mixin;

import com.ghosts.abyss.optimization.slash.SlashDestructionPasses;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunkSection;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** All observers are no-ops outside a tracked slash AI call. */
public final class SlashDestructionWriteObserverMixin {
    private SlashDestructionWriteObserverMixin() {}

    @Mixin(value = Level.class, priority = 1500)
    public abstract static class LevelWrite {
        @Inject(method = "setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;II)Z",
                at = @At("HEAD"), require = 1)
        private void abyss$observeWrite(BlockPos pos, BlockState state, int flags, int recursionLeft,
                                        CallbackInfoReturnable<Boolean> cir) {
            SlashDestructionPasses.blockWriteAttempt();
        }
    }

    @Mixin(LevelChunkSection.class)
    public abstract static class SectionWrite {
        @Inject(method = "setBlockState(IIILnet/minecraft/world/level/block/state/BlockState;Z)Lnet/minecraft/world/level/block/state/BlockState;",
                at = @At("HEAD"), require = 1)
        private void abyss$observeSectionWrite(int x, int y, int z, BlockState state, boolean lock,
                                              CallbackInfoReturnable<BlockState> cir) {
            SlashDestructionPasses.sectionWrite();
        }
    }
}
