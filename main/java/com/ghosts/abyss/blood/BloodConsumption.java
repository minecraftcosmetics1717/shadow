package com.ghosts.abyss.blood;

import com.ghosts.abyss.domain.core.DomainDimension;
import com.ghosts.abyss.domain.core.DomainInstanceManager;
import com.ghosts.abyss.vessel.YujiProgression;
import net.mcreator.jujutsucraft.init.JujutsucraftModMobEffects;
import net.mcreator.jujutsucraft.network.JujutsucraftModVariables;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

public final class BloodConsumption {
    private static final TagKey<EntityType<?>> DEATH_PAINTING = TagKey.create(Registries.ENTITY_TYPE, new ResourceLocation("jujutsucraft", "death_painting"));
    private BloodConsumption() {}
    public static boolean deathPainting(LivingEntity e) {
        return e.getType().is(DEATH_PAINTING) || (e instanceof Player p && DeathWombPainting.is(p));
    }
    public static boolean water(ServerPlayer p) {
        var v = p.getCapability(JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY).orElse(null);
        return v != null && (v.SecondTechnique ? v.PlayerCurseTechnique2 : v.PlayerCurseTechnique) == 6D;
    }
    public static boolean immune(ServerPlayer p) {
        if (p.isCreative() || p.isSpectator() || deathPainting(p) || water(p)) return true;
        var v = p.getCapability(JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY).orElse(null);
        if (v != null && (v.PlayerCurseTechnique == 21D || v.PlayerCurseTechnique2 == 21D) && YujiProgression.paintings(p) >= 6) return true;
        if (!p.level().dimension().equals(DomainDimension.ID)) return false;
        var inst = DomainInstanceManager.getByOwner(p.getUUID());
        if (inst == null || !p.getUUID().equals(inst.ownerId) || inst.participants.size() != 1
                || !p.hasEffect(JujutsucraftModMobEffects.DOMAIN_EXPANSION.get())
                || p.getPersistentData().getBoolean("abyss_domain_clashing")) return false;
        double dx = p.getX() - (inst.arenaCenter.getX()+.5), dz = p.getZ() - (inst.arenaCenter.getZ()+.5);
        return dx*dx+dz*dz <= DomainDimension.OUTER_RADIUS * DomainDimension.OUTER_RADIUS;
    }
    /** Resource cost, not a damage event: no armor, Resistance, absorption or hurt cooldown. */
    public static boolean pay(ServerPlayer p, float hp) {
        if (hp <= 0 || immune(p)) return true;
        if (p.getHealth() <= hp) return false;
        p.setHealth(p.getHealth() - hp);
        return true;
    }
}
