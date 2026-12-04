package com.ghosts.abyss.blood;

import com.ghosts.abyss.effect.ModEffects;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Entity;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerLevel;
import net.mcreator.jujutsucraft.entity.BloodBallEntity;
import java.util.UUID;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid="abyss", bus=Mod.EventBusSubscriber.Bus.FORGE)
public final class BloodPoisoningHandler {
    private static final ResourceKey<DamageType> CURSE_DAMAGE = ResourceKey.create(Registries.DAMAGE_TYPE, new ResourceLocation("jujutsucraft", "damage_curse"));
    private BloodPoisoningHandler() {}
    public static boolean bloodAttack(int skill) {
        return switch(skill) {case 1005, 1007, 1008, 1011, 1016, 1018, 1019, 2113, 2114, 2118 -> true; default -> false;};
    }
    public static void apply(ServerPlayer attacker, LivingEntity victim) {
        if (attacker == victim || !victim.isAlive() || !BloodConsumption.deathPainting(attacker) || BloodConsumption.deathPainting(victim) || BloodConsumption.water(attacker)) return;
        victim.addEffect(new MobEffectInstance(ModEffects.BLOOD_POISONING.get(), 100, 0, false, true, true), attacker);
    }
    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void onDamage(LivingDamageEvent e) {
        if (e.isCanceled() || e.getAmount() <= 0 || e.getEntity().level().isClientSide || !e.getSource().is(CURSE_DAMAGE)) return;
        Entity source = e.getSource().getEntity();
        if (source == null) return;
        ServerPlayer p;
        if (source instanceof ServerPlayer player) p = player;
        else {
            if (!(source.level() instanceof ServerLevel level)) return;
            try {
                Entity owner = level.getEntity(UUID.fromString(source.getPersistentData().getString("OWNER_UUID")));
                if (!(owner instanceof ServerPlayer player)) return;
                p = player;
            } catch (IllegalArgumentException ex) { return; }
        }
        int skill = (int)source.getPersistentData().getDouble("skill");
        // JC's Convergence balls keep the creation skill (1006) when Supernova detonates them.
        if (source instanceof BloodBallEntity || bloodAttack(skill)) apply(p, e.getEntity());
    }
}
