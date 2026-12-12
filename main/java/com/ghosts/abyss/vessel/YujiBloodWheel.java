package com.ghosts.abyss.vessel;

import com.ghosts.abyss.ability.AbilityScanHandler;
import com.ghosts.abyss.blood.BloodSkillAvailability;
import com.ghosts.abyss.combat.CombatProfiles;
import net.mcreator.jujutsucraft.network.JujutsucraftModVariables;
import net.minecraft.server.level.ServerPlayer;

/** Retain Yuji's existing order and progression, excluding retired universal attacks. */
public final class YujiBloodWheel {
    private YujiBloodWheel() {}
    public static void select(ServerPlayer p,int initial){
        if(AbilityScanHandler.isPermissive()){
            if(!CombatProfiles.removedSlot(initial))YujiProgression.describe(p,initial);
            return;
        }
        var v=p.getCapability(JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY).orElse(null);if(v==null)return;
        int slot=YujiProgression.orderedSlot((int)Math.round(v.PlayerSelectCurseTechnique),p.isShiftKeyDown()?-1:1,v.noChangeTechnique,
            s->!CombatProfiles.removedSlot(s)&&YujiProgression.allowed(p,s)&&BloodSkillAvailability.allowed(p,2100+s));
        if(slot>=0)YujiProgression.describe(p,slot);
    }
}
