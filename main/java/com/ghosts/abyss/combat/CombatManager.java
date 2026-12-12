package com.ghosts.abyss.combat;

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

/** Stage 2: server-owned combat state, timing, movement, and single impact per swing. */
@Mod.EventBusSubscriber(modid = "abyss", bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class CombatManager {
    public enum Phase { IDLE, ATTACKING, BLOCKING, STAGGERED }
    public static final float BLOCK_MOVEMENT_MULTIPLIER = 0.20F;
    private static final UUID BLOCK_SPEED_ID = UUID.fromString("49612d2e-487c-43e9-89bb-683c6bcb4727");
    private static final int INPUT_TIMEOUT = 30, COMBO_IDLE_RESET = 12;
    private static final Map<UUID, State> STATES = new HashMap<>();
    private CombatManager() {}
    private static final class State {
        Phase phase = Phase.IDLE;
        boolean held, block, queued, soundPlayed, offHand;
        int lastInput, start, length, soundAt, type, index, nextIndex, idleSince;
        float upswing;
        ItemStack weapon = ItemStack.EMPTY;
    }
    public static Phase phase(ServerPlayer p) {
        State s = STATES.get(p.getUUID()); return s == null ? Phase.IDLE : s.phase;
    }
    static void input(ServerPlayer p, CombatNetwork.Input m) {
        if (!m.enabled()) { remove(p); return; }
        State s = STATES.computeIfAbsent(p.getUUID(), id -> new State());
        s.lastInput = p.tickCount;
        if (!CombatProfiles.eligible(p)) {
            s.held = s.block = s.queued = false;
            cancel(p, s);
            return;
        }
        s.held = m.held(); s.block = m.block();
        if (s.block) s.queued = false;
        else if (m.tap()) s.queued = true;
    }
    @SubscribeEvent
    public static void tick(TickEvent.PlayerTickEvent e) {
        if (e.phase != TickEvent.Phase.END || !(e.player instanceof ServerPlayer p)) return;
        State s = STATES.get(p.getUUID());
        if (s == null) return;
        if (p.tickCount - s.lastInput > INPUT_TIMEOUT) { remove(p); return; }
        if (!CombatProfiles.eligible(p)) {
            s.held = s.block = s.queued = false;
            cancel(p, s); return;
        }
        int now = p.tickCount;
        if (s.phase == Phase.ATTACKING) {
            if (!ItemStack.isSameItemSameTags(s.weapon, p.getMainHandItem())) {
                s.held = s.queued = false; cancel(p, s); return;
            }
            if (!s.soundPlayed && now - s.start >= s.soundAt) {
                s.soundPlayed = true;
                float pitch = CombatProfiles.pitch(s.type, s.index) + (p.getRandom().nextFloat() - .5F) * .2F;
                broadcast(p, visual(p, s, SOUND, pitch));
                CombatImpact.resolve(p, s.type, s.index);
                if (s.weapon.getItem() == p.getMainHandItem().getItem()) s.weapon = p.getMainHandItem().copy();
            }
            if (now - s.start < s.length) return;
            s.phase = Phase.IDLE;
            s.idleSince = now;
            // No stop call here: BC can finish the authored wind-down.
            broadcast(p, visual(p, s, IDLE, 1F));
        }
        if (s.block) {
            if (s.phase != Phase.BLOCKING) {
                s.phase = Phase.BLOCKING; s.nextIndex = 0;
                broadcast(p, visual(p, s, BLOCK, 1F));
            }
            applyBlockSpeed(p, true);
            p.setSprinting(false);
            return;
        }
        if (s.phase == Phase.BLOCKING) {
            applyBlockSpeed(p, false);
            s.phase = Phase.IDLE; s.idleSince = now;
            broadcast(p, visual(p, s, IDLE, 1F));
        }
        if (s.phase == Phase.STAGGERED) return; // Reserved for a later stage.
        if (s.held || s.queued) {
            s.queued = false;
            start(p, s);
        } else if (now - s.idleSince >= COMBO_IDLE_RESET) s.nextIndex = 0;
    }
    private static void start(ServerPlayer p, State s) {
        ItemStack stack = p.getMainHandItem();
        if (!ItemStack.isSameItemSameTags(s.weapon, stack)) s.nextIndex = 0;
        s.weapon = stack.copy();
        s.type = CombatProfiles.type(stack);
        s.index = Math.floorMod(s.nextIndex, CombatProfiles.comboSize(s.type));
        s.nextIndex = (s.index + 1) % CombatProfiles.comboSize(s.type);
        s.offHand = s.type == CombatProfiles.FIST && s.index == 1 && p.getOffhandItem().isEmpty();
        s.length = CombatProfiles.duration(p, s.type);
        s.upswing = CombatProfiles.upswing();
        s.start = p.tickCount;
        s.soundAt = Math.max(1, Math.round(s.length * s.upswing));
        s.soundPlayed = false;
        s.phase = Phase.ATTACKING;
        broadcast(p, visual(p, s, SWING, 1F));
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
        applyBlockSpeed(p, false);
        if (s.phase != Phase.IDLE) broadcast(p, visual(p, s, CANCEL, 1F));
        s.phase = Phase.IDLE; s.nextIndex = 0; s.weapon = ItemStack.EMPTY;
        s.idleSince = p.tickCount;
    }
    private static void remove(ServerPlayer p) {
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
    @SubscribeEvent public static void stopped(ServerStoppedEvent e) { STATES.clear(); }
}
