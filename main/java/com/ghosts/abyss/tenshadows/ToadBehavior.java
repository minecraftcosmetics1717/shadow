package com.ghosts.abyss.tenshadows;

import com.ghosts.abyss.grab.GrabManager;
import com.ghosts.abyss.grab.ScriptedGrab;
import com.ghosts.abyss.technique.TechniqueCooldownManager;
import net.mcreator.jujutsucraft.entity.ToadEntity;
import net.mcreator.jujutsucraft.init.JujutsucraftModMobEffects;
import net.mcreator.jujutsucraft.procedures.DieTenShadowsTechniqueProcedure;
import net.mcreator.jujutsucraft.procedures.LogicAttackProcedure;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Player-owned Toads use a short, non-damaging support pull. NPC AI is unchanged. */
@Mod.EventBusSubscriber(modid = "abyss", bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class ToadBehavior {
    private static final ResourceLocation WELLS = new ResourceLocation("jujutsucrafts", "the_wells_unknown_abyss");
    private static final String NEXT_GRAB = "abyss_toad_next_grab";
    private static final double RANGE = 32D;
    private static final TagKey<EntityType<?>> TEN_SHADOWS = TagKey.create(Registries.ENTITY_TYPE,
            new ResourceLocation("jujutsucraft", "ten_shadows_technique"));
    private static final double STEP = 2D;
    private static final int TARGET_CHECK_INTERVAL = 2;
    private static final double[] ARRIVAL_HEIGHTS = {0D, .5D, 1D, 1.5D, 2D, -.5D, -1D};
    private static final double[] ARRIVAL_ANGLES = {0D, 45D, -45D, 90D, -90D, 135D, -135D, 180D};
    private static final int MAX_PULL_TICKS = 40;
    private static final int COOLDOWN_TICKS = 160;
    private static final DustParticleOptions TONGUE = new DustParticleOptions(new Vector3f(.91F, .35F, .49F), .85F);
    private static final Map<UUID, Pull> ACTIVE = new HashMap<>();

    private static final class Pull {
        final Mob toad;
        final LivingEntity target;
        final ServerPlayer owner;
        final boolean ritual;
        int ticks;
        Pull(Mob toad, LivingEntity target, ServerPlayer owner, boolean ritual) {
            this.toad = toad; this.target = target; this.owner = owner; this.ritual = ritual;
        }
    }
    private ToadBehavior() {}

    private static boolean winged(Entity entity) {
        return WELLS.equals(ForgeRegistries.ENTITY_TYPES.getKey(entity.getType()));
    }
    private static boolean supported(Entity entity) { return entity instanceof ToadEntity || winged(entity); }

    private static ServerPlayer owner(Mob toad) {
        if (!(toad.level() instanceof ServerLevel level) || !supported(toad)
                || toad.getPersistentData().getBoolean("domain_entity")) return null;
        try {
            Entity owner = level.getEntity(UUID.fromString(toad.getPersistentData().getString("OWNER_UUID")));
            return owner instanceof ServerPlayer player && player.isAlive() && !player.isSpectator() ? player : null;
        } catch (IllegalArgumentException ignored) { return null; }
    }
    private static boolean ritual(Mob toad) {
        // JC sets Ambush=true on a tamed summon, not on a taming ritual.
        return !winged(toad) && !toad.getPersistentData().getBoolean("Ambush");
    }
    private static boolean blocked(Mob toad, LivingEntity target) {
        return target.hasEffect(JujutsucraftModMobEffects.INFINITY_EFFECT.get())
                && !toad.hasEffect(JujutsucraftModMobEffects.DOMAIN_AMPLIFICATION.get());
    }
    private static boolean eligible(Mob toad, LivingEntity target, ServerPlayer owner, boolean ritual) {
        if (target == null || target == toad || !target.isAlive() || target.level() != toad.level()
                || target.isPassenger() || target.isVehicle() || target.isSpectator()
                || target instanceof Player p && p.isCreative()
                || blocked(toad, target)) return false;
        if (ritual) return target == owner;
        if (target == owner) return false;
        var tag = target.getPersistentData();
        // Untamed ritual shikigami also carry the summoner's OWNER_UUID and
        // friend_num2. They are opponents, not friendly summons (Ambush=false).
        // Check this BEFORE the ordinary ownership/friend exclusions.
        if (owner.getStringUUID().equals(tag.getString("OWNER_UUID"))) {
            return target.getType().is(TEN_SHADOWS) && !tag.getBoolean("Ambush")
                    && !tag.getBoolean("Despawn") && !tag.getBoolean("flag_despawn")
                    && !tag.getBoolean("domain_entity")
                    && (owner.getStringUUID().equals(tag.getString("TARGET_UUID"))
                    || target instanceof Mob mob && mob.getTarget() == owner);
        }
        double friend = owner.getPersistentData().getDouble("friend_num");
        if (friend != 0D && (friend == target.getPersistentData().getDouble("friend_num")
                || friend == target.getPersistentData().getDouble("friend_num2"))) return false;
        return LogicAttackProcedure.execute(toad.level(), toad, target);
    }
    private static boolean available(Mob toad, LivingEntity target, ServerPlayer owner, boolean ritual) {
        return eligible(toad, target, owner, ritual) && toad.distanceToSqr(target) <= RANGE * RANGE
                && toad.hasLineOfSight(target) && !GrabManager.isGrabbed(target)
                && !ScriptedGrab.isHeld(target) && !ScriptedGrab.isHolding(target)
                && (!(target instanceof ServerPlayer p) || !GrabManager.isGrabbing(p));
    }
    private static LivingEntity choose(Mob toad, ServerPlayer owner, boolean ritual) {
        if (ritual) return available(toad, owner, owner, true) ? owner : null;
        LivingEntity recent = owner.getLastHurtMob();
        if (owner.tickCount - owner.getLastHurtMobTimestamp() <= 100 && available(toad, recent, owner, false)) return recent;
        recent = owner.getLastHurtByMob();
        if (owner.tickCount - owner.getLastHurtByMobTimestamp() <= 100 && available(toad, recent, owner, false)) return recent;
        if (available(toad, toad.getTarget(), owner, false)) return toad.getTarget();
        // Enemy includes hostile flying mobs that do not extend Monster.
        // Also include mobs actively targeting the owner and ritual shikigami.
        // All candidates still pass the same distance, sight and ally checks.
        LivingEntity nearest = null;
        double best = RANGE * RANGE;
        for (LivingEntity e : toad.level().getEntitiesOfClass(LivingEntity.class, toad.getBoundingBox().inflate(RANGE),
                e -> e instanceof Enemy || e instanceof Player || e.getType().is(TEN_SHADOWS)
                        || e instanceof Mob mob && mob.getTarget() == owner)) {
            double distance = toad.distanceToSqr(e);
            if (distance <= best && available(toad, e, owner, false)) { best = distance; nearest = e; }
        }
        return nearest;
    }

    /** Called before JC/JJSK's regular Toad procedure. True means the pull owns this tick. */
    public static boolean tick(Entity entity) {
        if (!(entity instanceof Mob toad) || !(toad.level() instanceof ServerLevel level) || !supported(toad)) return false;
        Pull active = ACTIVE.get(toad.getUUID());
        if (active != null) { advance(level, active); return true; }
        ServerPlayer owner = owner(toad);
        if (owner == null || !toad.isAlive() || toad.isVehicle() || toad.isPassenger()
                || toad.getPersistentData().getBoolean("flag_despawn")
                || owner.getPersistentData().getDouble("skill") == 604D
                || toad.getPersistentData().getDouble("skill") != 0D
                || toad.tickCount % TARGET_CHECK_INTERVAL != 0 || level.getGameTime() < toad.getPersistentData().getLong(NEXT_GRAB)) return false;
        boolean ritual = ritual(toad);
        LivingEntity target = choose(toad, owner, ritual);
        if (target == null || !ScriptedGrab.startAtRange(toad, target, RANGE)) return false;
        Pull pull = new Pull(toad, target, owner, ritual);
        ACTIVE.put(toad.getUUID(), pull);
        toad.setTarget(target);
        if (toad instanceof ToadEntity normal) normal.setAnimation("attack");
        advance(level, pull);
        return true;
    }

    /** Prevent ordinary attack calculation for allied support Toads, not ritual opponents. */
    public static boolean suppressGenericAttack(Entity entity) {
        if (!(entity instanceof Mob toad) || !(toad.level() instanceof ServerLevel) || !supported(toad)) return false;
        return ACTIVE.containsKey(toad.getUUID()) || (owner(toad) != null && !ritual(toad));
    }

    private static boolean valid(Pull pull) {
        Mob toad = pull.toad;
        return owner(toad) == pull.owner && toad.isAlive() && !toad.isRemoved() && !toad.isVehicle()
                && !toad.isPassenger() && !toad.getPersistentData().getBoolean("flag_despawn")
                && pull.owner.getPersistentData().getDouble("skill") != 604D
                && eligible(toad, pull.target, pull.owner, pull.ritual)
                && toad.distanceToSqr(pull.target) <= (RANGE + 2D) * (RANGE + 2D)
                && ScriptedGrab.isHolding(toad) && ScriptedGrab.isHeld(pull.target);
    }
    private static void advance(ServerLevel level, Pull pull) {
        Mob toad = pull.toad;
        LivingEntity target = pull.target;
        if (!valid(pull) || ++pull.ticks > MAX_PULL_TICKS) {
            finish(pull, false); return;
        }
        // Line of sight is checked only before the tongue attaches. Once held,
        // terrain cannot break the tether; only a safe destination is required.
        toad.getNavigation().stop();
        toad.setDeltaMovement(0D, toad.getDeltaMovement().y, 0D);
        toad.getLookControl().setLookAt(target, 90F, 90F);
        double arrive = Math.max(1.35D, (toad.getBbWidth() + target.getBbWidth()) * .5D + .35D);
        Vec3 arrival = findArrival(level, toad, target, arrive);
        if (arrival == null) {
            // Keep the tether and retry if no clear landing spot exists yet.
            // Never release a target into a solid block to force a success.
            tongue(level, toad, target);
            return;
        }
        Vec3 difference = arrival.subtract(target.position());
        double distance = difference.length();
        if (distance <= .10D && clearAt(level, target, target.position())) {
            finish(pull, true); return;
        }
        Vec3 position = nextClearPosition(level, target, arrival, difference, distance);
        target.setDeltaMovement(Vec3.ZERO);
        target.fallDistance = 0F;
        if (target instanceof ServerPlayer player) {
            player.connection.teleport(position.x, position.y, position.z, player.getYRot(), player.getXRot(), Set.of());
            player.connection.send(new ClientboundSetEntityMotionPacket(target));
        } else target.teleportTo(position.x, position.y, position.z);
        target.hurtMarked = true;
        tongue(level, toad, target);
        if (target.position().distanceToSqr(arrival) <= .01D && clearAt(level, target, target.position())) finish(pull, true);
    }

    /** Find a non-overlapping arrival near the toad, including steps and ledges. */
    private static Vec3 findArrival(ServerLevel level, Mob toad, LivingEntity target, double radius) {
        Vec3 horizontal = target.position().subtract(toad.position()).multiply(1D, 0D, 1D);
        if (horizontal.lengthSqr() < 1E-6D) horizontal = Vec3.directionFromRotation(0F, toad.getYRot());
        horizontal = horizontal.normalize();
        // Prefer the original approach direction; try other sides only if blocked.
        for (double extra : new double[]{0D, .5D, 1D}) {
            for (double angle : ARRIVAL_ANGLES) {
                Vec3 offset = horizontal.yRot((float) Math.toRadians(angle)).scale(radius + extra);
                for (double height : ARRIVAL_HEIGHTS) {
                    Vec3 candidate = toad.position().add(offset).add(0D, height, 0D);
                    if (clearAt(level, target, candidate)) return candidate;
                }
            }
        }
        return null;
    }

    /** Move normally at STEP, or skip blocked intermediate positions while held. */
    private static Vec3 nextClearPosition(ServerLevel level, LivingEntity target, Vec3 arrival,
                                          Vec3 difference, double distance) {
        if (distance <= STEP) return arrival;
        Vec3 origin = target.position();
        Vec3 direction = difference.scale(1D / distance);
        // Do not sweep against intervening blocks. Only test landing positions,
        // so the grab crosses a wall without leaving the entity inside it.
        for (double progress = STEP; progress < distance; progress += .5D) {
            Vec3 candidate = origin.add(direction.scale(progress));
            if (clearAt(level, target, candidate)) return candidate;
        }
        return arrival;
    }

    private static boolean clearAt(ServerLevel level, LivingEntity target, Vec3 position) {
        var box = target.getBoundingBox().move(position.subtract(target.position()));
        return box.minY >= level.getMinBuildHeight() && box.maxY <= level.getMaxBuildHeight()
                && level.hasChunkAt(BlockPos.containing(position))
                && level.getWorldBorder().isWithinBounds(box)
                && level.noCollision(target, box);
    }
    private static void tongue(ServerLevel level, Mob toad, LivingEntity target) {
        Vec3 mouth = toad.position().add(0D, toad.getBbHeight() * .70D, 0D);
        Vec3 end = target.getBoundingBox().getCenter();
        Vec3 direction = end.subtract(mouth);
        if (direction.lengthSqr() < 1E-5D) return;
        mouth = mouth.add(direction.normalize().scale(toad.getBbWidth() * .35D));
        Vec3 line = end.subtract(mouth);
        int points = Math.max(2, (int) Math.ceil(line.length() / .30D));
        for (int i = 0; i <= points; i++) {
            Vec3 p = mouth.add(line.scale(i / (double) points));
            level.sendParticles(TONGUE, p.x, p.y, p.z, 1, 0D, 0D, 0D, 0D);
        }
    }
    private static void finish(Pull pull, boolean success) {
        Mob toad = pull.toad;
        if (!ACTIVE.remove(toad.getUUID(), pull)) return;
        ScriptedGrab.release(toad, pull.target, false);
        if (toad.level() instanceof ServerLevel level) {
            toad.getPersistentData().putLong(NEXT_GRAB, level.getGameTime() + COOLDOWN_TICKS);
            if (success && !pull.ritual && toad.isAlive() && owner(toad) == pull.owner) {
                if (!pull.owner.isCreative()) TechniqueCooldownManager.startCooldown(pull.owner, 610, COOLDOWN_TICKS);
                recall(level, toad);
            }
        }
    }
    private static void recall(ServerLevel level, Mob toad) {
        // Native recall bookkeeping prevents the ordinary Toad being marked permanently lost.
        if (toad instanceof ToadEntity) {
            var tag = toad.getPersistentData();
            tag.putBoolean("Ambush", false);
            tag.putBoolean("Despawn", true);
            tag.putDouble("Ambush_Number", 1D);
            DieTenShadowsTechniqueProcedure.execute(level, toad);
        }
        // The winged variant is a combined summon with no native shikigami index.
        // Do not run the ordinary Toad death procedure for it.
        level.sendParticles(ParticleTypes.SQUID_INK, toad.getX(), toad.getY() + toad.getBbHeight() * .5D,
                toad.getZ(), 60, .3D, .25D, .3D, .04D);
        toad.discard();
    }
    @SubscribeEvent
    public static void cleanup(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || ACTIVE.isEmpty()) return;
        for (Pull pull : java.util.List.copyOf(ACTIVE.values())) {
            if (!(pull.toad.level() instanceof ServerLevel level) || level.getEntity(pull.toad.getUUID()) != pull.toad
                    || level.getEntity(pull.target.getUUID()) != pull.target || !valid(pull)) finish(pull, false);
        }
    }
    @SubscribeEvent
    public static void stopped(ServerStoppedEvent event) {
        for (Pull pull : java.util.List.copyOf(ACTIVE.values())) finish(pull, false);
    }
}
