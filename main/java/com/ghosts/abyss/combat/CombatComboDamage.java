package com.ghosts.abyss.combat;

import com.ghosts.abyss.mixin.SoulDamageCooldownAccess;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;

import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;

/** Bypass the preceding Abyss swing's vanilla damage comparison only for the
 * same attacker/target pair. Keep ordinary invulnerability for unrelated hits. */
final class CombatComboDamage {
    private CombatComboDamage() {}
    private record Previous(UUID attacker, long tick, int time, float lastHurt) {}
    // Entity identity avoids stale state after death, respawn or dimension transfer.
    // Weak keys do not hold unloaded targets in memory.
    private static final Map<LivingEntity, Previous> PREVIOUS = new WeakHashMap<>();

    static boolean hurt(ServerPlayer attacker, LivingEntity target, DamageSource source, float amount) {
        if (!CombatImpact.isResolvingHit(attacker, target)) return target.hurt(source, amount);
        SoulDamageCooldownAccess access = (SoulDamageCooldownAccess) target;
        long now = target.level().getGameTime();
        int oldTime = target.invulnerableTime;
        float oldLast = access.abyss$getLastHurt();
        float oldHealth = target.getHealth(), oldAbsorption = target.getAbsorptionAmount();
        Previous previous = PREVIOUS.get(target);
        long elapsed = previous == null ? Long.MAX_VALUE : now - previous.tick();
        // Require the cooldown to still match the last accepted swing. A hit
        // that replaced lastHurt or refreshed invulnerableTime is not ours.
        boolean followUp = previous != null && previous.attacker().equals(attacker.getUUID())
                && elapsed > 0 && elapsed < 20 && oldTime > 10
                && oldTime <= previous.time() - elapsed + 1
                && Float.compare(oldLast, previous.lastHurt()) == 0;
        if (followUp) target.invulnerableTime = 0;
        boolean returned = false;
        boolean damaged = false;
        try {
            returned = target.hurt(source, amount);
            damaged = target.getHealth() < oldHealth || target.getAbsorptionAmount() < oldAbsorption;
            return returned || damaged;
        } finally {
            // Failed contacts/parries do not clear existing protection or mark
            // a new successful swing. Soul bonus already preserves its own timer.
            if (!damaged && followUp) {
                target.invulnerableTime = oldTime;
                access.abyss$setLastHurt(oldLast);
            }
            if (damaged && target.isAlive()) {
                PREVIOUS.put(target, new Previous(attacker.getUUID(), now,
                        target.invulnerableTime, access.abyss$getLastHurt()));
            } else if (!target.isAlive()) {
                PREVIOUS.remove(target);
            }
        }
    }
}
