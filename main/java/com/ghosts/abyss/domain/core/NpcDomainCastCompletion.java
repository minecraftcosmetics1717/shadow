package com.ghosts.abyss.domain.core;

import com.ghosts.abyss.Abyss;
import com.ghosts.abyss.domain.clash.DomainClash;
import com.ghosts.abyss.domain.clash.DomainClashParticipants;
import net.mcreator.jujutsucraft.init.JujutsucraftModMobEffects;
import net.mcreator.jujutsucraft.procedures.ResetCounterProcedure;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Mob;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Complete a domain-opening cast on the replacement NPC, not the removed source entity. */
@Mod.EventBusSubscriber(modid = "abyss", bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class NpcDomainCastCompletion {
    private NpcDomainCastCompletion() {}

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onLivingTick(LivingEvent.LivingTickEvent event) {
        if (!(event.getEntity() instanceof Mob mob)
                || !(mob.level() instanceof ServerLevel level)
                || !level.dimension().equals(DomainDimension.ID)
                || !mob.isAlive() || mob.isRemoved()) return;

        var data = mob.getPersistentData();
        double skill = data.getDouble("skill");
        // Never interrupt ordinary techniques, stuns, or an unfinished domain charge.
        if (skill < 120.0D || skill % 100.0D != 20.0D
                || !data.getBoolean("abyss_domain_handled")
                || data.getBoolean("abyss_domain_transferring")
                || data.getBoolean("abyss_domain_pending")
                || data.getBoolean("abyss_domain_end_scheduled")
                || data.getBoolean("Failed") || data.getBoolean("DomainDefeated")
                || !mob.hasEffect(JujutsucraftModMobEffects.DOMAIN_EXPANSION.get())) return;

        DomainInstance inst = DomainInstanceManager.getByOwner(mob.getUUID());
        if (inst == null) {
            // A challenger may also have been recreated during a cross-dimension join.
            if (!data.getBoolean("abyss_domain_clashing")) return;
            inst = DomainClash.findInstanceContaining(mob.position());
        }
        if (inst == null || !inst.ownerEntryConfirmed
                || DomainInstanceManager.getBySlot(inst.slot) != inst) return;
        DomainClashParticipants.Participant participant = inst.participants.get(mob.getUUID());
        if (participant == null || participant.skillDomain <= 0.0D
                || skill != participant.skillDomain * 100.0D + 20.0D
                || data.getDouble("skill_domain") != participant.skillDomain) return;

        // The arena and its active domain effect now belong to this exact NPC.
        // AbyssDomainCast's post-teleport writes only reached its old entity object.
        // Release the native opening cast, leaving the domain lifecycle untouched.
        data.putDouble("skill", 0.0D);
        data.putDouble("cnt3", 0.0D);
        var cast = JujutsucraftModMobEffects.CURSED_TECHNIQUE.get();
        if (mob.hasEffect(cast)) {
            // JC's ordinary expiration procedure resets its animation/counters.
            mob.removeEffect(cast);
        } else {
            ResetCounterProcedure.execute(mob);
        }
        data.putDouble("cnt_x", 0.0D);
    }
}
