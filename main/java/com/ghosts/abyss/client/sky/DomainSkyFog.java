package com.ghosts.abyss.client.sky;

import com.ghosts.abyss.block.ModBlocks;
import com.ghosts.abyss.domain.core.DomainDimension;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;

/** Floor-based fog overrides, applied only during the shared sky render pass. */
final class DomainSkyFog {
    private DomainSkyFog() {}

    static boolean apply(Minecraft mc) {
        if (mc.level == null || mc.player == null) return false;
        if (!mc.level.dimension().equals(DomainDimension.ID)) return false;
        BlockPos floorPos = new BlockPos(mc.player.getBlockX(), DomainDimension.CENTER_Y, mc.player.getBlockZ());
        if (!mc.level.hasChunkAt(floorPos)) return false;
        BlockState floor = mc.level.getBlockState(floorPos);

        // Yuta - Authentic Mutual Love
        if (floor.is(ModBlocks.DOMAIN_GRAVEL.get())) {
            RenderSystem.setShaderFogColor(216.0F / 255.0F, 139.0F / 255.0F, 175.0F / 255.0F);
            RenderSystem.setShaderFogStart(18.0F);
            RenderSystem.setShaderFogEnd(58.0F);
            return true;
        }
        // Jogo - Coffin of the Iron Mountain
        if (floor.is(ModBlocks.DOMAIN_MOUNTAIN.get()) || floor.is(ModBlocks.DOMAIN_MOUNTAIN_MAGMA.get())) {
            RenderSystem.setShaderFogColor(232.0F / 255.0F, 120.0F / 255.0F, 48.0F / 255.0F);
            RenderSystem.setShaderFogStart(32.0F);
            RenderSystem.setShaderFogEnd(70.0F);
            return true;
        }
        return false;
    }
}
