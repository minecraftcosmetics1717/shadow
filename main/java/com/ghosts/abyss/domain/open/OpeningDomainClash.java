package com.ghosts.abyss.domain.open;

import com.ghosts.abyss.AbyssGamerules;
import com.ghosts.abyss.angel.TechniqueExtinguishment;
import com.ghosts.abyss.domain.arena.DomainArenaService;
import com.ghosts.abyss.domain.clash.DomainClash;
import com.ghosts.abyss.domain.clash.DomainClashPower;
import com.ghosts.abyss.domain.core.AbyssDomainCast;
import com.ghosts.abyss.domain.core.DomainBreakSound;
import com.ghosts.abyss.domain.core.DomainCooldown;
import com.ghosts.abyss.domain.core.DomainDimension;
import com.ghosts.abyss.domain.core.DomainInstance;
import com.ghosts.abyss.domain.core.DomainInstanceManager;
import com.ghosts.abyss.domain.core.DomainLifecycle;
import com.ghosts.abyss.domain.expansion.DomainCastWarning;
import com.ghosts.abyss.mixin.domain.OpeningDomainStartAccessor;
import com.ghosts.abyss.mixin.domain.OpeningDomainCastAccessor;
import com.ghosts.abyss.technique.TechniqueCooldownManager;
import net.mcreator.jujutsucraft.init.JujutsucraftModMobEffects;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/** Server-thread coordination for custom-domain casts that overlap during the warning.
 * Resolve on the first successful commitment tick, never on a second hold deadline. */
@Mod.EventBusSubscriber(modid = "abyss", bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class OpeningDomainClash {
    private static final String RESERVED_SKILL = "abyss_opening_reserved_skill";
    private record Charge(LivingEntity caster, ServerLevel level, double domainId, boolean open, int firstTick, int tick) {}
    private record Paid(LivingEntity caster, ServerLevel level, double domainId, boolean open,
                        Vec3 center, double catchRadius, int firstTick, int tick) {}
    private record Conversion(UUID winner, ServerLevel origin) {}
    private static final Map<UUID, Charge> CHARGES = new HashMap<>();
    private static final Map<UUID, Paid> PAID = new LinkedHashMap<>();
    private static final Map<DomainInstance, UUID> OPEN_CONTENDERS = new IdentityHashMap<>();
    private static final Map<DomainInstance, Conversion> CONVERSIONS = new IdentityHashMap<>();
    private static boolean dispatching;
    private OpeningDomainClash() {}

    private static boolean live(LivingEntity caster, ServerLevel level) {
        return caster.isAlive() && !caster.isRemoved() && !caster.isSpectator()
                && caster.level() == level && level.getEntity(caster.getUUID()) == caster
                && !DomainCooldown.cannotExpand(caster)
                && !caster.hasEffect(JujutsucraftModMobEffects.STUN.get())
                && !TechniqueExtinguishment.blocked(caster)
                && DomainInstanceManager.getByOwner(caster.getUUID()) == null
                && !OpenDomainLifecycle.isActive(caster.getUUID());
    }
    private static boolean charging(Charge c, int now) {
        var data = c.caster().getPersistentData();
        return now - c.tick() <= 1 && live(c.caster(), c.level())
                && data.getDouble("skill") == c.domainId() * 100D + 20D
                && data.getDouble("cnt3") > 0D && data.getDouble("cnt3") < AbyssDomainCast.LONG_PRESS_MAX
                && (!(c.caster() instanceof Player) || data.getBoolean("PRESS_Z"))
                && !data.getBoolean("abyss_domain_committed")
                && c.caster().hasEffect(JujutsucraftModMobEffects.CURSED_TECHNIQUE.get())
                && c.open() == OpenDomainDominance.selectedOpen(c.caster(), c.domainId());
    }
    private static boolean ready(Paid p) {
        var d = p.caster().getPersistentData();
        return live(p.caster(), p.level()) && d.getBoolean("abyss_domain_committed")
                && d.getDouble("skill") == p.domainId() * 100D + 20D
                && p.caster().hasEffect(JujutsucraftModMobEffects.CURSED_TECHNIQUE.get())
                && p.open() == OpenDomainDominance.selectedOpen(p.caster(), p.domainId());
    }
    private static boolean near(LivingEntity a, LivingEntity b) {
        return a.level() == b.level() && a.distanceToSqr(b) <=
                (double) AbyssDomainCast.OVERWORLD_RADIUS * AbyssDomainCast.OVERWORLD_RADIUS;
    }
    private static boolean eligible(LivingEntity closed, double id, LivingEntity open) {
        return near(closed, open) && DomainClashPower.canCounterOpening(closed, id, open, 1D);
    }

    /** Observe only the genuine post-charge warning hook, not a selected skill or client key. */
    public static void observe(LivingEntity caster, double domainId) {
        if (!(caster.level() instanceof ServerLevel level) || !level.dimension().equals(Level.OVERWORLD)
                || DomainCastWarning.fastDomain(domainId) || PAID.containsKey(caster.getUUID())) return;
        int now = level.getServer().getTickCount();
        boolean open = OpenDomainDominance.selectedOpen(caster, domainId);
        Charge old = CHARGES.get(caster.getUUID());
        int first = old != null && old.caster() == caster && old.level() == level
                && old.domainId() == domainId && old.open() == open && now - old.tick() <= 1
                ? old.firstTick() : now;
        Charge c = new Charge(caster, level, domainId, open, first, now);
        if (charging(c, c.tick())) CHARGES.put(caster.getUUID(), c);
    }

    /** Runs after the real 20-tick hold and successful CE payment. */
    public static boolean reserve(LivingEntity caster, double domainId, Vec3 center, double catchRadius) {
        if (dispatching || !(caster.level() instanceof ServerLevel level) || !level.dimension().equals(Level.OVERWORLD)
                || DomainCastWarning.fastDomain(domainId) || !live(caster, level)) return false;
        var d = caster.getPersistentData();
        if (!d.getBoolean("abyss_domain_committed") || d.getDouble("skill") != domainId * 100D + 20D
                || d.getDouble("cnt3") < AbyssDomainCast.LONG_PRESS_MAX
                || !caster.hasEffect(JujutsucraftModMobEffects.CURSED_TECHNIQUE.get())) return false;
        if (OpenDomainDominance.rejectsClosed(caster, domainId, center, AbyssDomainCast.OVERWORLD_RADIUS)) return false;
        boolean open = OpenDomainDominance.selectedOpen(caster, domainId);
        int now = level.getServer().getTickCount();
        Charge charge = CHARGES.get(caster.getUUID());
        int first = charge != null && charge.caster() == caster && charge.domainId() == domainId
                && charge.open() == open && now - charge.tick() <= 1 ? charge.firstTick() : now;
        // Defer ALL ordinary overworld openings to the end of this server tick.
        // Otherwise a closed NPC can teleport a reacting player before the player
        // has had its technique tick, making a simultaneous counter impossible.
        // Solo casts still establish on the tick on which their hold completes.
        PAID.put(caster.getUUID(), new Paid(caster, level, domainId, open, center, catchRadius, first, now));
        d.putDouble(RESERVED_SKILL, domainId * 100D + 20D);
        CHARGES.remove(caster.getUUID());
        // The ordinary cast method clears skill/cnt3 on return; the RETURN hook
        // keeps the already-paid cast busy until the pair resolves. No domain
        // effect or arena exists yet.
        DomainCastWarning.clear(caster);
        return true;
    }

    /** Keep the paid caster busy; do not start a second charge or hold their key down. */
    public static void keepPaidCast(LivingEntity caster, double domainId) {
        Paid p = PAID.get(caster.getUUID());
        if (p == null || p.caster() != caster || p.domainId() != domainId
                || !caster.getPersistentData().getBoolean("abyss_domain_committed")
                || !caster.hasEffect(JujutsucraftModMobEffects.CURSED_TECHNIQUE.get())) return;
        double skill = caster.getPersistentData().getDouble("skill");
        if (skill != 0D && skill != domainId * 100D + 20D) return;
        caster.getPersistentData().putDouble("skill", domainId * 100D + 20D);
        caster.getPersistentData().putDouble("cnt3", AbyssDomainCast.LONG_PRESS_MAX);
    }

    private static void forget(Paid p) {
        PAID.remove(p.caster().getUUID(), p);
        CHARGES.remove(p.caster().getUUID());
        p.caster().getPersistentData().remove(RESERVED_SKILL);
    }
    private static boolean registered(LivingEntity caster) {
        if (DomainInstanceManager.getByOwner(caster.getUUID()) != null || OpenDomainLifecycle.isActive(caster.getUUID())) return true;
        if (caster.level().dimension().equals(DomainDimension.ID)) {
            DomainInstance inst = DomainClash.findInstanceContaining(caster.position());
            return inst != null && inst.participants.contains(caster.getUUID());
        }
        return false;
    }
    private static void lose(Paid p) {
        forget(p);
        LivingEntity caster = p.caster();
        // A failed reservation must not clear a newer unrelated cast or domain.
        abortReservation(caster, p.domainId() * 100D + 20D);
    }
    private static void abortReservation(LivingEntity caster, double reservedSkill) {
        if (!caster.isAlive() || caster.isRemoved() || registered(caster)) return;
        double skill = caster.getPersistentData().getDouble("skill");
        if (skill == 0D || skill == reservedSkill) {
            DomainLifecycle.clearCastState(caster);
            caster.getPersistentData().putDouble("skill_domain", 0D);
            caster.getPersistentData().putBoolean("PRESS_Z", false);
            TechniqueCooldownManager.startPostDomainCooldown(caster);
            DomainCooldown.apply(caster);
        } else {
            caster.getPersistentData().putBoolean("abyss_domain_committed", false);
            caster.getPersistentData().putBoolean("abyss_domain_active", false);
        }
    }
    private static void prepare(Paid p) {
        var d = p.caster().getPersistentData();
        // Finish the native cast on its original entity BEFORE any dimension
        // recreation, and only then publish the paid domain state.
        d.putDouble("skill", 0D);
        d.putDouble("cnt3", 0D);
        p.caster().removeEffect(JujutsucraftModMobEffects.CURSED_TECHNIQUE.get());
        d.putBoolean("abyss_domain_committed", true);
        d.putBoolean("abyss_domain_active", true);
        d.putDouble("skill_domain", p.domainId());
        d.putDouble("select", p.domainId());
        d.putDouble("x_pos_doma", p.center().x);
        d.putDouble("y_pos_doma", p.center().y);
        d.putDouble("z_pos_doma", p.center().z);
        d.putLong("abyss_domain_end_tick", 0L);
    }
    private static boolean establishPaidOpen(ServerPlayer player) {
        if (!AbyssGamerules.isEnabled(player, AbyssGamerules.OPEN_DOMAIN)) return false;
        if (!OpeningDomainStartAccessor.abyss$startPaid(player, player.getUUID())) return false;
        player.getPersistentData().putBoolean(OpenDomain.KEY_ACTIVE, true);
        return true;
    }
    private static void startNormal(Paid p) {
        forget(p);
        if (!ready(p)) { lose(p); return; }
        prepare(p);
        if (p.open()) {
            // The open/closed choice was locked when the cost was paid.
            if (!(p.caster() instanceof ServerPlayer player) || !establishPaidOpen(player)) lose(p);
            return;
        }
        dispatching = true;
        try { DomainLifecycle.startAbyssDomain(p.caster(), p.domainId(), p.center(), p.catchRadius()); }
        finally { dispatching = false; }
        if (p.caster().level() == p.level() && !p.caster().isRemoved()
                && !registered(p.caster())) lose(p);
    }

    private static boolean existingArena(Paid closed) {
        // Do not appropriate an existing unrelated arena for a reserved opening.
        // Match the native startAbyssDomain proximity test.
        for (int slot = 0; slot < DomainDimension.MAX_SLOTS; slot++) {
            DomainInstance inst = DomainInstanceManager.getBySlot(slot);
            if (inst != null && inst.returnDim.equals(closed.level().dimension())
                    && inst.overworldCenter.distanceTo(closed.center()) < closed.catchRadius() * 2D) return true;
        }
        return false;
    }
    private static void startPair(Paid arenaCast, Paid challenger) {
        if (!ready(arenaCast) || !ready(challenger) || arenaCast.open()) return;
        if (!eligiblePair(arenaCast.caster(), arenaCast.domainId(), arenaCast.open(),
                challenger.caster(), challenger.domainId(), challenger.open())) {
            // Revalidate the mixed pair before teleporting either participant.
            if (challenger.open()) {
                forget(arenaCast);
                OpenDomainDominance.rejectClosed(arenaCast.caster());
                startNormal(challenger);
            } else {
                startNormal(arenaCast);
                startNormal(challenger);
            }
            return;
        }
        if (existingArena(arenaCast) || OpenDomainDominance.overlapsOpen(arenaCast.caster().getUUID(),
                arenaCast.level().dimension(), arenaCast.center(), AbyssDomainCast.OVERWORLD_RADIUS)) {
            // Preserve ordinary interaction with an arena that already exists.
            if (challenger.open()) {
                startNormal(challenger);
                startNormal(arenaCast);
            } else {
                startNormal(arenaCast);
                startNormal(challenger);
            }
            return;
        }
        forget(arenaCast);
        prepare(arenaCast);
        dispatching = true;
        try {
            DomainLifecycle.startAbyssDomain(arenaCast.caster(), arenaCast.domainId(),
                    arenaCast.center(), arenaCast.catchRadius());
        } finally { dispatching = false; }
        DomainInstance inst = DomainInstanceManager.getByOwner(arenaCast.caster().getUUID());
        ServerLevel arena = arenaCast.level().getServer().getLevel(DomainDimension.ID);
        LivingEntity owner = inst == null || arena == null ? null : DomainArenaService.findLivingIn(arena, inst.ownerId);
        if (inst == null || owner == null || !owner.isAlive()) {
            // Let native entry recovery handle an instance already claimed.
            // The counter has paid once; never invoke its charging code a second time.
            if (inst == null) lose(arenaCast);
            if (challenger.open()) startNormal(challenger);
            else lose(challenger);
            return;
        }
        if (!ready(challenger)) { lose(challenger); return; }
        forget(challenger);
        prepare(challenger);
        DomainClash.joinAsClashParticipant(challenger.caster(), challenger.level(), inst);
        // Mobs can be replaced during dimension transfer. Validate the destination
        // entity, not the old object from the overworld.
        LivingEntity arrived = DomainArenaService.findLivingIn(arena, challenger.caster().getUUID());
        var effect = JujutsucraftModMobEffects.DOMAIN_EXPANSION.get();
        if (!inst.participants.contains(challenger.caster().getUUID()) || arrived == null
                || !arrived.isAlive() || !arrived.hasEffect(effect)) {
            if (challenger.open() && challenger.caster() instanceof ServerPlayer player
                    && player.level() == challenger.level() && live(player, challenger.level())
                    && establishPaidOpen(player)) return;
            lose(challenger);
            return;
        }
        if (challenger.open()) OPEN_CONTENDERS.put(inst, challenger.caster().getUUID());
        // Both participants should begin at the clash amplifier used by the power
        // calculation, even before the arena owner's delayed arrival verification.
        var old = owner.getEffect(effect);
        if (old == null || old.getAmplifier() < 1) {
            owner.addEffect(new MobEffectInstance(effect, AbyssDomainCast.DURATION_TICKS, 1, false, false, true));
        }
    }

    private static boolean eligiblePair(LivingEntity first, double firstId, boolean firstOpen,
                                        LivingEntity second, double secondId, boolean secondOpen) {
        if (first == second || !near(first, second) || (firstOpen && secondOpen)) return false;
        // Normal closed domains may always clash during the warning window.
        // The minimum-power gate is specific to contesting an opening open domain.
        if (!firstOpen && !secondOpen) return true;
        return firstOpen ? eligible(second, secondId, first) : eligible(first, firstId, second);
    }

    private static boolean matches(Paid opener, Charge counter, int now) {
        return counter.tick() == now && counter.firstTick() <= opener.tick()
                && charging(counter, now)
                && eligiblePair(opener.caster(), opener.domainId(), opener.open(),
                        counter.caster(), counter.domainId(), counter.open())
                && !OpenDomainDominance.rejectsClosed(counter.caster(), counter.domainId(),
                        counter.caster().position(), AbyssDomainCast.OVERWORLD_RADIUS);
    }

    /** Advance only the final hold step, using the original cast method for the
     * CE deduction, validation and commitment. No free domain and no second payment. */
    private static Paid finishCounter(Paid opener, Charge counter, int now) {
        if (!ready(opener) || !matches(opener, counter, now)) return null;
        LivingEntity caster = counter.caster();
        // The regular player hold check still runs, including PRESS_Z. Keep this
        // separate from the UI so an interrupted opener cannot accelerate a solo cast.
        caster.getPersistentData().putDouble("cnt3", AbyssDomainCast.LONG_PRESS_MAX - 1D);
        OpeningDomainCastAccessor.abyss$finishCounter(counter.level(), caster, counter.domainId());
        Paid paid = PAID.get(caster.getUUID());
        if (paid == null || !ready(paid)) return null;
        return paid;
    }

    private static void pair(Paid first, Paid second) {
        // For two closed domains, the leading caster claims the arena. In a mixed
        // clash the closed domain provides the temporary barrier regardless of order.
        if (first.open()) startPair(second, first);
        else startPair(first, second);
    }

    /** The HUD follows the leading charge without modifying the real counter until
     * commitment. If the lead is released, the responding caster resumes their own
     * ordinary hold progress, not a prematurely completed solo expansion. */
    private static void showSynchronizedProgress(int now) {
        for (Charge counter : CHARGES.values()) {
            if (!(counter.caster() instanceof ServerPlayer player) || counter.tick() != now
                    || !charging(counter, now)) continue;
            double ownProgress = player.getPersistentData().getDouble("cnt3");
            double progress = ownProgress;
            for (Charge lead : CHARGES.values()) {
                if (lead.firstTick() > counter.firstTick() || lead.tick() != now || !charging(lead, now)
                        || !eligiblePair(lead.caster(), lead.domainId(), lead.open(),
                                player, counter.domainId(), counter.open())) continue;
                progress = Math.max(progress, lead.caster().getPersistentData().getDouble("cnt3"));
            }
            if (progress <= ownProgress) continue;
            int boxes = Math.max(0, Math.min(5,
                    (int) Math.round((AbyssDomainCast.LONG_PRESS_MAX - progress) * .25D)));
            String block = "⬛".repeat(boxes);
            player.displayClientMessage(Component.literal(block + "Activate on Long Press" + block), true);
        }
    }

    private static void resolveReservations(int now) {
        CHARGES.values().removeIf(c -> !charging(c, now));
        for (Paid p : new ArrayList<>(PAID.values())) if (!ready(p)) lose(p);
        // Both entities have had their normal tick, so a response starting on the
        // last warning tick is visible regardless of entity iteration order.
        // Prefer the cast that began earliest when both complete on this tick.
        var committed = new ArrayList<>(PAID.values());
        committed.sort(Comparator.comparingInt(Paid::tick).thenComparingInt(Paid::firstTick)
                .thenComparing(p -> p.caster().getUUID()));
        for (Paid opener : committed) {
            if (PAID.get(opener.caster().getUUID()) != opener) continue;
            if (!ready(opener)) { lose(opener); continue; }
            Paid counter = PAID.values().stream().filter(p -> p != opener && ready(p)
                    && p.firstTick() <= opener.tick()
                    && eligiblePair(opener.caster(), opener.domainId(), opener.open(),
                            p.caster(), p.domainId(), p.open()))
                    .min(Comparator.comparingInt(Paid::tick).thenComparingInt(Paid::firstTick)
                            .thenComparingDouble(p -> p.caster().distanceToSqr(opener.caster()))
                            .thenComparing(p -> p.caster().getUUID())).orElse(null);
            if (counter == null) {
                // A still-charging counter need not run its own full 20 ticks.
                // Only genuine casts observed before this commitment can join.
                var candidates = CHARGES.values().stream().filter(c -> matches(opener, c, now))
                        .sorted(Comparator.comparingInt(Charge::firstTick)
                                .thenComparingDouble(c -> c.caster().distanceToSqr(opener.caster()))
                                .thenComparing(c -> c.caster().getUUID())).toList();
                for (Charge c : candidates) {
                    counter = finishCounter(opener, c, now);
                    if (counter != null) break;
                }
            }
            if (counter != null && ready(opener) && ready(counter)) pair(opener, counter);
            else if (PAID.get(opener.caster().getUUID()) == opener) startNormal(opener);
        }
        // Defensive cleanup: a failed accelerated cast must never leave a paid
        // reservation waiting for a later tick or an unrelated opponent.
        for (Paid leftover : new ArrayList<>(PAID.values())) startNormal(leftover);
        CHARGES.values().removeIf(c -> !charging(c, now));
        showSynchronizedProgress(now);
    }

    /** Read-only identification of the open-domain caster in a mixed opening clash. */
    public static boolean isOpenContender(DomainInstance inst, UUID casterId) {
        return inst != null && casterId != null && casterId.equals(OPEN_CONTENDERS.get(inst));
    }

    /** Suppress the temporary arena's sure-hit, including its startup/evacuation ticks. */
    public static boolean suppressSureHit(DomainInstance inst) {
        if (inst == null) return false;
        UUID open = OPEN_CONTENDERS.get(inst);
        return CONVERSIONS.containsKey(inst) || (open != null && inst.participants.contains(open));
    }
    /** Used ONLY at the normal endByOwnerId cooldown call, not at other cooldown sources. */
    public static boolean convertingWinner(LivingEntity caster) {
        return caster != null && CONVERSIONS.values().stream().anyMatch(c -> c.winner().equals(caster.getUUID()));
    }
    private static void resolveVictories(ServerLevel arena) {
        var server = arena.getServer();
        for (var entry : new ArrayList<>(OPEN_CONTENDERS.entrySet())) {
            DomainInstance inst = entry.getKey(); UUID id = entry.getValue();
            if (CONVERSIONS.containsKey(inst)) continue;
            if (DomainInstanceManager.getBySlot(inst.slot) != inst || !inst.participants.contains(id)) {
                OPEN_CONTENDERS.remove(inst); continue;
            }
            if (!inst.ownerEntryConfirmed || inst.participants.size() != 1 || !inst.ownerId.equals(id)) continue;
            LivingEntity winner = DomainArenaService.findLivingIn(arena, id);
            ServerLevel origin = server.getLevel(inst.returnDim);
            if (!(winner instanceof ServerPlayer) || origin == null || !winner.isAlive()
                    || winner.getPersistentData().getBoolean("abyss_domain_transferring")
                    || !winner.hasEffect(JujutsucraftModMobEffects.DOMAIN_EXPANSION.get())) continue;
            CONVERSIONS.put(inst, new Conversion(id, origin));
            // Never use end(winner): it treats the surviving caster as a defeated caster.
            // This path already retries evacuation without releasing an occupied slot.
            if (DomainBreakSound.openVictoryRequested(inst, id)) {
                DomainLifecycle.breakDomainByOwnerId(id);
            } else {
                DomainLifecycle.endByOwnerId(id);
            }
        }
        for (var entry : new ArrayList<>(CONVERSIONS.entrySet())) {
            DomainInstance inst = entry.getKey(); Conversion c = entry.getValue();
            if (DomainInstanceManager.getBySlot(inst.slot) == inst) continue;
            CONVERSIONS.remove(inst); OPEN_CONTENDERS.remove(inst);
            ServerPlayer winner = server.getPlayerList().getPlayer(c.winner());
            if (winner == null || !winner.isAlive() || winner.level() != c.origin()) continue;
            winner.getPersistentData().putBoolean("abyss_domain_clash_active", false);
            if (!establishPaidOpen(winner)) {
                DomainLifecycle.clearCastState(winner);
                TechniqueCooldownManager.startPostDomainCooldown(winner);
                DomainCooldown.apply(winner);
            }
        }
    }

    /** Recover a paid cast saved during logout/restart or recreated before its pair resolved. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void recoverStaleReservation(LivingEvent.LivingTickEvent e) {
        LivingEntity caster = e.getEntity();
        if (!(caster.level() instanceof ServerLevel)) return;
        var d = caster.getPersistentData();
        if (!d.contains(RESERVED_SKILL)) return;
        Paid p = PAID.get(caster.getUUID());
        if (p != null && p.caster() == caster && p.level() == caster.level()) return;
        double skill = d.getDouble(RESERVED_SKILL);
        d.remove(RESERVED_SKILL);
        abortReservation(caster, skill);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onServerTick(TickEvent.ServerTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        resolveReservations(e.getServer().getTickCount());
        ServerLevel arena = e.getServer().getLevel(DomainDimension.ID);
        if (arena != null) resolveVictories(arena);
    }
    @SubscribeEvent public static void stopped(ServerStoppedEvent e) {
        CHARGES.clear(); PAID.clear(); OPEN_CONTENDERS.clear(); CONVERSIONS.clear(); dispatching = false;
    }
}
