package com.ghosts.abyss.tenshadows;

import com.ghosts.abyss.Abyss;
import net.mcreator.jujutsucraft.init.JujutsucraftModAttributes;
import net.mcreator.jujutsucraft.procedures.PlayAnimationProcedure;
import net.mcreator.jujutsucraft.procedures.SetRangedAmmoProcedure;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraftforge.registries.ForgeRegistries;

/** Abyss owns these two casts. Reuse JJSK's registered entities and their existing AI. */
public final class TenShadowsAddonMoves {
    private TenShadowsAddonMoves() {}

    public static void summon(ServerPlayer player, int skill) {
        boolean dogs = skill == TenShadowsAddonSkills.SHADOW_DOG;
        String path = dogs ? "divine_dog_shadow" : "the_wells_unknown_abyss";
        EntityType<?> type = ForgeRegistries.ENTITY_TYPES.getValue(new ResourceLocation("jujutsucrafts", path));
        var data = player.getPersistentData();
        if (type == null) {
            Abyss.LOGGER.warn("Ten Shadows addon summon type missing: {}", path);
            data.putDouble("skill", 0D);
            return;
        }
        ServerLevel level = player.serverLevel();
        int tick = (int) data.getDouble("cnt1") + 1;
        data.putDouble("cnt1", tick);
        if (!dogs && tick == 1) {
            var animation = player.getAttribute(JujutsucraftModAttributes.ANIMATION_1.get());
            if (animation != null) {
                animation.setBaseValue(20D);
                PlayAnimationProcedure.execute(level, player);
            }
        }
        double spread = tick < 10 ? .5D : 2D;
        level.sendParticles(ParticleTypes.SQUID_INK, player.getX(), player.getY(),
                player.getZ(), 100, spread, 0D, spread, 0D);
        if (tick == 17) {
            int count = dogs ? 8 : 3;
            for (int i = 0; i < count; i++) {
                int dx = level.random.nextInt(7) - 3;
                int dz = level.random.nextInt(7) - 3;
                BlockPos pos = BlockPos.containing(player.getX() + dx, player.getY(), player.getZ() + dz);
                Entity summoned = type.spawn(level, pos, MobSpawnType.MOB_SUMMONED);
                if (summoned == null) continue;
                if (!dogs) SetRangedAmmoProcedure.execute(player, summoned);
                if (data.getDouble("friend_num") == 0D) data.putDouble("friend_num", 1D + level.random.nextDouble());
                var tag = summoned.getPersistentData();
                double friend = data.getDouble("friend_num");
                tag.putDouble("friend_num", friend);
                tag.putDouble("friend_num2", friend);
                tag.putDouble("friend_num_worker", friend);
                tag.putString("OWNER_UUID", player.getStringUUID());
                tag.putDouble("Player", data.getDouble("Player"));
                tag.putDouble("JujutsuSorcerer", data.getDouble("JujutsuSorcerer"));
                tag.putDouble("CurseUser", data.getDouble("CurseUser"));
                tag.putDouble("BaseCursePower", dogs ? 0D : data.getDouble("cnt10") / 3D);
                tag.putBoolean("Ambush", true);
                if (!dogs) WellsSummonTracker.register(player, summoned);
                summoned.setYRot(player.getYRot());
                summoned.setXRot(player.getXRot());
                summoned.yRotO = player.getYRot();
                summoned.xRotO = player.getXRot();
                if (summoned instanceof LivingEntity living) {
                    living.setYHeadRot(player.getYRot());
                    living.setYBodyRot(player.getYRot());
                    living.yHeadRotO = player.getYRot();
                    living.yBodyRotO = player.getYRot();
                }
            }
        }
        if (tick >= 20) data.putDouble("skill", 0D);
    }
}
