package com.ghosts.abyss.mixin;

import com.ghosts.abyss.domain.core.DomainDimension;
import com.ghosts.abyss.domain.surehit.ChimeraShadowGardenSureHit;
import net.mcreator.jujutsucraft.init.JujutsucraftModMobEffects;
import net.mcreator.jujutsucraft.procedures.AIDivinDogProcedure;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.UUID;

/** Only domain-generated copies skip JC-S's per-dog world scan and manual summon upkeep. */
@Pseudo
@Mixin(targets = "net.mcreator.jujutsucrafts.procedures.ShadowDivineAIProcedure", remap = false)
public abstract class ChimeraShadowDogMixin {
    @Unique
    private static final int abyss$LIFETIME = 151;

    @Inject(method = "execute(Lnet/minecraft/world/level/LevelAccessor;DDDLnet/minecraft/world/entity/Entity;)V",
            at = @At("HEAD"), cancellable = true, remap = false)
    private static void abyss$domainDog(LevelAccessor world, double x, double y, double z,
                                       Entity entity, CallbackInfo ci) {
        if (!(world instanceof ServerLevel level) || !(entity instanceof LivingEntity dog)
                || !dog.getPersistentData().getBoolean(ChimeraShadowGardenSureHit.SHADOW_PACK_FLAG)) return;
        ci.cancel();
        var data = dog.getPersistentData();
        Entity resolved = null;
        try {
            resolved = level.getEntity(UUID.fromString(data.getString("OWNER_UUID")));
        } catch (IllegalArgumentException ignored) {
        }
        if (!level.dimension().equals(DomainDimension.ID)
                || !(resolved instanceof LivingEntity owner) || !owner.isAlive() || owner.isRemoved()
                || !owner.hasEffect(JujutsucraftModMobEffects.DOMAIN_EXPANSION.get())
                || owner.getPersistentData().getDouble("skill_domain") != 6D
                || data.getDouble("cntlife") >= abyss$LIFETIME
                || data.getBoolean("flag_despawn") || data.getBoolean("Despawn")) {
            dog.discard();
            return;
        }
        // The same native Divine Dog procedure JC-S ordinarily calls.
        AIDivinDogProcedure.execute(level, x, y, z, dog);
        if (dog.isRemoved()) return;
        data.putDouble("cntlife", data.getDouble("cntlife") + 1D);
        if (dog.tickCount % 20 == 0) {
            dog.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, 200, 0, false, false));
        }
        if (dog.tickCount % 5 == 0) {
            level.sendParticles(ParticleTypes.SQUID_INK, dog.getX(), dog.getY() + .2D, dog.getZ(),
                    6, .3D, .1D, .5D, 0D);
        }
        // Do not subtract additional CE or apply JC-S's manual Shadow Dog effect
        // to the caster: these are copies paid for by Chimera Shadow Garden.
    }
}
