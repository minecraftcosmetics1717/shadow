package com.ghosts.abyss.vessel;

import com.ghosts.abyss.Abyss;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LevelAccessor;
import net.minecraftforge.fml.ModList;

import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.Map;

/** Optional JJSK procedures, resolved lazily; no hard dependency on the addon jar. */
final class YujiEndgameAddonMoves {
    private static final String PACKAGE = "net.mcreator.jujutsucrafts.procedures.";
    private static final Map<String, Method> METHODS = new HashMap<>();
    private static boolean chantUnavailable;

    private YujiEndgameAddonMoves() {}

    private static Method method(String name, Class<?>... types) throws ReflectiveOperationException {
        Method cached = METHODS.get(name);
        if (cached != null) return cached;
        Method resolved = Class.forName(PACKAGE + name).getMethod("execute", types);
        METHODS.put(name, resolved);
        return resolved;
    }

    static void execute(LevelAccessor world, double x, double y, double z,
                        ServerPlayer player, int skill) {
        if (!ModList.get().isLoaded("jujutsucrafts")) {
            VesselAwakening.clearCast(player);
            return;
        }
        String procedure = switch (skill) {
            case YujiShrineMoves.WERE_YOU_ALWAYS_THIS_WEAK -> "SkillCleaveProcedure";
            case YujiShrineMoves.AUTO_HOMING_PIERCING_BLOOD -> "SkillPiercingBloodProcedure";
            default -> null;
        };
        if (procedure == null) return;
        try {
            method(procedure, LevelAccessor.class, double.class, double.class,
                    double.class, Entity.class).invoke(null, world, x, y, z, player);
        } catch (ReflectiveOperationException | LinkageError ex) {
            Abyss.LOGGER.error("Yuji endgame procedure {} failed", procedure, ex);
            VesselAwakening.clearCast(player);
        }
    }

    /** Reproduce JJSK's usual Fuga chant tick while the native 107 ID is scoped. */
    static void flameChant(ServerPlayer player) {
        if (chantUnavailable || !ModList.get().isLoaded("jujutsucrafts")) return;
        try {
            method("FugaChantProcedure", Entity.class).invoke(null, player);
        } catch (ReflectiveOperationException | LinkageError ex) {
            chantUnavailable = true;
            Abyss.LOGGER.warn("Optional JJSK Fuga chant unavailable; native Divine Flame will still run", ex);
        }
    }
}
