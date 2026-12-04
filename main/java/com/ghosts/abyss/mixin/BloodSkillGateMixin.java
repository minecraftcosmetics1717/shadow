package com.ghosts.abyss.mixin;

import com.ghosts.abyss.ability.AbilityScanHandler;
import com.ghosts.abyss.blood.BloodSkillAvailability;
import net.mcreator.jujutsucraft.init.JujutsucraftModMobEffects;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(targets="net.mcreator.jujutsucraft.procedures.ChangeTechniqueTestProcedure",remap=false)
public abstract class BloodSkillGateMixin {
    // JC's Choso-only Flowing Red Scale restriction uses this exact effect
    // check. Keep every other native skill/advancement check intact.
    @Redirect(method="execute", at=@At(value="INVOKE",
            target="Lnet/minecraft/world/entity/LivingEntity;m_21023_(Lnet/minecraft/world/effect/MobEffect;)Z",
            remap=false), require=1, remap=false)
    private static boolean abyss$allowBloodSkillsDuringRedScale(LivingEntity living, MobEffect effect,
            LevelAccessor world, double x, double y, double z, Entity entity, double ct, double slot) {
        if (ct == 10D && living instanceof ServerPlayer
                && effect == JujutsucraftModMobEffects.DEATH_PAINTING_BLOOD.get()) {
            return false;
        }
        return living.hasEffect(effect);
    }

    @Inject(method="execute",at=@At("RETURN"),cancellable=true,remap=false)
    private static void abyss$bloodGate(LevelAccessor w,double x,double y,double z,Entity e,double ct,double slot,CallbackInfoReturnable<Boolean> cir){
        if(e instanceof ServerPlayer p && ct==10D && !AbilityScanHandler.isPermissive() && !BloodSkillAvailability.allowed(p,1000+(int)slot))cir.setReturnValue(true);
    }
}
