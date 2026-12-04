package com.ghosts.abyss.mixin;

import com.ghosts.abyss.blood.BloodSkillAvailability;
import com.ghosts.abyss.blood.BloodManipulationEvents;
import com.ghosts.abyss.vessel.VesselAwakening;
import com.ghosts.abyss.vessel.VesselPossession;
import com.ghosts.abyss.vessel.YujiProgression;
import net.mcreator.jujutsucraft.network.JujutsucraftModVariables;
import net.mcreator.jujutsucraft.init.JujutsucraftModMobEffects;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets="net.mcreator.jujutsucraft.procedures.StartCursedTechniqueProcedure",priority=20000,remap=false)
public abstract class VesselSkillStartMixin {
    @Inject(method="execute",at=@At("HEAD"),cancellable=true,remap=false)
    private static void abyss$gate(LevelAccessor w,double x,double y,double z,Entity entity,CallbackInfo ci){
        if(!(entity instanceof ServerPlayer p))return;
        var vars=p.getCapability(JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY).orElse(null);if(vars==null)return;
        double ct=vars.SecondTechnique?vars.PlayerCurseTechnique2:vars.PlayerCurseTechnique;int slot=(int)vars.PlayerSelectCurseTechnique;
        if(VesselAwakening.isAwakening(p)||VesselPossession.isActive(p)||(ct==21&&slot!=20&&slot!=21&&!YujiProgression.allowed(p,slot))
            ||(VesselAwakening.isItadori(p)&&p.hasEffect(JujutsucraftModMobEffects.SUKUNA_EFFECT.get()))
            ||((ct==10||ct==21)&&!BloodSkillAvailability.allowed(p,(int)ct*100+slot))
            ||(ct==10&&!BloodManipulationEvents.canPay(p,1000+slot))){
            p.getPersistentData().putBoolean("PRESS_Z",false);ci.cancel();
        }
    }
}
