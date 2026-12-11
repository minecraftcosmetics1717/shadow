package com.ghosts.abyss.domain.surehit;

import com.ghosts.abyss.domain.decorations.RyuDomainDecorations;
import com.ghosts.abyss.domain.arena.DomainArenaService;
import com.ghosts.abyss.domain.clash.DomainClash;
import com.ghosts.abyss.domain.clash.DomainClashParticipants;
import com.ghosts.abyss.domain.core.DomainDimension;
import com.ghosts.abyss.domain.core.DomainEvents;
import com.ghosts.abyss.domain.core.DomainInstance;
import com.ghosts.abyss.domain.core.DomainInstanceManager;
import com.ghosts.abyss.domain.decorations.SukunaDomainParticles;
import net.mcreator.jujutsucraft.procedures.DomainActiveProcedure;
import net.mcreator.jujutsucraft.procedures.TsukumoDomainExpansionActiveProcedure;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.registries.ForgeRegistries;

public final class DomainSureHit {
    private DomainSureHit() {}

    public static void tick(ServerLevel domainLevel) {
        if (!domainLevel.dimension().equals(DomainDimension.ID)) return;
        for (int slot = 0; slot < DomainDimension.MAX_SLOTS; slot++) {
            DomainInstance inst = DomainInstanceManager.getBySlot(slot);
            if (inst == null) continue;
            // Ryu decorations must continue updating during clashes.
            for (DomainClashParticipants.Participant participant : inst.participants.all()) {
                if ((int) participant.skillDomain != 12) continue;
                LivingEntity ryu = DomainArenaService.findLivingIn(domainLevel, participant.entityId);
                if (ryu == null || !ryu.isAlive() || ryu.getPersistentData().getBoolean("DomainDefeated")) continue;
                RyuDomainDecorations.tick(domainLevel, inst, ryu);
            }
            LivingEntity owner = DomainArenaService.findLivingIn(domainLevel, inst.ownerId);
            if (owner == null || !owner.isAlive()) continue;
            MobEffect domainEffect = ForgeRegistries.MOB_EFFECTS.getValue(DomainEvents.DOMAIN_EFFECT_ID);
            boolean abyssFastCast = inst.skillDomain == 4.0 || inst.skillDomain == 8.0
                    || inst.skillDomain == 9.0 || inst.skillDomain == 15.0;
            if (!abyssFastCast && (domainEffect == null || !owner.hasEffect(domainEffect))) continue;
            LivingEntity challenger = DomainClash.findActiveDomainInArena(domainLevel, inst, inst.ownerId);
            if (challenger != null) {
                if ((int) inst.skillDomain == 8) DagonDomainFish.clear(domainLevel, inst);
                ChimeraShadowGardenSureHit.unsummonForClash(domainLevel, inst);
                continue;
            }
            if (owner.getPersistentData().getBoolean("Failed") || owner.getPersistentData().getBoolean("DomainDefeated")) continue;
            double skill = inst.skillDomain;
            if (skill <= 0.0) continue;
            var data = owner.getPersistentData();
            data.putDouble("skill_domain", skill);
            data.putDouble("x_pos_doma", inst.arenaCenter.getX() + 0.5);
            data.putDouble("y_pos_doma", inst.arenaCenter.getY() + 2);
            data.putDouble("z_pos_doma", inst.arenaCenter.getZ() + 0.5);
            if (skill == 8.0 && owner.tickCount % 100 == 0) {
                double jcRadius = net.mcreator.jujutsucraft.network.JujutsucraftModVariables.MapVariables.get(domainLevel).DomainExpansionRadius;
                com.ghosts.abyss.Abyss.LOGGER.info(
                        "[Abyss Dagon] owner={}, slot={}, ownerPos={}, arenaCenter={}, jcRadius={}, abyssRadius={}, domainX={}, domainY={}, domainZ={}",
                        owner.getName().getString(), inst.slot, owner.position(), inst.arenaCenter,
                        jcRadius, DomainDimension.INNER_RADIUS, data.getDouble("x_pos_doma"),
                        data.getDouble("y_pos_doma"), data.getDouble("z_pos_doma"));
            }
            DomainNeutralization.refresh(domainLevel, inst);
            if (skill == 1.0D) {
                SukunaDomainParticles.tick(domainLevel, owner,
                        new Vec3(inst.arenaCenter.getX() + .5D, inst.arenaCenter.getY() + 2D,
                                inst.arenaCenter.getZ() + .5D), DomainDimension.INNER_RADIUS);
            }
            var mapVars = net.mcreator.jujutsucraft.network.JujutsucraftModVariables.MapVariables.get(domainLevel);
            double originalRadius = mapVars.DomainExpansionRadius;
            double targetRadius = skill == 8.0 ? 22.0 : DomainDimension.INNER_RADIUS;
            try {
                mapVars.DomainExpansionRadius = targetRadius;
                if (skill == 8.0D) {
                    DagonDomainFish.spawnGroup(domainLevel, inst, owner);
                } else if (skill == 6.0D) {
                    ChimeraShadowGardenSureHit.tick(domainLevel, inst, owner);
                } else if (skill == 9.0D) {
                    if (domainLevel.getGameTime() % 5L == 0L) TsukumoDomainExpansionActiveProcedure.execute(domainLevel, owner);
                } else if (skill == 12.0D) {
                    // Ryu: decoration only.
                } else if (skill == 27.0D) {
                    // Higuruma: Abyss manages trials.
                } else if (AngelDomainSureHit.selected(inst, owner)) {
                    AngelDomainSureHit.tick(domainLevel, inst, owner);
                } else {
                    DomainActiveProcedure.execute(domainLevel, owner.getX(), owner.getY(), owner.getZ(), owner);
                }
            } finally {
                mapVars.DomainExpansionRadius = originalRadius;
            }
        }
        AngelDomainSureHit.finishTick(domainLevel);
    }
}
