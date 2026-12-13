package com.ghosts.abyss.combat.chain;

import com.ghosts.abyss.domain.core.DomainDimension;
import com.ghosts.abyss.quest.QuestDimension;
import com.ghosts.abyss.terrain.StructuralResistance;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.registries.ForgeRegistries;

/** Direct chain contacts only; never excavates adjacent blocks merely to reduce support. */
final class ChainTerrain {
    static final double REGULAR_POWER = 4.5D, COMBINED_POWER = 6D;
    static final double REGULAR_BUDGET = 30D, COMBINED_BUDGET = 45D;
    // A bounded burst reserve, replenished by ongoing movement. No per-deployment
    // exhaustion that leaves a held chain unable to break any more blocks.
    static final double REGULAR_REFILL_PER_MOVING_TICK = 6D,
            COMBINED_REFILL_PER_MOVING_TICK = 8D;
    static final int MAX_WRITES_PER_TICK = 3;
    private static final TagKey<Block> JC_BARRIER = TagKey.create(Registries.BLOCK,
            new ResourceLocation("jujutsucraft", "barrier"));
    private ChainTerrain() {}

    static final class Budget {
        double remaining;
        int writes;
        final boolean combined;
        Budget(boolean combined) {
            this.combined = combined;
            remaining = combined ? COMBINED_BUDGET : REGULAR_BUDGET;
        }
        void beginTick(boolean moving) {
            writes = moving ? MAX_WRITES_PER_TICK : 0;
            if (moving) remaining = Math.min(combined ? COMBINED_BUDGET : REGULAR_BUDGET,
                    remaining + (combined ? COMBINED_REFILL_PER_MOVING_TICK : REGULAR_REFILL_PER_MOVING_TICK));
        }
        boolean canWrite() { return writes > 0 && remaining >= 1D; }
        boolean tryBreak(ServerPlayer owner, BlockPos pos) {
            ServerLevel level = owner.serverLevel();
            if (writes <= 0 || remaining < 1D || !level.getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING)
                    || level.dimension().equals(DomainDimension.ID) || QuestDimension.isQuestWorld(level)
                    || !level.isInWorldBounds(pos) || !level.hasChunkAt(pos) || !level.mayInteract(owner, pos)
                    || !owner.mayBuild()) return false;
            BlockState state = level.getBlockState(pos);
            if (state.isAir() || state.hasBlockEntity() || state.is(JC_BARRIER)
                    || state.getBlock() instanceof LiquidBlock || !state.getFluidState().isEmpty()) return false;
            ResourceLocation id = ForgeRegistries.BLOCKS.getKey(state.getBlock());
            if (id != null && "abyss".equals(id.getNamespace()) && id.getPath().startsWith("domain_")) return false;
            double hardness = StructuralResistance.materialHardness(level, pos, state);
            double resistance = StructuralResistance.effective(hardness,
                    StructuralResistance.support(level, pos, new BlockPos.MutableBlockPos()));
            double cost = 1D + resistance;
            if (!Double.isFinite(resistance) || resistance > (combined ? COMBINED_POWER : REGULAR_POWER)
                    || cost > remaining) return false;
            if (MinecraftForge.EVENT_BUS.post(new BlockEvent.BreakEvent(level, pos, state, owner))) return false;
            if (level.getBlockState(pos) != state || !level.destroyBlock(pos, false, owner)) return false;
            remaining -= cost;
            writes--;
            return true;
        }
    }
}
