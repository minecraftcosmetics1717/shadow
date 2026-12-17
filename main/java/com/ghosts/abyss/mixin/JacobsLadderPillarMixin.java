package com.ghosts.abyss.mixin;

import com.ghosts.abyss.angel.JacobsLadderPillarEntity;
import com.ghosts.abyss.angel.JacobsTrumpet;
import net.mcreator.jujutsucraft.entity.EntityJacobsLadderCircleEntity;
import net.mcreator.jujutsucraft.procedures.GetEntityFromUUIDProcedure;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Keep native cast/charge and angel decorations; share the damaging pillar for players and NPCs. */
@Pseudo
@Mixin(targets = "net.mcreator.jujutsucraft.procedures.AIEntityJacobsLadderProcedure", remap = false)
public abstract class JacobsLadderPillarMixin {
    private static final String PLAYER_CAST = "abyss_jacob_player_cast";
    private static final String NPC_CAST = "abyss_jacob_npc_cast";
    private static final String PILLAR_STARTED = "abyss_jacob_pillar_started";

    @Inject(method = "execute", at = @At("HEAD"), cancellable = true, remap = false)
    private static void abyss$replacePillar(LevelAccessor world, Entity entity, CallbackInfo ci) {
        if (!(world instanceof ServerLevel server) || !(entity instanceof EntityJacobsLadderCircleEntity circle)) return;
        CompoundTag data = circle.getPersistentData();
        Entity owner = GetEntityFromUUIDProcedure.execute(world, data.getString("OWNER_UUID"));
        if (data.getBoolean(JacobsTrumpet.CHANNEL_CIRCLE)) {
            if (!(owner instanceof ServerPlayer p) || !JacobsTrumpet.ownsCircle(p, circle)) circle.discard();
            else circle.setDeltaMovement(Vec3.ZERO);
            ci.cancel();
            return;
        }
        if (!data.getBoolean(PLAYER_CAST) && !data.getBoolean(NPC_CAST)) {
            if (owner instanceof ServerPlayer) data.putBoolean(PLAYER_CAST, true);
            else if (owner instanceof Mob) data.putBoolean(NPC_CAST, true);
            else return;
        }
        if (data.getBoolean(NPC_CAST) && (!(owner instanceof Mob mob) || !mob.isAlive()
                || mob.isRemoved() || mob.level() != server)) {
            circle.discard();
            ci.cancel();
            return;
        }
        // The native circle follows the aim during charging, then locks in place.
        if (data.getDouble("cnt3") == 0D) {
            if (owner instanceof LivingEntity living && living.getPersistentData().contains("y_pos")) {
                double targetY = living.getPersistentData().getDouble("y_pos");
                if (Double.isFinite(targetY)) data.putDouble("abyss_jacob_target_y", targetY);
            }
            return;
        }
        // The first nine release ticks still spawn JC's decorative angels.
        if (data.getDouble("cnt1") < 9D) return;
        if (!data.getBoolean(PILLAR_STARTED)) {
            if (!(owner instanceof LivingEntity living) || !living.isAlive() || living.isSpectator()
                    || living.level() != server || !(living instanceof ServerPlayer || living instanceof Mob)) {
                circle.discard();
                ci.cancel();
                return;
            }
            JacobsLadderPillarEntity pillar = new JacobsLadderPillarEntity(server, circle, living);
            if (!server.addFreshEntity(pillar)) return; // Native fallback if another mod rejects spawn.
            data.putBoolean(PILLAR_STARTED, true);
        }
        circle.setDeltaMovement(Vec3.ZERO);
        data.putDouble("cnt1", data.getDouble("cnt1") + 1D);
        data.putDouble("cnt2", data.getDouble("cnt2") + 1D);
        if (data.getDouble("cnt2") > 40D) circle.discard();
        ci.cancel();
    }
}
