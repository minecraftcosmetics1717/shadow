package com.ghosts.abyss.vessel;

import net.mcreator.jujutsucraft.procedures.CleaveProcedure;
import net.mcreator.jujutsucraft.procedures.DismantleProcedure;
import net.mcreator.jujutsucraft.procedures.OpenProcedure;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.LevelAccessor;

/** Preserve native execution IDs only for the duration of a procedure call.
 *  Yuji keeps his own selected skill, CE cost, and cooldown throughout the cast. */
public final class YujiShrineMoves {
    public static final int DISMANTLE = 2109;
    public static final int DIVINE_FLAME = 2112;
    public static final int CLEAVE = 2115;
    public static final int WERE_YOU_ALWAYS_THIS_WEAK = 2116;
    public static final int SOUL_CUTTING_DISMANTLE = 2117;
    public static final int AUTO_HOMING_PIERCING_BLOOD = 2118;
    private record Cast(ServerPlayer player, int skill, int nativeSkill) {}
    private static final ThreadLocal<Cast> ACTIVE = new ThreadLocal<>();
    private YujiShrineMoves() {}

    public static boolean execute(LevelAccessor world, double x, double y, double z,
                                  ServerPlayer player, int skill) {
        if (skill != DISMANTLE && skill != CLEAVE && skill != SOUL_CUTTING_DISMANTLE
                && skill != DIVINE_FLAME && skill != WERE_YOU_ALWAYS_THIS_WEAK
                && skill != AUTO_HOMING_PIERCING_BLOOD) return false;
        if (!VesselAwakening.isItadori(player) || VesselPossession.isActive(player)
                || !YujiProgression.allowed(player, skill - 2100)) {
            VesselAwakening.clearCast(player);
            return true;
        }
        // Both dispatchers already route here. Retain 2116/2118 throughout
        // the addon calls so they cannot inherit another move's cooldown.
        if (skill == WERE_YOU_ALWAYS_THIS_WEAK || skill == AUTO_HOMING_PIERCING_BLOOD) {
            YujiEndgameAddonMoves.execute(world, x, y, z, player, skill);
            return true;
        }
        var data = player.getPersistentData();
        if (skill == SOUL_CUTTING_DISMANTLE && data.getDouble("cnt1") == 0D) YujiSoulHits.resetCut(player);
        int nativeSkill = skill == DISMANTLE ? 105 : skill == DIVINE_FLAME ? 107 : 106;
        Cast previous = ACTIVE.get();
        ACTIVE.set(new Cast(player, skill, nativeSkill));
        data.putDouble("skill", nativeSkill);
        try {
            if (skill == DISMANTLE) DismantleProcedure.execute(world, x, y, z, player);
            else if (skill == DIVINE_FLAME) {
                YujiEndgameAddonMoves.flameChant(player);
                OpenProcedure.execute(world, player);
            } else if (skill == SOUL_CUTTING_DISMANTLE) {
                YujiSoulHits.runCut(player, () -> CleaveProcedure.execute(world, player));
            } else CleaveProcedure.execute(world, player);
        } finally {
            // A native procedure can legitimately finish by setting skill to zero.
            if (data.getDouble("skill") == nativeSkill) data.putDouble("skill", skill);
            else if (skill == SOUL_CUTTING_DISMANTLE) YujiSoulHits.resetCut(player);
            if (previous == null) ACTIVE.remove(); else ACTIVE.set(previous);
        }
        return true;
    }

    public static int cooldownSkill(ServerPlayer player, int skill) {
        Cast cast = ACTIVE.get();
        return cast != null && cast.player() == player && skill == cast.nativeSkill() ? cast.skill() : skill;
    }

    public static boolean executingYujiDismantle() {
        Cast cast = ACTIVE.get();
        return cast != null && cast.skill() == DISMANTLE;
    }
}
