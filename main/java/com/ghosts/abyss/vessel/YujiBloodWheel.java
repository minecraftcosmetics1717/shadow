package com.ghosts.abyss.vessel;

import com.ghosts.abyss.ability.AbilityScanHandler;
import com.ghosts.abyss.blood.BloodSkillAvailability;
import net.mcreator.jujutsucraft.network.JujutsucraftModVariables;
import net.minecraft.server.level.ServerPlayer;

/** Keep the existing Yuji ordering, adding only the dynamic resource condition. */
public final class YujiBloodWheel {
    private YujiBloodWheel() {}
    public static void select(ServerPlayer p,int initial){
        if(AbilityScanHandler.isPermissive()){YujiProgression.describe(p,initial);return;}
        var v=p.getCapability(JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY).orElse(null);if(v==null)return;
        int slot=YujiProgression.orderedSlot((int)Math.round(v.PlayerSelectCurseTechnique),p.isShiftKeyDown()?-1:1,v.noChangeTechnique,
            s->YujiProgression.allowed(p,s)&&BloodSkillAvailability.allowed(p,2100+s));
        if(slot>=0)YujiProgression.describe(p,slot);
    }
}
