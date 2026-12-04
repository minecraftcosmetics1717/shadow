package com.ghosts.abyss.blood;

import com.ghosts.abyss.ability.AbilityScanHandler;
import net.mcreator.jujutsucraft.network.JujutsucraftModVariables;
import net.mcreator.jujutsucraft.init.JujutsucraftModMobEffects;
import net.mcreator.jujutsucraft.procedures.KeyChangeTechniqueOnKeyPressedProcedure;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid="abyss",bus=Mod.EventBusSubscriber.Bus.FORGE)
public final class BloodSkillAvailability {
    public static final boolean CONVERGENCE_DEATH_PAINTING_ONLY=true;
    private BloodSkillAvailability() {}
    /** Rain contact/water disables external blood skills, not domains.
     * Flowing Red Scale and Blood Meteorite work in rain.
     * Underwater, Flowing Red Scale can still be switched OFF. */
    public static boolean wetBlocked(ServerPlayer p, int skill) {
        if (skill < 1005 || skill > 1019 || BloodConsumption.water(p)
                || !p.isInWaterOrRain()) return false;
        if (skill == BloodAddonSkills.BLOOD_METEORITE && !p.isInWater()) return false;
        return skill != 1009 || (p.isInWater()
                && !p.hasEffect(JujutsucraftModMobEffects.DEATH_PAINTING_BLOOD.get()));
    }
    public static boolean allowed(ServerPlayer p,int skill){
        if (BloodAddonSkills.isAddonSkill(skill) && !BloodAddonSkills.isLoaded()) return false;
        if (wetBlocked(p, skill)) return false;
        return switch(skill){
            case 1006 -> !CONVERGENCE_DEATH_PAINTING_ONLY || BloodConsumption.deathPainting(p) || BloodConsumption.water(p);
            case 1007,2113 -> BloodReserveManager.available(p);
            case 1008 -> BloodReserveManager.ball(p)!=null;
            default -> true;
        };
    }
    @SubscribeEvent public static void logout(PlayerEvent.PlayerLoggedOutEvent e) {
        if(e.getEntity() instanceof ServerPlayer p) {
            // Don't send pose packets to a closing connection.
            PiercingBloodBeam.stop(p);
        }
    }
    @SubscribeEvent public static void refresh(TickEvent.PlayerTickEvent e){
        if(e.phase!=TickEvent.Phase.END||!(e.player instanceof ServerPlayer p)||p.tickCount%2!=0||!p.isAlive())return;
        if(p.getPersistentData().getDouble("skill")!=0||AbyssPiercingBlood.isRunning(p)||AbilityScanHandler.isPermissive())return;
        var v=p.getCapability(JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY).orElse(null);if(v==null)return;
        int ct=(int)(v.SecondTechnique?v.PlayerCurseTechnique2:v.PlayerCurseTechnique);
        if(ct!=10&&ct!=21)return;
        int skill=ct*100+(int)v.PlayerSelectCurseTechnique;
        if(!allowed(p,skill)){v.noChangeTechnique=true;KeyChangeTechniqueOnKeyPressedProcedure.execute(p.level(),p.getX(),p.getY(),p.getZ(),p);}
    }
}
