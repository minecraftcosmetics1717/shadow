package com.ghosts.abyss.tenshadows;

import net.mcreator.jujutsucraft.entity.PiercingOxEntity;
import net.mcreator.jujutsucraft.init.JujutsucraftModMobEffects;
import net.mcreator.jujutsucraft.procedures.LogicAttackProcedure;
import net.mcreator.jujutsucraft.procedures.RangeAttackProcedure;
import net.mcreator.jujutsucraft.procedures.ResetCounterProcedure;
import net.minecraft.core.registries.Registries;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.TagKey;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.EntityLeaveLevelEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.IdentityHashMap;
import java.util.Map;
import java.util.UUID;

/** Owns only Piercing Ox's charge and target acquisition. JC still owns summoning,
 * follow/recall, combat modifiers, attack scheduling and the taming ritual. */
@Mod.EventBusSubscriber(modid = "abyss", bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class PiercingOxBehavior {
    public static final double FOLLOW_RANGE = 48D;
    public static final float STEP_HEIGHT = 1F;
    public static final int TARGET_CHECK_INTERVAL = 10;
    public static final int WINDUP_TICKS = 5;
    public static final int RECOVERY_TICKS = 12;
    public static final int MAX_CHARGE_TICKS = 40;
    public static final double CHARGE_SPEED = 2.5D;
    public static final double MAX_CHARGE_DISTANCE = 60D;
    public static final double BASE_DAMAGE = 15D;
    public static final double DAMAGE_PER_BLOCK = 1.5D;
    private static final int OWNER_COMBAT_MEMORY = 100;
    private static final int MAX_GROUND_WAIT = 40;
    private static final String CHARGING = "abyss_piercing_ox_charging";
    private static final TagKey<EntityType<?>> SHIKIGAMI = tag("jujutsucraft", "ten_shadows_technique");
    private static final TagKey<EntityType<?>> NOT_LIVING = tag("forge", "not_living");
    private static final TagKey<EntityType<?>> RANGED_AMMO = tag("forge", "ranged_ammo");
    private static final Map<PiercingOxEntity, Charge> ACTIVE = new IdentityHashMap<>();
    private enum Phase { GROUND_WAIT, WINDUP, CHARGE, RECOVERY }
    private static final class Charge {
        Phase phase = Phase.GROUND_WAIT;
        int ticks;
        int stalled;
        long lastTick = Long.MIN_VALUE;
        Vec3 direction = Vec3.ZERO;
        Vec3 previous;
        double distance;
    }
    private record Impact(PiercingOxEntity ox, LivingEntity target) {}
    private record Contact(LivingEntity target, double fraction) {}
    // The native attack pipeline is synchronous. Only the selected impact is eligible
    // during this one invocation; other moves and entities remain completely unchanged.
    private static final ThreadLocal<Impact> IMPACT = new ThreadLocal<>();
    private PiercingOxBehavior() {}

    private static TagKey<EntityType<?>> tag(String ns, String path) {
        return TagKey.create(Registries.ENTITY_TYPE, new ResourceLocation(ns, path));
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onJoin(EntityJoinLevelEvent event) {
        if (!(event.getLevel() instanceof ServerLevel) || !(event.getEntity() instanceof PiercingOxEntity ox)) return;
        var range = ox.getAttribute(Attributes.FOLLOW_RANGE);
        if (range != null) range.setBaseValue(FOLLOW_RANGE);
        ox.setMaxUpStep(STEP_HEIGHT);
        // An unloaded charge cannot resume across a teleport or chunk reload.
        if (ox.getPersistentData().getBoolean(CHARGING)) {
            ox.getPersistentData().remove(CHARGING);
            if (ox.getPersistentData().getDouble("skill") == 1D) clearNativeCast(ox);
            stopMotion(ox);
        }
    }

    @SubscribeEvent
    public static void onLeave(EntityLeaveLevelEvent event) {
        if (!event.getLevel().isClientSide() && event.getEntity() instanceof PiercingOxEntity ox) ACTIVE.remove(ox);
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        ACTIVE.clear();
        IMPACT.remove();
    }

    private static boolean active(PiercingOxEntity ox) {
        var nbt = ox.getPersistentData();
        return ox.isAlive() && !ox.isRemoved() && !nbt.getBoolean("flag_despawn") && !nbt.getBoolean("Despawn");
    }

    private static LivingEntity owner(ServerLevel level, PiercingOxEntity ox) {
        return resolve(level, ox.getPersistentData().getString("OWNER_UUID"));
    }

    private static LivingEntity resolve(ServerLevel level, String id) {
        if (id.isEmpty()) return null;
        try {
            Entity entity = level.getEntity(UUID.fromString(id));
            return entity instanceof LivingEntity living && living.isAlive() && !living.isRemoved()
                    && !living.isSpectator() ? living : null;
        } catch (IllegalArgumentException ignored) { return null; }
    }

    private static boolean targetable(PiercingOxEntity ox, LivingEntity target) {
        if (target == null || target == ox || !target.isAlive() || target.isRemoved()
                || target.level() != ox.level() || target.isSpectator()
                || target instanceof Player p && p.isCreative()
                || target.getType().is(NOT_LIVING) || target.getType().is(RANGED_AMMO)
                || !ox.canAttack(target)) return false;
        var data = target.getPersistentData();
        return !data.getBoolean("Despawn") && !data.getBoolean("flag_despawn");
    }

    private static boolean eligible(PiercingOxEntity ox, LivingEntity owner, LivingEntity target) {
        if (!targetable(ox, target)) return false;
        var data = ox.getPersistentData();
        // Untamed ritual Oxen charge their summoner, not the summoner's enemies.
        if (owner != null && !data.getBoolean("Ambush")) {
            return target == owner && LogicAttackProcedure.execute(ox.level(), ox, target);
        }
        if (data.getBoolean("Ambush") && owner == null) return false;
        if (target == owner || ox.isAlliedTo(target) || owner != null && owner.isAlliedTo(target)) return false;
        var targetData = target.getPersistentData();
        if (owner != null && owner.getStringUUID().equals(targetData.getString("OWNER_UUID"))) {
            // The owner's untamed ritual shikigami is an opponent, not an ally.
            if (!target.getType().is(SHIKIGAMI) || targetData.getBoolean("Ambush")
                    || targetData.getBoolean("domain_entity")) return false;
            if (!owner.getStringUUID().equals(targetData.getString("TARGET_UUID"))
                    && !(target instanceof Mob mob && mob.getTarget() == owner)) return false;
        } else {
            double friend = owner == null ? data.getDouble("friend_num") : owner.getPersistentData().getDouble("friend_num");
            if (friend != 0D && (friend == targetData.getDouble("friend_num")
                    || friend == targetData.getDouble("friend_num2"))) return false;
        }
        return LogicAttackProcedure.execute(ox.level(), ox, target);
    }

    private static boolean inRange(PiercingOxEntity ox, LivingEntity owner, LivingEntity target) {
        return eligible(ox, owner, target) && ox.distanceToSqr(target) <= FOLLOW_RANGE * FOLLOW_RANGE;
    }

    private static LivingEntity choose(ServerLevel level, PiercingOxEntity ox, LivingEntity owner) {
        if (owner != null && !ox.getPersistentData().getBoolean("Ambush")) return inRange(ox, owner, owner) ? owner : null;
        if (owner != null) {
            LivingEntity recent = owner.getLastHurtMob();
            if (owner.tickCount - owner.getLastHurtMobTimestamp() <= OWNER_COMBAT_MEMORY && inRange(ox, owner, recent)) return recent;
            recent = owner.getLastHurtByMob();
            if (owner.tickCount - owner.getLastHurtByMobTimestamp() <= OWNER_COMBAT_MEMORY && inRange(ox, owner, recent)) return recent;
            if (owner instanceof Mob mob && inRange(ox, owner, mob.getTarget())) return mob.getTarget();
        }
        if (inRange(ox, owner, ox.getTarget())) return ox.getTarget();
        LivingEntity remembered = resolve(level, ox.getPersistentData().getString("TARGET_UUID"));
        if (inRange(ox, owner, remembered)) return remembered;
        LivingEntity nearest = null;
        double best = FOLLOW_RANGE * FOLLOW_RANGE;
        for (LivingEntity candidate : level.getEntitiesOfClass(LivingEntity.class,
                ox.getBoundingBox().inflate(FOLLOW_RANGE), e -> e instanceof Enemy || e instanceof Player
                        || e.getType().is(SHIKIGAMI) || owner != null && e instanceof Mob mob && mob.getTarget() == owner)) {
            double distance = ox.distanceToSqr(candidate);
            if (distance <= best && inRange(ox, owner, candidate) && ox.hasLineOfSight(candidate)) {
                nearest = candidate;
                best = distance;
            }
        }
        return nearest;
    }

    @SubscribeEvent
    public static void onLivingTick(LivingEvent.LivingTickEvent event) {
        if (!(event.getEntity() instanceof PiercingOxEntity ox) || !(ox.level() instanceof ServerLevel level)) return;
        var data = ox.getPersistentData();
        if (ACTIVE.containsKey(ox) && (!active(ox) || data.getDouble("skill") != 1D
                || !ox.hasEffect(JujutsucraftModMobEffects.CURSED_TECHNIQUE.get())
                || ox.hasEffect(JujutsucraftModMobEffects.STUN.get()) || ox.isPassenger())) {
            cancel(ox);
        }
        if (!active(ox) || data.getBoolean("domain_entity") || data.getDouble("skill") != 0D
                || ox.hasEffect(JujutsucraftModMobEffects.CURSED_TECHNIQUE.get())
                || ox.hasEffect(JujutsucraftModMobEffects.STUN.get())
                || ox.tickCount % TARGET_CHECK_INTERVAL != 0) return;
        LivingEntity owner = owner(level, ox);
        if (data.getBoolean("Ambush") && owner == null) return;
        if (!data.getString("OWNER_UUID").isEmpty() && owner == null) return;
        LivingEntity target = choose(level, ox, owner);
        LivingEntity before = ox.getTarget();
        if (before != target) ox.setTarget(target);
        if (ox.getTarget() != target) return;
        data.putString("TARGET_UUID", target == null ? "" : target.getStringUUID());
        if (target == null && before != null) {
            data.putDouble("cnt_target", 0D);
            ox.getNavigation().stop();
        }
    }

    /** Invoked from the original AttackPiecingOx procedure only for the actual Ox. */
    public static void tickCharge(ServerLevel level, PiercingOxEntity ox) {
        if (!active(ox) || ox.getPersistentData().getDouble("skill") != 1D
                || !ox.hasEffect(JujutsucraftModMobEffects.CURSED_TECHNIQUE.get())) {
            if (ACTIVE.containsKey(ox)) cancel(ox);
            return;
        }
        if (ox.hasEffect(JujutsucraftModMobEffects.STUN.get()) || ox.isPassenger()) { cancel(ox); return; }
        Charge charge = ACTIVE.computeIfAbsent(ox, ignored -> {
            ox.getPersistentData().putBoolean(CHARGING, true);
            return new Charge();
        });
        // Some addon wrappers also delegate to the original attack procedure.
        // Never advance a charge twice in the same server tick.
        if (charge.lastTick == level.getGameTime()) return;
        charge.lastTick = level.getGameTime();
        ox.getNavigation().stop();
        LivingEntity owner = owner(level, ox);
        if (ox.getPersistentData().getBoolean("Ambush") && owner == null) { cancel(ox); return; }
        switch (charge.phase) {
            case GROUND_WAIT -> {
                stopMotion(ox);
                if (ox.onGround()) {
                    charge.phase = Phase.WINDUP;
                    charge.ticks = 0;
                    ox.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, WINDUP_TICKS, 9, false, false));
                    level.sendParticles(ParticleTypes.CLOUD, ox.getX(), ox.getY() + .1D, ox.getZ(), 12, .3D, .1D, .3D, .08D);
                } else if (++charge.ticks >= MAX_GROUND_WAIT) cancel(ox);
            }
            case WINDUP -> {
                stopMotion(ox);
                if (++charge.ticks < WINDUP_TICKS) return;
                LivingEntity target = ox.getTarget();
                if (!inRange(ox, owner, target)) { cancel(ox); return; }
                Vec3 direction = target.position().subtract(ox.position()).multiply(1D, 0D, 1D);
                if (direction.lengthSqr() < 1E-6D) direction = Vec3.directionFromRotation(0F, ox.getYRot());
                charge.direction = direction.normalize();
                charge.previous = ox.position();
                charge.distance = 0D;
                charge.phase = Phase.CHARGE;
                charge.ticks = 0;
                charge.stalled = 0;
                level.playSound(null, ox.blockPosition(), SoundEvents.END_GATEWAY_SPAWN, SoundSource.NEUTRAL, 2F, .7F);
                level.sendParticles(ParticleTypes.CLOUD, ox.getX(), ox.getY() + .2D, ox.getZ(), 20, .5D, .1D, .5D, .15D);
                Contact contact = firstContact(level, ox, owner, charge.previous, charge.previous);
                if (contact != null) { impact(level, ox, charge, contact.target(), 0D); recover(ox, charge); }
                else move(ox, charge);
            }
            case CHARGE -> advance(level, ox, owner, charge);
            case RECOVERY -> {
                stopMotion(ox);
                if (++charge.ticks >= RECOVERY_TICKS) cancel(ox);
            }
        }
    }

    private static void advance(ServerLevel level, PiercingOxEntity ox, LivingEntity owner, Charge charge) {
        Vec3 now = ox.position();
        Vec3 delta = now.subtract(charge.previous);
        double traveled = delta.horizontalDistance();
        // Native follow can teleport a summon. Never count that as charge distance or
        // sweep a damage box between two unrelated locations.
        if (traveled > CHARGE_SPEED + 2D || Math.abs(delta.y) > 3D || delta.dot(charge.direction) < -.15D) {
            recover(ox, charge); return;
        }
        double allowed = Math.min(traveled, Math.max(0D, MAX_CHARGE_DISTANCE - charge.distance));
        Vec3 end = traveled > 1E-6D ? charge.previous.add(delta.scale(allowed / traveled)) : now;
        Contact contact = firstContact(level, ox, owner, charge.previous, end);
        if (contact != null) {
            impact(level, ox, charge, contact.target(), charge.distance + allowed * contact.fraction());
            recover(ox, charge);
            return;
        }
        charge.distance += allowed;
        charge.previous = now;
        charge.stalled = traveled < .05D ? charge.stalled + 1 : 0;
        if (++charge.ticks >= MAX_CHARGE_TICKS || charge.distance >= MAX_CHARGE_DISTANCE - 1E-4D
                || ox.horizontalCollision || charge.stalled >= 2) {
            recover(ox, charge);
            return;
        }
        move(ox, charge);
    }

    /** Sweep the Ox's footprint along the actually traveled segment, not a predicted path. */
    private static Contact firstContact(ServerLevel level, PiercingOxEntity ox, LivingEntity owner, Vec3 start, Vec3 end) {
        AABB startBox = ox.getBoundingBox().move(start.subtract(ox.position()));
        AABB search = startBox.expandTowards(end.subtract(start)).inflate(.05D);
        double halfWidth = ox.getBbWidth() * .5D + .02D;
        double height = ox.getBbHeight();
        double length = start.distanceTo(end);
        Contact best = null;
        for (LivingEntity candidate : level.getEntitiesOfClass(LivingEntity.class, search, e -> targetable(ox, e))) {
            if (!eligible(ox, owner, candidate)) continue;
            AABB b = candidate.getBoundingBox();
            AABB expanded = new AABB(b.minX - halfWidth, b.minY - height, b.minZ - halfWidth,
                    b.maxX + halfWidth, b.maxY, b.maxZ + halfWidth);
            Vec3 hit = expanded.contains(start) ? start : expanded.clip(start, end).orElse(null);
            if (hit == null) continue;
            double fraction = length < 1E-6D ? 0D : Math.min(1D, start.distanceTo(hit) / length);
            if (best == null || fraction < best.fraction()) best = new Contact(candidate, fraction);
        }
        return best;
    }

    private static void move(PiercingOxEntity ox, Charge charge) {
        double speed = Math.min(CHARGE_SPEED, MAX_CHARGE_DISTANCE - charge.distance);
        float yaw = (float) (Math.toDegrees(Math.atan2(charge.direction.z, charge.direction.x)) - 90D);
        ox.setYRot(yaw);
        ox.setYHeadRot(yaw);
        ox.setYBodyRot(yaw);
        ox.setXRot(0F);
        ox.setDeltaMovement(charge.direction.x * speed, Math.min(0D, ox.getDeltaMovement().y), charge.direction.z * speed);
        ox.hasImpulse = true;
        // Use JC's ordinary high-speed visual flag (amp 0, not its auto-dash amp).
        ox.addEffect(new MobEffectInstance(JujutsucraftModMobEffects.HIGH_SPEED.get(), 5, 0, false, false));
    }

    private static void impact(ServerLevel level, PiercingOxEntity ox, Charge charge, LivingEntity target, double distance) {
        var data = ox.getPersistentData();
        data.putDouble("Damage", BASE_DAMAGE + DAMAGE_PER_BLOCK * Math.min(MAX_CHARGE_DISTANCE, Math.max(0D, distance)));
        data.putDouble("Range", 4D);
        data.putDouble("knockback", 2D);
        data.putDouble("x_knockback", charge.direction.x * 3D);
        data.putDouble("y_knockback", .5D);
        data.putDouble("z_knockback", charge.direction.z * 3D);
        data.putBoolean("attack", true);
        boolean oldExtinction = data.getBoolean("ExtinctionBlock");
        data.putBoolean("ExtinctionBlock", false);
        Vec3 center = target.getBoundingBox().getCenter();
        Impact previous = IMPACT.get();
        IMPACT.set(new Impact(ox, target));
        try {
            // Keep JC's DamageFix, guard, Infinity, faction, armor and combat effects.
            RangeAttackProcedure.execute(level, center.x, center.y, center.z, ox);
        } finally {
            if (previous == null) IMPACT.remove(); else IMPACT.set(previous);
            data.putBoolean("ExtinctionBlock", oldExtinction);
            data.putDouble("Damage", 0D);
            data.putDouble("x_knockback", 0D);
            data.putDouble("y_knockback", 0D);
            data.putDouble("z_knockback", 0D);
            data.putBoolean("attack", false);
        }
    }

    public static boolean blocksOtherTargets(Entity attacker, Entity target) {
        Impact scope = IMPACT.get();
        return scope != null && scope.ox() == attacker && scope.target() != target;
    }

    public static boolean isImpact(Entity attacker) {
        Impact scope = IMPACT.get();
        return scope != null && scope.ox() == attacker;
    }

    private static void stopMotion(PiercingOxEntity ox) {
        ox.getNavigation().stop();
        ox.setDeltaMovement(0D, ox.getDeltaMovement().y, 0D);
        ox.hasImpulse = true;
    }

    private static void recover(PiercingOxEntity ox, Charge charge) {
        charge.phase = Phase.RECOVERY;
        charge.ticks = 0;
        stopMotion(ox);
        ox.removeEffect(JujutsucraftModMobEffects.HIGH_SPEED.get());
        ox.getPersistentData().putBoolean("attack", false);
    }

    private static void clearNativeCast(PiercingOxEntity ox) {
        ox.getPersistentData().putDouble("skill", 0D);
        ox.removeEffect(JujutsucraftModMobEffects.CURSED_TECHNIQUE.get());
        ResetCounterProcedure.execute(ox);
    }

    private static void cancel(PiercingOxEntity ox) {
        ACTIVE.remove(ox);
        ox.getPersistentData().remove(CHARGING);
        stopMotion(ox);
        ox.removeEffect(JujutsucraftModMobEffects.HIGH_SPEED.get());
        if (ox.getPersistentData().getDouble("skill") == 1D) clearNativeCast(ox);
    }
}
