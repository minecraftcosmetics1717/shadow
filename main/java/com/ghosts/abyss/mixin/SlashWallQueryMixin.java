package com.ghosts.abyss.mixin;

import com.ghosts.abyss.optimization.slash.SlashBlockQueries;
import com.ghosts.abyss.technique.shrine.slash.SlashTerrainRules;
import net.mcreator.jujutsucraft.procedures.ReturnEntitySizeProcedure;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets = "net.mcreator.jujutsucraft.procedures.ProjectileSlashInsideWallProcedure", remap = false)
public class SlashWallQueryMixin {
    @Inject(method = "execute(Lnet/minecraft/world/level/LevelAccessor;DDDLnet/minecraft/world/entity/Entity;Z)Z",
            at = @At("HEAD"), cancellable = true, require = 0, remap = false)
    private static void abyss$fastWallQuery(LevelAccessor world, double x, double y, double z,
                                            Entity entity, boolean vertical, CallbackInfoReturnable<Boolean> cir) {
        if (!(world instanceof Level level) || !SlashBlockQueries.safeThread(level) || !SlashBlockQueries.isSlash(entity)) return;
        if (SlashTerrainRules.removesWater(entity)) {
            Boolean hit = SlashBlockQueries.insideWall(level, x, y, z, entity, vertical);
            if (hit != null) cir.setReturnValue(hit);
            return;
        }
        if (!Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z)
                || Math.abs(x) > 30_000_000 || Math.abs(y) > 30_000_000 || Math.abs(z) > 30_000_000) return;
        double size = Math.max(ReturnEntitySizeProcedure.execute(entity), 1D);
        if (!Double.isFinite(size)) return;
        long samples = Math.max(Math.round(6D * size), 2L);
        if (samples > 8192) return;
        SlashBlockQueries.AirProbe probe = new SlashBlockQueries.AirProbe(level);
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int ray = 0; ray < 2; ray++) {
            double yaw = Math.toRadians(vertical ? entity.getYRot() + 90F : entity.getYRot() + (ray == 0 ? 0F : 180F));
            double pitch = Math.toRadians(vertical ? entity.getXRot() + (ray == 0 ? 90F : -90F) : 0D);
            double vx = Math.cos(yaw) * Math.cos(pitch), vy = -Math.sin(pitch), vz = Math.sin(yaw) * Math.cos(pitch);
            int px = 0, py = 0, pz = 0;
            boolean previous = false;
            for (int i = 1; i <= samples; i++) {
                double d = i * .5D;
                int bx = Mth.floor(x + vx * d), by = Mth.floor(y + vy * d), bz = Mth.floor(z + vz * d);
                if (previous && bx == px && by == py && bz == pz) continue;
                previous = true; px = bx; py = by; pz = bz;
                if (probe.knownAir(bx, by, bz)) continue;
                BlockState state = level.getBlockState(pos.set(bx, by, bz));
                if (!state.isAir() && !SlashTerrainRules.transparentWater(entity, state)) {
                    cir.setReturnValue(true); return;
                }
            }
        }
        cir.setReturnValue(false);
    }
}
