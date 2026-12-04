package com.ghosts.abyss.effect;

import com.ghosts.abyss.blood.BloodConsumption;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.LivingEntity;

public class BloodPoisoningEffect extends MobEffect {
    private static final String NEXT = "abyss_blood_poison_next";
    public BloodPoisoningEffect() { super(MobEffectCategory.HARMFUL, 0x8B1020); }
    @Override public boolean isDurationEffectTick(int duration, int amplifier) { return true; }
    @Override public void applyEffectTick(LivingEntity e, int amplifier) {
        if (e.level().isClientSide || BloodConsumption.deathPainting(e)) return;
        long now = e.level().getGameTime();
        var d = e.getPersistentData();
        long next = d.getLong(NEXT);
        if (now < next && next - now <= 20) return;
        d.putLong(NEXT, now + 20);
        e.hurt(new DamageSource(e.level().registryAccess().registryOrThrow(Registries.DAMAGE_TYPE)
            .getHolderOrThrow(ResourceKey.create(Registries.DAMAGE_TYPE, new ResourceLocation("abyss", "blood_poisoning")))), e.getMaxHealth() * .05F);
    }
}
