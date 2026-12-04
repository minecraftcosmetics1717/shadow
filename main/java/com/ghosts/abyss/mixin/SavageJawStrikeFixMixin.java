package com.ghosts.abyss.mixin;

import com.ghosts.abyss.technique.TechniqueCooldownManager;
import com.ghosts.abyss.tenshadows.TenShadowsAddonSkills;
import net.mcreator.jujutsucraft.init.JujutsucraftModMobEffects;
import net.mcreator.jujutsucraft.procedures.ParticleGeneratorCircleProcedure;
import net.mcreator.jujutsucraft.procedures.ReturnEntitySizeProcedure;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Preserve the original effect behavior, excluding its untargeted /clear command. */
@Pseudo
@Mixin(targets = "net.mcreator.jujutsucrafts.procedures.SavageJawStrikeOnEffectActiveTickProcedure", remap = false)
public abstract class SavageJawStrikeFixMixin {
    @Inject(method = "execute", at = @At("HEAD"), cancellable = true, remap = false)
    private static void abyss$safeSavageEffect(LevelAccessor world, double x, double y, double z,
                                               Entity entity, CallbackInfo ci) {
        ci.cancel();
        if (!(entity instanceof LivingEntity living)) return;
        if (!living.level().isClientSide) {
            living.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, 10, 0, false, false));
        }
        if (entity.getPersistentData().getDouble("skill") == 0D) {
            double range = ReturnEntitySizeProcedure.execute(entity);
            ParticleGeneratorCircleProcedure.execute(world,
                    range, 90D, 0.5D * range, 0.75D * range, 0.25D * range,
                    entity.getX(), entity.getX(), entity.getY(),
                    entity.getY() + Math.random() * range, 0D,
                    entity.getZ(), entity.getZ(), "jujutsucraft:particle_curse_power_blue");
        }
        var unstable = living.getEffect(JujutsucraftModMobEffects.UNSTABLE.get());
        if (!living.level().isClientSide && unstable != null && unstable.getDuration() >= 50) {
            var savage = TenShadowsAddonSkills.savageEffect();
            if (savage != null) living.removeEffect(savage);
        }
        if (living instanceof ServerPlayer player) TenShadowsAddonSkills.refreshSavageSelection(player);
    }

    /** Preserve the 15-second end cooldown, even if another skill is selected. */
    @Pseudo
    @Mixin(targets = "net.mcreator.jujutsucrafts.procedures.SavageJawStrikeEffectExpiresProcedure", remap = false)
    public static abstract class Expire {
        @Inject(method = "execute", at = @At("HEAD"), cancellable = true, remap = false)
        private static void abyss$savageCooldown(LevelAccessor world, Entity entity, CallbackInfo ci) {
            if (!(entity instanceof ServerPlayer player)) return;
            if (!player.isCreative()) {
                TechniqueCooldownManager.startCooldown(player, TenShadowsAddonSkills.SAVAGE_JAW,
                        TenShadowsAddonSkills.SAVAGE_JAW_END_COOLDOWN);
            }
            TenShadowsAddonSkills.refreshSavageSelection(player);
            ci.cancel();
        }
    }
}
