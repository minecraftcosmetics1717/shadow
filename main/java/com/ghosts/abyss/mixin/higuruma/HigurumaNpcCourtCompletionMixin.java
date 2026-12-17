package com.ghosts.abyss.mixin.higuruma;

import com.ghosts.abyss.domain.arena.DomainArenaService;
import com.ghosts.abyss.domain.core.DomainDimension;
import com.ghosts.abyss.domain.core.DomainInstance;
import com.ghosts.abyss.domain.core.DomainInstanceManager;
import com.ghosts.abyss.domain.core.DomainLifecycle;
import com.ghosts.abyss.domain.higuruma.HigurumaCourtroom;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.event.TickEvent;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Finish NPC-owned courts through the normal domain lifecycle, never inside tickTrial's loop. */
@Mixin(value = HigurumaCourtroom.class, remap = false)
public abstract class HigurumaNpcCourtCompletionMixin {
    @Shadow @Final private static Map<DomainInstance, ?> COURTS;

    @Shadow
    private static boolean uncontested(ServerLevel level, DomainInstance inst, LivingEntity owner) {
        throw new AssertionError("Mixin shadow");
    }

    // The lifecycle already schedules safe evacuation retries when required.
    @Unique private static final Set<DomainInstance> abyss$endingCourts =
            Collections.newSetFromMap(new IdentityHashMap<>());
    @Unique private static final int abyss$VERDICT_HOLD_TICKS = 20;

    @Inject(method = "onServerTick(Lnet/minecraftforge/event/TickEvent$ServerTickEvent;)V",
            at = @At("RETURN"), remap = false)
    private static void abyss$finishNpcCourt(TickEvent.ServerTickEvent event, CallbackInfo ci) {
        if (event.phase != TickEvent.Phase.END) return;
        ServerLevel level = event.getServer().getLevel(DomainDimension.ID);
        if (level == null) {
            abyss$endingCourts.clear();
            return;
        }
        abyss$endingCourts.removeIf(inst -> DomainInstanceManager.getBySlot(inst.slot) != inst
                || inst.skillDomain != 27.0D);

        // The original tick has finished updating members, trials and verdicts.
        // Snapshot the keys because ending a domain can change arena ownership/state.
        for (DomainInstance inst : List.copyOf(COURTS.keySet())) {
            if (abyss$endingCourts.contains(inst)
                    || inst.skillDomain != 27.0D
                    || DomainInstanceManager.getBySlot(inst.slot) != inst
                    || DomainInstanceManager.getByOwner(inst.ownerId) != inst) continue;
            Object state = COURTS.get(inst);
            if (!(state instanceof CourtAccess court) || !court.abyss$isActive()) continue;

            LivingEntity owner = DomainArenaService.findLivingIn(level, inst.ownerId);
            if (owner == null || owner instanceof ServerPlayer || !uncontested(level, inst, owner)) continue;

            // Native tickTrial increments idleTicks only in the no-trial branch,
            // and resets it on startTrial and finishTrial. A positive hold gives
            // the last verdict time to display without interfering with an active trial.
            if (court.abyss$getIdleTicks() < abyss$VERDICT_HOLD_TICKS) continue;
            Map<UUID, HigurumaCourtroom.Verdict> verdicts = HigurumaCourtroom.completedVerdicts(inst);
            // Use the same set of eligible seated defendants as the original NPC trial loop.
            // NOT_GUILTY is a completed verdict as well.
            boolean pending = court.abyss$getSeats().keySet().stream()
                    .anyMatch(id -> !id.equals(inst.ownerId) && !verdicts.containsKey(id));
            if (pending) continue;

            abyss$endingCourts.add(inst);
            // Existing HigurumaCourtroom cleanup queues completed punishments once,
            // by UUID, after DomainLifecycle releases the arena. Do not queue here.
            DomainLifecycle.end(owner);
        }
    }

    @Mixin(targets = "com.ghosts.abyss.domain.higuruma.HigurumaCourtroom$Court", remap = false)
    public interface CourtAccess {
        @Accessor(value = "active", remap = false)
        boolean abyss$isActive();

        @Accessor(value = "idleTicks", remap = false)
        int abyss$getIdleTicks();

        @Accessor(value = "seats", remap = false)
        Map<UUID, ?> abyss$getSeats();
    }
}
