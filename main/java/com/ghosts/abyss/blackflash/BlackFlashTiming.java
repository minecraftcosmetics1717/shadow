package com.ghosts.abyss.blackflash;

import com.ghosts.abyss.AbyssGamerules;
import com.ghosts.abyss.combat.CombatImpact;
import com.ghosts.abyss.combat.CombatManager;
import com.ghosts.abyss.combat.CombatProfiles;
import com.ghosts.abyss.mahito.MahitoForms;
import net.mcreator.jujutsucraft.init.JujutsucraftModEntities;
import net.mcreator.jujutsucraft.init.JujutsucraftModMobEffects;
import net.mcreator.jujutsucraft.network.JujutsucraftModVariables;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Shared Black Flash progression, with one distinct opportunity per deliberate Abyss swing.
 * Native technique/Blue Punch attempts retain their existing entry points and timing rules. */
@Mod.EventBusSubscriber(modid = "abyss")
public final class BlackFlashTiming {
    private static final Map<UUID, Attempt> ATTEMPTS = new HashMap<>();
    private static final Map<UUID, Long> EARLY_INPUTS = new HashMap<>();
    private static final Map<UUID, Long> BLUE_HOLD_TICKS = new HashMap<>();
    private static final Map<UUID, Long> BLUE_INPUTS = new HashMap<>();
    private static final int BLUE_HOLD_GRACE = 3;
    private static final int FIRST_WINDOW = 1;
    private static final int CHAIN_WINDOW = 2;
    private static final int ATTACK_TIMEOUT = 15;
    private static final int CHAIN_TIMEOUT = 100;
    private static final int EARLY_BUFFER = 3;
    private static final int LATE_RECOVERY = 3;
    private static final float BLACK_FLASH_MULTIPLIER = 4F;
    public static final float CONTROLLED_BLACK_FLASH_MULTIPLIER = 6F;
    public static final int CONTROLLED_FIRST_WINDOW = 2;
    public static final int CONTROLLED_CHAIN_WINDOW = 3;

    private static final class Attempt {
        long attackTick;
        long pressTick = -1, hitTick = -1, lastSuccessTick = -1;
        boolean hitSeen, finished, eligible, blueFinisher;
        boolean combatSwing, combatOpen, controlled, impactAllowed;
        int chain;
    }
    private BlackFlashTiming() {}
    private static long now(ServerPlayer p) { return p.level().getGameTime(); }
    private static boolean hasActiveChain(Attempt a, long now) {
        return a != null && a.chain > 0 && a.lastSuccessTick >= 0
                && now >= a.lastSuccessTick && now - a.lastSuccessTick <= CHAIN_TIMEOUT;
    }
    private static boolean isYujiItadori(ServerPlayer player) {
        var vars = player.getCapability(JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY).orElse(null);
        return vars != null && vars.PlayerCurseTechnique == 21D;
    }
    private static boolean hasCursedEnergy(ServerPlayer player) {
        var vars = player.getCapability(JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY).orElse(null);
        return vars != null && vars.PlayerCursePowerFormer > 0D;
    }
    private static boolean canAttempt(ServerPlayer player, Attempt a, long now) {
        return AbyssGamerules.isEnabled(player, AbyssGamerules.BLACK_FLASH)
                && hasCursedEnergy(player) && (hasActiveChain(a, now) || BlackFlashFocus.isReady(player));
    }
    /** Cosmetic feedback requires full Focus; chaining alone does not qualify. */
    public static boolean readyForTrailHint(ServerPlayer player) {
        return AbyssGamerules.isEnabled(player, AbyssGamerules.BLACK_FLASH)
                && hasCursedEnergy(player) && BlackFlashFocus.isReady(player);
    }

    /** Do not add a readiness spark to an actual Black Flash. */
    public static boolean succeededThisTick(ServerPlayer player) {
        Attempt attempt = ATTEMPTS.get(player.getUUID());
        return attempt != null && attempt.lastSuccessTick == now(player);
    }

    private static int window(ServerPlayer player, boolean chaining) {
        return (chaining ? CHAIN_WINDOW : FIRST_WINDOW) + (isYujiItadori(player) ? 1 : 0);
    }
    private static int hitWindow(ServerPlayer player, Attempt a, boolean chaining) {
        if (!a.combatSwing) return window(player, chaining);
        return (chaining ? CONTROLLED_CHAIN_WINDOW : CONTROLLED_FIRST_WINDOW)
                + (isYujiItadori(player) ? 1 : 0);
    }

    /** Predict only a valid, armed Black Flash on this exact synchronous hit.
     * Guard checks this before normal damage reduction. No Focus/progression is
     * consumed here: LivingDamageEvent remains the sole success path. */
    public static boolean bypassesNormalBlock(ServerPlayer player, LivingEntity target,
                                              net.minecraft.world.damagesource.DamageSource source) {
        Attempt a = ATTEMPTS.get(player.getUUID());
        if (a == null || a.finished || !a.eligible || a.pressTick < 0 || target == player
                || !target.isAlive() || source.getEntity() != player || source.getDirectEntity() != player) return false;
        String damageId = source.getMsgId();
        if (!"damage_combat".equals(damageId) && !"damage_curse".equals(damageId)) return false;
        long tick = now(player);
        boolean abyssHit = CombatImpact.isResolvingHit(player, target);
        if (a.combatSwing) {
            if (!a.combatOpen || !a.impactAllowed || !abyssHit) return false;
        } else {
            if (abyssHit || tick < a.attackTick || tick - a.attackTick >= ATTACK_TIMEOUT) return false;
            if (!a.blueFinisher && !player.getPersistentData().getBoolean("attack")) return false;
        }
        long delay = tick - a.pressTick;
        return canAttempt(player, a, tick) && (a.blueFinisher
                || (delay >= 0 && delay <= hitWindow(player, a, hasActiveChain(a, tick))));
    }

    private static Attempt nextAttempt(Attempt previous, long now) {
        Attempt a = new Attempt();
        a.attackTick = now;
        if (hasActiveChain(previous, now)) {
            a.chain = previous.chain;
            a.lastSuccessTick = previous.lastSuccessTick;
        }
        return a;
    }

    /** Called on every real swing, not every tick. No native 15-tick debounce for these swings. */
    public static void beginCombatSwing(ServerPlayer player, boolean controlled) {
        UUID id = player.getUUID();
        long tick = now(player);
        Attempt a = nextAttempt(ATTEMPTS.get(id), tick);
        a.combatSwing = a.combatOpen = true;
        a.controlled = controlled;
        ATTEMPTS.put(id, a);
        // An input meant for a previous attack must never arm an automatic follow-up.
        EARLY_INPUTS.remove(id);
    }

    /** Called immediately before CombatImpact resolves its target list. */
    public static void prepareCombatImpact(ServerPlayer player, boolean releasedControlled) {
        Attempt a = ATTEMPTS.get(player.getUUID());
        if (a == null || !a.combatSwing || !a.combatOpen || a.finished) return;
        a.impactAllowed = a.controlled && releasedControlled;
        if (!a.impactAllowed) {
            // Holding Attack is an ordinary attack, not a failed BF attempt.
            a.eligible = false;
            a.pressTick = -1;
            a.finished = true;
        }
    }

    /** A miss, immunity or a rejected damage event consumes an armed attempt once. */
    public static void finishCombatImpact(ServerPlayer player) {
        Attempt a = ATTEMPTS.get(player.getUUID());
        if (a == null || !a.combatSwing || !a.combatOpen) return;
        if (!a.finished) {
            if (a.impactAllowed && a.eligible && a.pressTick >= 0) failAttempt(player, a);
            else a.finished = true;
        }
    }

    /** Recovery, interruption, equipment change or parry closes the opportunity immediately. */
    public static void closeCombatSwing(ServerPlayer player, boolean releasedControlled) {
        Attempt a = ATTEMPTS.get(player.getUUID());
        if (a == null || !a.combatSwing || !a.combatOpen) return;
        if (!a.finished && a.controlled && releasedControlled && a.eligible && a.pressTick >= 0) {
            failAttempt(player, a);
        }
        a.combatOpen = false;
        a.finished = true;
        a.impactAllowed = false;
    }

    /** Called by the Blue Punch procedure while its grabbing phase runs. */
    public static void blueHolding(Entity entity) {
        if (entity instanceof ServerPlayer player) BLUE_HOLD_TICKS.put(player.getUUID(), now(player));
    }
    /** Blue Punch retains its E-before-release rule. */
    public static void blueFinisher(ServerPlayer player) {
        long tick = now(player);
        UUID id = player.getUUID();
        Long pressed = BLUE_INPUTS.remove(id);
        BLUE_HOLD_TICKS.remove(id);
        if (pressed == null) return;
        Attempt previous = ATTEMPTS.get(id);
        boolean chaining = hasActiveChain(previous, tick);
        Attempt a = nextAttempt(previous, tick);
        a.pressTick = pressed;
        a.eligible = true;
        a.blueFinisher = true;
        ATTEMPTS.put(id, a);
        long delay = tick - pressed;
        if (delay < 0 || delay > window(player, chaining) || !canAttempt(player, a, tick)) failAttempt(player, a);
    }

    /** Existing native attack mixins still handle other technique-specific attacks. */
    public static void beginAttack(Entity attacker) {
        if (!(attacker instanceof ServerPlayer player)) return;
        long tick = now(player);
        UUID id = player.getUUID();
        Attempt old = ATTEMPTS.get(id);
        if (old != null) {
            if (old.combatSwing) {
                if (old.combatOpen && CombatManager.phase(player) == CombatManager.Phase.ATTACKING) return;
            } else if (tick >= old.attackTick && tick - old.attackTick < ATTACK_TIMEOUT) {
                // Native procedures may execute once per tick. Preserve the Blue finisher too.
                return;
            }
        }
        Attempt a = nextAttempt(old, tick);
        ATTEMPTS.put(id, a);
        Long early = EARLY_INPUTS.remove(id);
        if (early != null && tick >= early && tick - early <= EARLY_BUFFER) {
            a.eligible = true;
            failAttempt(player, a);
        }
    }

    public static void press(ServerPlayer player) {
        long tick = now(player);
        UUID id = player.getUUID();
        Attempt a = ATTEMPTS.get(id);
        Long blue = BLUE_HOLD_TICKS.get(id);
        if (blue != null && tick >= blue && tick - blue <= BLUE_HOLD_GRACE) {
            if (!BLUE_INPUTS.containsKey(id) && canAttempt(player, a, tick)) BLUE_INPUTS.put(id, tick);
            return;
        }
        if (a != null && a.combatSwing && a.combatOpen) {
            // An explicit release is required; held attacks never arm or cost Focus.
            if (!a.controlled || !CombatManager.isControlledReleased(player)) return;
            if (a.finished) {
                if (a.impactAllowed && a.hitSeen && a.pressTick < 0 && a.hitTick >= 0
                        && tick >= a.hitTick && tick - a.hitTick <= LATE_RECOVERY && canAttempt(player, a, tick)) {
                    a.pressTick = tick;
                    a.eligible = true;
                    failAttempt(player, a);
                }
                return;
            }
            if (a.pressTick < 0 && canAttempt(player, a, tick)) {
                a.pressTick = tick;
                a.eligible = true;
            }
            return;
        }
        if (a != null && !a.combatSwing) {
            if (a.finished && a.hitSeen && a.hitTick >= 0 && tick >= a.hitTick && tick - a.hitTick <= LATE_RECOVERY) {
                if (a.pressTick < 0 && canAttempt(player, a, tick)) {
                    a.eligible = true;
                    a.pressTick = tick;
                    failAttempt(player, a);
                }
                return;
            }
            if (!a.finished && tick >= a.attackTick && tick - a.attackTick < ATTACK_TIMEOUT) {
                if (a.pressTick < 0 && canAttempt(player, a, tick)) {
                    a.pressTick = tick;
                    a.eligible = true;
                }
                return;
            }
        }
        // No basic-attack input buffering outside the actual swing. The existing
        // native early-input rule remains available for non-basic technique casts.
        if (CombatProfiles.attackSelected(player)) return;
        if (canAttempt(player, a, tick)) EARLY_INPUTS.put(id, tick);
    }

    @SubscribeEvent
    public static void onDamage(LivingDamageEvent event) {
        if (!(event.getSource().getEntity() instanceof ServerPlayer player)
                || event.isCanceled() || event.getAmount() <= 0F) return;
        Attempt a = ATTEMPTS.get(player.getUUID());
        if (a == null || a.finished) return;
        long tick = now(player);
        LivingEntity target = event.getEntity();
        if (target == player || !target.isAlive()) return;
        String damageId = event.getSource().getMsgId();
        if (!"damage_combat".equals(damageId) && !"damage_curse".equals(damageId)) return;
        boolean abyssHit = CombatImpact.isResolvingHit(player, target);
        if (a.combatSwing) {
            if (!a.combatOpen || !a.impactAllowed || !abyssHit || event.getSource().getDirectEntity() != player) return;
        } else {
            if (abyssHit || tick < a.attackTick || tick - a.attackTick >= ATTACK_TIMEOUT) return;
            if (!a.blueFinisher && !player.getPersistentData().getBoolean("attack")) return;
        }
        // The first accepted target consumes the swing's opportunity. Other sweep victims remain ordinary hits.
        a.hitSeen = true;
        a.hitTick = tick;
        a.finished = true;
        if (a.pressTick < 0 || !a.eligible) return;
        boolean chaining = hasActiveChain(a, tick);
        long delay = tick - a.pressTick;
        if ((!a.blueFinisher && (delay < 0 || delay > hitWindow(player, a, chaining))) || !canAttempt(player, a, tick)) {
            failAttempt(player, a);
            return;
        }
        if (!(player.level() instanceof ServerLevel level)) return;
        event.setAmount(event.getAmount() * (a.combatSwing
                ? CONTROLLED_BLACK_FLASH_MULTIPLIER : BLACK_FLASH_MULTIPLIER));
        JujutsucraftModEntities.ENTITY_BLACK_FLASH.get().spawn(level,
                BlockPos.containing(target.position()), MobSpawnType.MOB_SUMMONED);
        player.addEffect(new MobEffectInstance(JujutsucraftModMobEffects.ZONE.get(), 6000, 0, true, true));
        BlackFlashPoints.onBlackFlash(player);
        BlackFlashPoints.applyFatigueBrainBonus(player);
        BlackFlashPoints.sync(player);
        BlackFlashFocus.consumeFocus(player);
        a.chain = chaining ? a.chain + 1 : 1;
        a.lastSuccessTick = tick;
        MahitoForms.onBlackFlashSuccess(player, a.chain);
    }

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)) return;
        long tick = now(player);
        UUID id = player.getUUID();
        Long blue = BLUE_HOLD_TICKS.get(id);
        if (blue != null && (tick < blue || tick - blue > BLUE_HOLD_GRACE)) {
            BLUE_HOLD_TICKS.remove(id);
            BLUE_INPUTS.remove(id);
        }
        Long early = EARLY_INPUTS.get(id);
        if (early != null && (tick < early || tick - early > EARLY_BUFFER)) EARLY_INPUTS.remove(id);
        Attempt a = ATTEMPTS.get(id);
        if (a == null) return;
        if (a.chain > 0 && !hasActiveChain(a, tick)) breakChain(a);
        // Abyss attacks are closed by CombatManager, not the native fixed timeout.
        if (!a.combatSwing && !a.finished && tick >= a.attackTick && tick - a.attackTick >= ATTACK_TIMEOUT) {
            a.finished = true;
            if (a.eligible && a.pressTick >= 0) failAttempt(player, a);
        }
    }
    private static void failAttempt(ServerPlayer player, Attempt a) {
        if (!a.eligible) return;
        if (!hasActiveChain(a, now(player))) BlackFlashFocus.failedAttempt(player);
        a.eligible = false;
        a.finished = true;
        breakChain(a);
    }
    private static void breakChain(Attempt a) { a.chain = 0; a.lastSuccessTick = -1; }
    private static void clear(UUID id) {
        ATTEMPTS.remove(id); EARLY_INPUTS.remove(id); BLUE_HOLD_TICKS.remove(id); BLUE_INPUTS.remove(id);
    }
    @SubscribeEvent public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) { clear(event.getEntity().getUUID()); }
    @SubscribeEvent public static void onClone(PlayerEvent.Clone event) { if (event.isWasDeath()) clear(event.getEntity().getUUID()); }
    @SubscribeEvent public static void onDimension(PlayerEvent.PlayerChangedDimensionEvent event) { clear(event.getEntity().getUUID()); }
    @SubscribeEvent public static void onStop(ServerStoppedEvent event) {
        ATTEMPTS.clear(); EARLY_INPUTS.clear(); BLUE_HOLD_TICKS.clear(); BLUE_INPUTS.clear();
    }
}
