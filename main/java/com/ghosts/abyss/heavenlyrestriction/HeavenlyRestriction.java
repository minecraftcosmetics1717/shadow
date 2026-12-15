package com.ghosts.abyss.heavenlyrestriction;

import net.mcreator.jujutsucraft.entity.FushiguroTojiEntity;
import net.mcreator.jujutsucraft.entity.ZeninMakiCullingGameEntity;
import net.mcreator.jujutsucraft.init.JujutsucraftModMobEffects;
import net.mcreator.jujutsucraft.network.JujutsucraftModVariables;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

/** Match Abyss's existing full-physical restriction predicate, not merely zero current CE. */
public final class HeavenlyRestriction {
    private HeavenlyRestriction() {}
    public static boolean full(Entity entity) {
        if (entity instanceof Player player) {
            var gifted = player.getEffect(JujutsucraftModMobEffects.PHYSICAL_GIFTED_EFFECT.get());
            return gifted != null && gifted.getAmplifier() >= 4
                    && player.getCapability(JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY)
                    .map(v -> v.PlayerCurseTechnique != 0D && v.PlayerCursePowerFormer == 0D).orElse(false);
        }
        return entity instanceof FushiguroTojiEntity || entity instanceof ZeninMakiCullingGameEntity;
    }
    public static boolean shrine(Entity source) {
        if (source == null) return false;
        double id = source.getPersistentData().getDouble("skill_domain");
        if (id == 0D) id = source.getPersistentData().getDouble("select");
        return id == 1D;
    }
    public static int activeTechnique(Player p) {
        return p.getCapability(JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY)
                .map(v -> (int)(v.SecondTechnique ? v.PlayerCurseTechnique2 : v.PlayerCurseTechnique)).orElse(0);
    }
}
