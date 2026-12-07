package com.ghosts.abyss.technique.shrine.slash;

import net.mcreator.jujutsucraft.entity.ProjectileSlashEntity;
import net.mcreator.jujutsucraft.init.JujutsucraftModMobEffects;
import net.mcreator.jujutsucraft.procedures.GetEntityFromUUIDProcedure;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BushBlock;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraftforge.registries.ForgeRegistries;

/** Terrain policy. Never changes the projectile's combat mode or motion. */
public final class SlashTerrainRules {
    public static final boolean WORLD_SLASH_REMOVES_WATER = true;
    static final TagKey<Block> BARRIER = BlockTags.create(new ResourceLocation("jujutsucraft", "barrier"));
    static final TagKey<Block> LOGS = BlockTags.create(new ResourceLocation("minecraft", "logs"));
    static final TagKey<Block> PLANKS = BlockTags.create(new ResourceLocation("minecraft", "planks"));
    static final TagKey<Block> PICKAXE = BlockTags.create(new ResourceLocation("minecraft", "mineable/pickaxe"));
    static final TagKey<Block> AXE = BlockTags.create(new ResourceLocation("minecraft", "mineable/axe"));
    static final TagKey<Block> GLASS = BlockTags.create(new ResourceLocation("minecraft", "impermeable"));
    static final ResourceLocation HOLE_ID = new ResourceLocation("jujutsucraft", "domain_hole");
    private static final Direction[] DIRECTIONS = Direction.values();

    private SlashTerrainRules() {}

    public static boolean worldSlash(Entity slash) {
        if (slash instanceof ProjectileSlashEntity jc) return jc.getEntityData().get(ProjectileSlashEntity.DATA_mode) == 1;
        return slash.getPersistentData().getBoolean("WorldSlash");
    }

    public static boolean removesWater(Entity slash) {
        return WORLD_SLASH_REMOVES_WATER && worldSlash(slash);
    }

    public static boolean pureWater(BlockState state) {
        return state.getBlock() instanceof LiquidBlock && state.getFluidState().is(FluidTags.WATER);
    }

    /** True if this state should not trigger a terrain sweep merely by being water. */
    public static boolean transparentWater(Entity slash, BlockState state) {
        return !removesWater(slash) && pureWater(state);
    }

    private static boolean barrierProtected(LivingEntity living) {
        var neutral = living.getEffect(JujutsucraftModMobEffects.NEUTRALIZATION.get());
        return living.hasEffect(JujutsucraftModMobEffects.DOMAIN_EXPANSION.get())
                || (neutral != null && neutral.getAmplifier() >= 10);
    }

    static boolean mayCutBarrier(ServerLevel level, Entity slash) {
        // JC grants the barrier exception to its native mode-1 projectile only.
        if (slash instanceof ProjectileSlashEntity && worldSlash(slash)) return true;
        if (slash instanceof LivingEntity living && barrierProtected(living)) return false;
        String ownerId = slash.getPersistentData().getString("OWNER_UUID");
        Entity owner = ownerId.isEmpty() ? null : GetEntityFromUUIDProcedure.execute(level, ownerId);
        return !(owner instanceof LivingEntity living) || !barrierProtected(living);
    }

    static boolean isVegetation(BlockState state) {
        return state.getBlock() instanceof BushBlock;
    }

    static boolean eligible(ServerLevel level, BlockPos pos, BlockState state, boolean water, boolean barrierAllowed, double damage) {
        if (state.isAir() || (!water && pureWater(state))) return false;
        // Respect the existing Abyss shell guard even before attempting a world write.
        ResourceLocation id = ForgeRegistries.BLOCKS.getKey(state.getBlock());
        if (id != null && id.getNamespace().equals("abyss") && id.getPath().startsWith("domain_")) return false;
        if (state.is(BARRIER)) return barrierAllowed && damage >= 1.5D;
        double hardness = state.getDestroySpeed(level, pos);
        if (state.is(LOGS) || state.is(PLANKS)) hardness *= .5D;
        if (hardness < 0D) return false;
        // Native liquids are eligible independently of hardness. Only pure water is excluded by the new policy.
        if (state.getBlock() instanceof LiquidBlock) return true;
        // Solid waterlogged blocks still require sufficient cutting strength.
        return hardness < damage;
    }

    static int exposure(ServerLevel level, BlockPos pos, BlockState state, BlockPos.MutableBlockPos probe) {
        int score = 0;
        boolean barrier = state.is(BARRIER);
        for (Direction direction : DIRECTIONS) {
            if (barrier && direction.getAxis() == Direction.Axis.Y) continue;
            probe.set(pos.getX() + direction.getStepX(), pos.getY() + direction.getStepY(), pos.getZ() + direction.getStepZ());
            // Do not load a chunk solely to check a neighbor. Unknown is conservatively treated as closed.
            if (!level.isOutsideBuildHeight(probe.getY()) && level.getChunkSource().getChunkNow(probe.getX() >> 4, probe.getZ() >> 4) == null) {
                score += direction.getAxis() == Direction.Axis.Y ? 1 : 2;
                continue;
            }
            BlockState neighbor = level.getBlockState(probe);
            if (neighbor.canOcclude() || neighbor.getFluidState().isSource()) score += direction.getAxis() == Direction.Axis.Y ? 1 : 2;
        }
        return score;
    }

    static BlockState replacement(BlockState state, boolean water) {
        FluidState fluid = state.getFluidState();
        if (!water && fluid.is(FluidTags.WATER) && !fluid.isEmpty()) return fluid.createLegacyBlock();
        return Blocks.AIR.defaultBlockState();
    }
}
