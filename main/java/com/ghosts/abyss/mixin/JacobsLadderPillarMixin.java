package com.ghosts.abyss.mixin;

import com.ghosts.abyss.angel.JacobsLadderPillarEntity;
import com.ghosts.abyss.angel.JacobsTrumpet;
import net.mcreator.jujutsucraft.entity.EntityJacobsLadderCircleEntity;
import net.mcreator.jujutsucraft.procedures.GetEntityFromUUIDProcedure;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Replace only the native player circle's damaging phase, leaving its setup and NPCs alone. */
@Pseudo
@Mixin(targets = "net.mcreator.jujutsucraft.procedures.AIEntityJacobsLadderProcedure", remap = false)
public abstract class JacobsLadderPillarMixin {
    private static final String PLAYER_CAST = "abyss_jacob_player_cast";
    private static final String PILLAR_STARTED = "abyss_jacob_pillar_started";

    @Inject(method = "execute", at = @At("HEAD"), cancellable = true, remap = false)
    private static void abyss$replacePillar(LevelAccessor world, Entity entity, CallbackInfo ci) {
        if (!(world instanceof ServerLevel server) || !(entity instanceof EntityJacobsLadderCircleEntity circle)) return;
        CompoundTag data = circle.getPersistentData();
        if (data.getBoolean(JacobsTrumpet.CHANNEL_CIRCLE)) {
            Entity owner = GetEntityFromUUIDProcedure.execute(world, data.getString("OWNER_UUID"));
            if (!(owner instanceof ServerPlayer p) || !JacobsTrumpet.ownsCircle(p, circle)) circle.discard();
            else circle.setDeltaMovement(Vec3.ZERO);
            ci.cancel();
            return;
        }
        // The native method owns charge tracking and the first nine release ticks (decorative angels).
        if (!data.getBoolean(PLAYER_CAST)) {
            Entity owner = GetEntityFromUUIDProcedure.execute(world, data.getString("OWNER_UUID"));
            if (!(owner instanceof ServerPlayer)) return;
            data.putBoolean(PLAYER_CAST, true);
        }
        if (data.getDouble("cnt3") == 0D) {
            Entity owner = GetEntityFromUUIDProcedure.execute(world, data.getString("OWNER_UUID"));
            if (owner instanceof ServerPlayer && owner.getPersistentData().contains("y_pos")) {
                data.putDouble("abyss_jacob_target_y", owner.getPersistentData().getDouble("y_pos"));
            }
            return;
        }
        if (data.getDouble("cnt1") < 9D) return;
        if (!data.getBoolean(PILLAR_STARTED)) {
            Entity owner = GetEntityFromUUIDProcedure.execute(world, data.getString("OWNER_UUID"));
            if (!(owner instanceof ServerPlayer player) || !player.isAlive() || player.isSpectator() || player.level() != server) {
                circle.discard();
                ci.cancel();
                return;
            }
            JacobsLadderPillarEntity pillar = new JacobsLadderPillarEntity(server, circle, player);
            if (!server.addFreshEntity(pillar)) return; // Native fallback if another mod rejects the spawn.
            data.putBoolean(PILLAR_STARTED, true);
        }
        circle.setDeltaMovement(Vec3.ZERO);
        data.putDouble("cnt1", data.getDouble("cnt1") + 1D);
        data.putDouble("cnt2", data.getDouble("cnt2") + 1D);
        // Native lifetime: keep the circle/angels until their normal cleanup point.
        if (data.getDouble("cnt2") > 40D) circle.discard();
        ci.cancel();
    }
}
