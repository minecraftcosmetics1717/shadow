package com.ghosts.abyss.combat;

import com.ghosts.abyss.blackflash.BlackFlashTiming;
import com.ghosts.abyss.combat.chain.ChainController;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import static com.ghosts.abyss.combat.CombatNetwork.*;

/** Server-owned combat state, timing, movement, and single impact per swing. */
@Mod.EventBusSubscriber(modid = "abyss", bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class CombatManager {
    public enum Phase { IDLE, ATTACKING, BLOCKING, STAGGERED }
    public static final float BLOCK_MOVEMENT_MULTIPLIER = 0.20F;
    public static final int PARRY_WINDOW_TICKS = 5;
    // Classify a fresh press before starting its swing. A short release selects
    // controlled combat; a continuous hold starts at full automatic speed.
    public static final int HOLD_THRESHOLD_TICKS = 2;
    public static final int CONTROLLED_MIN_TICKS = 8;
    public static final int CONTROLLED_MIN_WINDUP = 4;
    public static final int PARRY_COOLDOWN_TICKS = 120;
    public static final int PARRY_STAGGER_TICKS = 12;
    private static final UUID BLOCK_SPEED_ID = UUID.fromString("49612d2e-487c-43e9-89bb-683c6bcb4727");
    private static final int INPUT_TIMEOUT = 30, COMBO_IDLE_RESET = 12;
    private static final Map<UUID, State> STATES = new HashMap<>();
    // Server-clock deadlines survive input timeout and dimension changes.
    private static final Map<UUID, Integer> PARRY_READY = new HashMap<>();
    private static final Map<UUID, Integer> STAGGER_UNTIL = new HashMap<>();
    private CombatManager() {}
    private static final class State {
        Phase phase = Phase.IDLE;
        boolean held, boundHeld, block, queued, soundPlayed, offHand, nextOffHand;
        boolean parryRequested, parryArmed, manualQueued, controlled;
        int parryUntil, manualPressTick;
        int lastInput, start, length, soundAt, type, index, nextIndex, nextOffIndex, idleSince;
        float upswing;
        ItemStack weapon = ItemStack.EMPTY, otherWeapon = ItemStack.EMPTY;
    }
    public static Phase phase(ServerPlayer p) {
        State s = STATES.get(p.getUUID()); return s == null ? Phase.IDLE : s.phase;
    }
    /** Only suppress the native Geo idle/swing trigger for the actual active stack. */
    public static boolean ownsGeoSwing(ServerPlayer p, ItemStack stack) {
        State s = STATES.get(p.getUUID());
        return s != null && s.phase == Phase.ATTACKING && !s.offHand
                && CombatProfiles.geoSpecial(s.type) && p.getMainHandItem() == stack
                && CombatProfiles.type(stack) == s.type;
    }
    private static int clock(ServerPlayer p) { return p.server.getTickCount(); }
    private static boolean pending(Map<UUID, Integer> deadlines, ServerPlayer p) {
        Integer until = deadlines.get(p.getUUID());
        if (until == null) return false;
        if (clock(p) - until < 0) return true;
        deadlines.remove(p.getUUID());
        return false;
    }
    private static void resetCombo(State s) {
        s.nextIndex = 0;
        s.nextOffIndex = 0;
        s.nextOffHand = false;
    }
    private static boolean sameLoadout(ServerPlayer p, State s) {
        return CombatGeoWeapons.sameLoadout(s.weapon, p.getMainHandItem())
                && CombatGeoWeapons.sameLoadout(s.otherWeapon, p.getOffhandItem());
    }
    private static void clearParry(State s) {
        s.parryRequested = false;
        s.parryArmed = false;
    }
    /** Only a fresh, eligible block press can open a window; heartbeats cannot renew it. */
    private static void openParry(ServerPlayer p, State s) {
        boolean requested = s.parryRequested;
        clearParry(s);
        if (!requested || pending(PARRY_READY, p)) return;
        int now = clock(p);
        s.parryArmed = true;
        s.parryUntil = now + PARRY_WINDOW_TICKS;
        PARRY_READY.put(p.getUUID(), now + PARRY_COOLDOWN_TICKS);
    }
    /** Called only after the normal block damage-source and facing checks pass. */
    static boolean consumeParry(ServerPlayer p) {
        State s = STATES.get(p.getUUID());
        if (s == null || s.phase != Phase.BLOCKING || !s.block || !s.parryArmed) return false;
        if (clock(p) - s.parryUntil >= 0) {
            s.parryArmed = false;
            return false;
        }
        s.parryArmed = false; // A single successful parry per window.
        return true;
    }
    /** Interrupt an actual Abyss swing. Native NPC attack AI is untouched. */
    static void staggerFromParry(ServerPlayer p) {
        State s = STATES.get(p.getUUID());
        if (s == null || (s.phase != Phase.ATTACKING && !ChainController.active(p))) return;
        STAGGER_UNTIL.put(p.getUUID(), clock(p) + PARRY_STAGGER_TICKS);
        enterStagger(p, s);
    }
    /** A Black Flash key press must belong to a released, deliberate attack. */
    public static boolean isControlledReleased(ServerPlayer p) {
        State s = STATES.get(p.getUUID());
        return s != null && s.phase == Phase.ATTACKING && releasedControlled(s);
    }
    private static boolean releasedControlled(State s) {
        return s.controlled && !s.held && !s.boundHeld;
    }
    private static void enterStagger(ServerPlayer p, State s) {
        if (s.phase == Phase.STAGGERED) return;
        if (s.phase == Phase.ATTACKING) CombatGeoWeapons.endWindow(p, s.type);
        ChainController.cancel(p);
        BlackFlashTiming.closeCombatSwing(p, releasedControlled(s));
        s.controlled = s.manualQueued = false;
        applyBlockSpeed(p, false);
        clearParry(s);
        s.queued = false;
        resetCombo(s);
        s.weapon = s.otherWeapon = ItemStack.EMPTY;
        s.soundPlayed = true;
        s.phase = Phase.STAGGERED;
        // Existing client handler interrupts Better Combat's current animation.
        // The authored stagger pose will be added in the next stage.
        broadcast(p, visual(p, s, CANCEL, 1F));
    }
    static void input(ServerPlayer p, CombatNetwork.Input m) {
        if (!m.enabled()) { remove(p); return; }
        State s = STATES.computeIfAbsent(p.getUUID(), id -> new State());
        s.lastInput = p.tickCount;
        if (!CombatProfiles.canGuard(p)) {
            s.held = s.boundHeld = s.block = s.queued = s.manualQueued = false;
            cancel(p, s);
            return;
        }
        boolean staggered = pending(STAGGER_UNTIL, p);
        if (staggered) enterStagger(p, s);
        boolean freshBlock = m.block() && !s.block;
        if (freshBlock) {
            s.parryRequested = !staggered && s.phase == Phase.IDLE;
        }
        if (!m.block()) clearParry(s);
        s.held = m.held() && CombatProfiles.eligible(p); s.block = m.block();
        if (s.block || staggered) s.queued = s.manualQueued = false;
        else if (m.tap() && CombatProfiles.eligible(p)) {
            queueManual(p, s);
        }
    }
    private static void queueManual(ServerPlayer p, State s) {
        // One queued press; additional presses cannot push the classification deadline back.
        if (!s.manualQueued) s.manualPressTick = p.tickCount;
        s.queued = true;
        s.manualQueued = true;
    }
    /** Dedicated ability slots use the same combat state as the normal Attack key. */
    public static boolean setBoundAttack(ServerPlayer p, boolean pressed) {
        if (!pressed) {
            State s = STATES.get(p.getUUID());
            if (s != null) s.boundHeld = false;
            return true;
        }
        if (!CombatProfiles.eligible(p) || pending(STAGGER_UNTIL, p)) return false;
        State s = STATES.computeIfAbsent(p.getUUID(), id -> new State());
        s.lastInput = p.tickCount;
        if (s.block || s.phase == Phase.BLOCKING) return false;
        if (!s.boundHeld) queueManual(p, s);
        s.boundHeld = true;
        return true;
    }
    /** Fallback for other native player Attack entry points; never run the old attack. */
    public static void queueNativeAttack(ServerPlayer p) {
        if (!CombatProfiles.eligible(p) || pending(STAGGER_UNTIL, p)) return;
        State s = STATES.computeIfAbsent(p.getUUID(), id -> new State());
        s.lastInput = p.tickCount;
        if (!s.block && s.phase != Phase.BLOCKING) s.queued = true;
    }
    @SubscribeEvent
    public static void tick(TickEvent.PlayerTickEvent e) {
        if (e.phase != TickEvent.Phase.END || !(e.player instanceof ServerPlayer p)) return;
        CombatProfiles.normalizeRemovedSelection(p);
        State s = STATES.get(p.getUUID());
        if (s == null) return;
        if (p.tickCount - s.lastInput > INPUT_TIMEOUT) { remove(p); return; }
        if (!CombatProfiles.canGuard(p)) {
            s.held = s.boundHeld = s.block = s.queued = s.manualQueued = false;
            cancel(p, s); return;
        }
        int now = p.tickCount;
        // Must precede blocking and attack processing: a stagger cannot be overwritten by held block.
        if (pending(STAGGER_UNTIL, p)) {
            enterStagger(p, s);
            clearParry(s);
            s.queued = s.manualQueued = false;
            return;
        }
        if (s.phase == Phase.STAGGERED) {
            s.phase = Phase.IDLE;
            s.idleSince = now;
            broadcast(p, visual(p, s, IDLE, 1F));
        }
        if (!CombatProfiles.eligible(p)) {
            s.held = s.boundHeld = s.queued = s.manualQueued = false;
            if (s.phase == Phase.ATTACKING) cancel(p, s);
        }
        // Held chain attacks own the Attack input rather than creating regular swings.
        // Release retracts; blocking, selection changes and invalid state cancel immediately.
        if (CombatProfiles.eligible(p) && ChainController.isChain(p.getMainHandItem()) && !s.block) {
            if (s.phase == Phase.ATTACKING || s.phase == Phase.BLOCKING) cancel(p, s);
            s.queued = s.manualQueued = false;
            ChainController.tick(p, s.held || s.boundHeld);
            return;
        }
        if (ChainController.active(p)) ChainController.cancel(p);
        if (s.phase == Phase.ATTACKING) {
            if (!sameLoadout(p, s)) {
                s.held = s.boundHeld = s.queued = s.manualQueued = false; cancel(p, s); return;
            }
            if (!s.soundPlayed && now - s.start >= s.soundAt) {
                s.soundPlayed = true;
                float pitch = CombatProfiles.pitch(s.type, s.index) + (p.getRandom().nextFloat() - .5F) * .2F;
                broadcast(p, visual(p, s, SOUND, pitch));
                // Roll once when the trail appears, even if the swing hits nothing.
                // Check Focus before combat resolution can award or consume it.
                if (BlackFlashTiming.readyForTrailHint(p)
                        && p.getRandom().nextInt(CombatTrailStyle.HINT_CHANCE_DENOMINATOR) == 0) {
                    CombatNetwork.send(p, visual(p, s, CombatTrailStyle.HINT_VISUAL, 1F));
                }
                BlackFlashTiming.prepareCombatImpact(p, releasedControlled(s));
                try {
                    CombatImpact.resolve(p, s.type, s.index, s.offHand);
                } finally {
                    BlackFlashTiming.finishCombatImpact(p);
                }
                // Damage callbacks may have just interrupted this swing with a parry.
                if (s.phase != Phase.ATTACKING) return;
                if (!s.offHand && s.weapon.getItem() == p.getMainHandItem().getItem())
                    s.weapon = p.getMainHandItem().copy();
                if (s.offHand && s.otherWeapon.getItem() == p.getOffhandItem().getItem())
                    s.otherWeapon = p.getOffhandItem().copy();
            }
            if (now - s.start < s.length) return;
            CombatGeoWeapons.endWindow(p, s.type);
            BlackFlashTiming.closeCombatSwing(p, releasedControlled(s));
            s.controlled = false;
            s.phase = Phase.IDLE;
            s.idleSince = now;
            // No stop call here: BC can finish the authored wind-down.
            broadcast(p, visual(p, s, IDLE, 1F));
        }
        if (s.block) {
            if (s.phase != Phase.BLOCKING) {
                s.phase = Phase.BLOCKING; resetCombo(s);
                openParry(p, s);
                broadcast(p, visual(p, s, BLOCK, 1F));
            }
            if (s.parryArmed && clock(p) - s.parryUntil >= 0) s.parryArmed = false;
            applyBlockSpeed(p, true);
            p.setSprinting(false);
            return;
        }
        if (s.phase == Phase.BLOCKING) {
            clearParry(s);
            applyBlockSpeed(p, false);
            s.phase = Phase.IDLE; s.idleSince = now;
            broadcast(p, visual(p, s, IDLE, 1F));
        }
        if (CombatProfiles.eligible(p) && (s.held || s.boundHeld || s.queued)) {
            boolean held = s.held || s.boundHeld;
            // Only fresh input needs classification. Held follow-ups never wait.
            if (s.queued && s.manualQueued && held
                    && now - s.manualPressTick < HOLD_THRESHOLD_TICKS) return;
            boolean controlled = s.queued && s.manualQueued && !held;
            s.queued = s.manualQueued = false;
            start(p, s, controlled);
        } else if (now - s.idleSince >= COMBO_IDLE_RESET) resetCombo(s);
    }
    private static void start(ServerPlayer p, State s, boolean controlled) {
        clearParry(s);
        // Assign the Gecko instance id before taking the loadout snapshot. The
        // native GeoItem id is stored in NBT and must not cancel a fresh swing.
        CombatGeoWeapons.prepare(p);
        if (!sameLoadout(p, s)) resetCombo(s);
        s.weapon = p.getMainHandItem().copy();
        s.otherWeapon = p.getOffhandItem().copy();
        boolean alternate = CombatProfiles.alternatingHands(p);
        s.offHand = alternate && s.nextOffHand;
        s.nextOffHand = alternate && !s.offHand;
        ItemStack stack = s.offHand ? p.getOffhandItem() : p.getMainHandItem();
        s.type = CombatProfiles.type(stack);
        int size = CombatProfiles.comboSize(s.type);
        if (s.offHand) {
            s.index = Math.floorMod(s.nextOffIndex, size);
            s.nextOffIndex = (s.index + 1) % size;
        } else {
            s.index = Math.floorMod(s.nextIndex, size);
            s.nextIndex = (s.index + 1) % size;
        }
        s.length = CombatProfiles.duration(p, s.type, s.offHand);
        s.upswing = CombatProfiles.upswing();
        s.controlled = controlled;
        if (controlled) s.length = Math.max(Math.max(CONTROLLED_MIN_TICKS, CONTROLLED_MIN_WINDUP + 1), s.length);
        s.start = p.tickCount;
        s.soundAt = Math.max(1, Math.min(s.length - 1, Math.round(s.length * s.upswing)));
        if (controlled) s.soundAt = Math.max(CONTROLLED_MIN_WINDUP, s.soundAt);
        // Use the exact server impact fraction for the transmitted animation too.
        s.upswing = (float)s.soundAt / s.length;
        BlackFlashTiming.beginCombatSwing(p, controlled);
        s.soundPlayed = false;
        s.phase = Phase.ATTACKING;
        CombatGeoWeapons.beginWindow(p, s.type, s.length);
        broadcast(p, visual(p, s, SWING, 1F));
        // Keep this after the visual packet so the client can scale the controller first.
        CombatGeoWeapons.trigger(p, s.type, s.index);
    }
    private static CombatNetwork.Visual visual(ServerPlayer p, State s, int kind, float pitch) {
        return new CombatNetwork.Visual(p.getId(), p.getUUID(), kind, s.type, s.index,
                s.length, s.upswing, s.offHand, pitch);
    }
    private static void applyBlockSpeed(ServerPlayer p, boolean block) {
        var attribute = p.getAttribute(Attributes.MOVEMENT_SPEED);
        if (attribute == null) return;
        if (block && attribute.getModifier(BLOCK_SPEED_ID) == null) {
            attribute.addTransientModifier(new AttributeModifier(BLOCK_SPEED_ID, "Abyss combat block speed",
                    BLOCK_MOVEMENT_MULTIPLIER - 1.0D, AttributeModifier.Operation.MULTIPLY_TOTAL));
        } else if (!block) attribute.removeModifier(BLOCK_SPEED_ID);
    }
    private static void cancel(ServerPlayer p, State s) {
        if (s.phase == Phase.ATTACKING) CombatGeoWeapons.endWindow(p, s.type);
        ChainController.cancel(p);
        BlackFlashTiming.closeCombatSwing(p, releasedControlled(s));
        s.controlled = s.manualQueued = false;
        clearParry(s);
        applyBlockSpeed(p, false);
        if (s.phase != Phase.IDLE) broadcast(p, visual(p, s, CANCEL, 1F));
        s.phase = Phase.IDLE; resetCombo(s); s.weapon = s.otherWeapon = ItemStack.EMPTY;
        s.idleSince = p.tickCount;
    }
    private static void remove(ServerPlayer p) {
        ChainController.cancel(p);
        State s = STATES.remove(p.getUUID());
        if (s != null) cancel(p, s); else applyBlockSpeed(p, false);
    }
    @SubscribeEvent public static void logout(PlayerEvent.PlayerLoggedOutEvent e) {
        if (e.getEntity() instanceof ServerPlayer p) remove(p);
    }
    @SubscribeEvent public static void dimension(PlayerEvent.PlayerChangedDimensionEvent e) {
        if (e.getEntity() instanceof ServerPlayer p) remove(p);
    }
    @SubscribeEvent public static void clone(PlayerEvent.Clone e) {
        if (e.getOriginal() instanceof ServerPlayer p) remove(p);
        if (e.getEntity() instanceof ServerPlayer p) applyBlockSpeed(p, false);
    }
    @SubscribeEvent public static void tracking(PlayerEvent.StartTracking e) {
        if (!(e.getEntity() instanceof ServerPlayer observer) || !(e.getTarget() instanceof ServerPlayer target)) return;
        State s = STATES.get(target.getUUID());
        // Late observers see an ongoing block. Avoid replaying a partially finished swing from tick zero.
        if (s != null && s.phase == Phase.BLOCKING) send(observer, visual(target, s, BLOCK, 1F));
    }
    @SubscribeEvent public static void stopped(ServerStoppedEvent e) {
        ChainController.clear();
        STATES.clear(); PARRY_READY.clear(); STAGGER_UNTIL.clear();
    }
}
