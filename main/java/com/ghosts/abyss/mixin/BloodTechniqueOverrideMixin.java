package com.ghosts.abyss.mixin;

import com.ghosts.abyss.blood.AbyssPiercingBlood;
import com.ghosts.abyss.blood.BloodManipulationEvents;
import com.ghosts.abyss.blood.BloodSkillAvailability;
import com.ghosts.abyss.vessel.VesselAwakening;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets="net.mcreator.jujutsucraft.procedures.CursedTechniqueChosoProcedure",remap=false)
public class BloodTechniqueOverrideMixin {
    @Inject(method="execute",at=@At("HEAD"),cancellable=true,remap=false)
    private static void abyss$replaceBloodTechniques(LevelAccessor world,double x,double y,double z,Entity e,CallbackInfo ci){
        if(!(e instanceof ServerPlayer p))return;
        int skill=(int)e.getPersistentData().getDouble("skill");
        if(skill==1007){ci.cancel();return;}
        // Also stop native blood skills already being executed when rain/water
        // starts. Piercing Blood owns its cleanup and cooldown in its tick.
        if(BloodSkillAvailability.wetBlocked(p,skill)){
            VesselAwakening.clearCast(p);ci.cancel();return;
        }
        if(e.getPersistentData().getDouble("cnt1")==0D && (!BloodSkillAvailability.allowed(p,skill)||!BloodManipulationEvents.payCast(p,skill))){VesselAwakening.clearCast(p);ci.cancel();}
    }
}
