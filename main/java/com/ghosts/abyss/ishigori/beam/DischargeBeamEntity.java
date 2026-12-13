package com.ghosts.abyss.ishigori.beam;

import com.ghosts.abyss.init.JujutsuSlopEntities;
import com.ghosts.abyss.combat.TechniqueGuard;
import com.ghosts.abyss.tenshadows.MahoragaAdaptation;
import net.mcreator.jujutsucraft.init.JujutsucraftModMobEffects;
import net.mcreator.jujutsucraft.procedures.LogicAttackProcedure;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.network.NetworkHooks;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.joml.Vector3f;

/** One synchronized entity for a sustained beam; no projectile or particle stream. */
public final class DischargeBeamEntity extends Entity {
    private static final EntityDataAccessor<Integer> OWNER = SynchedEntityData.defineId(DischargeBeamEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> LENGTH = SynchedEntityData.defineId(DischargeBeamEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> RADIUS = SynchedEntityData.defineId(DischargeBeamEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> DX = SynchedEntityData.defineId(DischargeBeamEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> DY = SynchedEntityData.defineId(DischargeBeamEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> DZ = SynchedEntityData.defineId(DischargeBeamEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> VISUAL_SCALE = SynchedEntityData.defineId(DischargeBeamEntity.class, EntityDataSerializers.FLOAT);
    private static final int GRANITE_BLAST = 1205;
    private static final DustParticleOptions IMPACT_DUST = new DustParticleOptions(new Vector3f(.40F, .76F, 1F), 1F);
    private static final ResourceKey<DamageType> CURSED_DAMAGE = ResourceKey.create(Registries.DAMAGE_TYPE, new ResourceLocation("jujutsucraft", "damage_curse"));
    private static final int HIT_INTERVAL = 6;
    private final Map<UUID, Integer> lastHit = new HashMap<>();
    private UUID ownerId;
    private int skill, duration, age;
    private float maxLength, damage, terrainCharge;
    private double remainingTerrainBudget;
    // The steerable sustained beam receives a bounded reserve as its aim changes.
    // Locked shots retain their original per-shot budget.
    private static final double TERRAIN_STEER_REFILL_FRACTION = .15D;
    private static final double TERRAIN_STEER_MIN_REFILL = 2D;
    private static final double TERRAIN_STEER_THRESHOLD_SQR = 1.0E-5D;
    private Vec3 lastTerrainAim;
    // Null means continuously follow the owner’s look direction.
    private Vec3 lockedDirection;

    public DischargeBeamEntity(EntityType<? extends DischargeBeamEntity> type, Level level) {
        super(type, level);
        noPhysics = true;
        setNoGravity(true);
    }
    public DischargeBeamEntity(ServerPlayer owner, int skill, int duration, float radius, float maxLength, float damage) {
        this(owner, skill, duration, radius, maxLength, damage, false, 0F);
    }
    public DischargeBeamEntity(ServerPlayer owner, int skill, int duration, float radius, float maxLength, float damage, boolean lockAim) {
        this(owner, skill, duration, radius, maxLength, damage, lockAim, 0F);
    }
    public DischargeBeamEntity(ServerPlayer owner, int skill, int duration, float radius, float maxLength, float damage, boolean lockAim, float charge) {
        this(JujutsuSlopEntities.DISCHARGE_BEAM.get(), owner.level());
        this.ownerId = owner.getUUID();
        entityData.set(OWNER, owner.getId());
        this.skill = skill;
        this.duration = Math.max(1, duration);
        this.maxLength = maxLength;
        this.damage = damage;
        this.terrainCharge = Float.isFinite(charge) ? Math.max(0F, Math.min(1F, charge)) : 0F;
        this.remainingTerrainBudget = DischargeBeamTerrain.initialBudget(terrainCharge);
        entityData.set(RADIUS, Math.max(.01F, radius));
        this.lockedDirection = lockAim ? owner.getLookAngle().normalize() : null;
        updateGeometry(owner, reachableLength());
    }
    @Override protected void defineSynchedData() {
        entityData.define(OWNER, -1);
        entityData.define(LENGTH, 0F);
        entityData.define(RADIUS, .225F);
        entityData.define(DX, 0F);
        entityData.define(DY, 0F);
        entityData.define(DZ, 1F);
        entityData.define(VISUAL_SCALE, 1F);
    }
    public float beamLength() { return entityData.get(LENGTH); }
    public float beamRadius() { return entityData.get(RADIUS); }
    public float visualScale() { return entityData.get(VISUAL_SCALE); }
    public Vec3 beamDirection() { return new Vec3(entityData.get(DX), entityData.get(DY), entityData.get(DZ)).normalize(); }
    public boolean belongsTo(ServerPlayer p) { return p.getUUID().equals(ownerId); }
    public boolean isOwnedBy(Entity e) { return e != null && e.getId() == entityData.get(OWNER); }

    // Rapid Granite Blast and an uncharged standard shot keep instant extension.
    private boolean isChargedGranite() { return skill == GRANITE_BLAST && terrainCharge > 0F; }
    private float reachableLength() {
        if (!isChargedGranite()) return maxLength;
        int extensionTicks = Math.max(2, Math.min(4, (duration + 9) / 10));
        return maxLength * Math.min(1F, (age + 1F) / extensionTicks);
    }
    private float endingScale() {
        if (!isChargedGranite()) return 1F;
        // Only shrink the geometry, never the collision/terrain radius.
        int fadeTicks = Math.max(2, Math.min(4, (duration + 9) / 10));
        return Math.max(.12F, Math.min(1F, (duration - age - .5F) / fadeTicks));
    }
    private static BlockHitResult trace(ServerPlayer p, Vec3 start, Vec3 end) {
        return p.serverLevel().clip(new ClipContext(start, end,
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
    }
    private static BlockHitResult contact(ServerPlayer p, Vec3 forehead, Vec3 dir, float reach) {
        Vec3 muzzle = forehead.add(dir.scale(.55D));
        BlockHitResult front = trace(p, forehead, muzzle);
        return front.getType() == HitResult.Type.BLOCK ? front : trace(p, muzzle, muzzle.add(dir.scale(reach)));
    }
    private BlockHitResult updateGeometry(ServerPlayer p, float reach) {
        Vec3 dir = lockedDirection == null ? p.getLookAngle().normalize() : lockedDirection;
        Vec3 forehead = p.getEyePosition().add(0D, .12D, 0D);
        Vec3 muzzle = forehead.add(dir.scale(.55D));
        BlockHitResult front = trace(p, forehead, muzzle);
        boolean muzzleBlocked = front.getType() == HitResult.Type.BLOCK;
        Vec3 start = muzzleBlocked ? front.getLocation() : muzzle;
        BlockHitResult endHit = muzzleBlocked ? front : trace(p, start, start.add(dir.scale(reach)));
        Vec3 end = muzzleBlocked ? start : endHit.getLocation();
        setPos(start.x, start.y, start.z);
        setDeltaMovement(Vec3.ZERO);
        entityData.set(DX, (float)dir.x);
        entityData.set(DY, (float)dir.y);
        entityData.set(DZ, (float)dir.z);
        entityData.set(LENGTH, (float)Math.max(0D, Math.min(reach, end.subtract(start).dot(dir))));
        entityData.set(VISUAL_SCALE, endingScale());
        return endHit;
    }
    private static Vec3 clip(ServerPlayer p, Vec3 start, Vec3 end) {
        var hit = p.serverLevel().clip(new ClipContext(start, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
        return hit.getType() == HitResult.Type.MISS ? end : hit.getLocation();
    }
    private void replenishSteeringBudget(Vec3 dir) {
        if (skill != GRANITE_BLAST || lockedDirection != null) return;
        if (lastTerrainAim == null) { lastTerrainAim = dir; return; }
        // Keep the last qualifying direction so tiny changes can accumulate.
        if (dir.distanceToSqr(lastTerrainAim) < TERRAIN_STEER_THRESHOLD_SQR) return;
        lastTerrainAim = dir;
        double cap = DischargeBeamTerrain.initialBudget(terrainCharge);
        double refill = Math.max(TERRAIN_STEER_MIN_REFILL, cap * TERRAIN_STEER_REFILL_FRACTION);
        remainingTerrainBudget = Math.min(cap, remainingTerrainBudget + refill);
    }
    @Override public void tick() {
        super.tick();
        if (!(level() instanceof ServerLevel server)) return;
        Entity e = ownerId == null ? null : server.getEntity(ownerId);
        if (!(e instanceof ServerPlayer owner) || !owner.isAlive() || owner.isSpectator()
                || owner.getPersistentData().getDouble("skill") != skill
                || !owner.hasEffect(JujutsucraftModMobEffects.CURSED_TECHNIQUE.get()) || age >= duration) {
            discard();
            return;
        }
        DischargeBeamMovement.lock(owner);
        // Clear contact blocks first, then clip the rendered/damaging beam to the
        // surviving terrain. Never extend the beam through an unbreakable wall.
        Vec3 dir = lockedDirection == null ? owner.getLookAngle().normalize() : lockedDirection;
        Vec3 forehead = owner.getEyePosition().add(0D, .12D, 0D);
        float reach = reachableLength();
        // Only Rapid Granite Blast is extinguishable. Standard charged/uncharged
        // Granite Blast and Multiple Granite Blast retain their original behavior.
        if (skill == TechniqueGuard.RAPID_GRANITE_SKILL) {
            Vec3 end = contact(owner, forehead, dir, reach).getLocation();
            if (TechniqueGuard.interceptRapidBeam(owner, forehead, end, beamRadius())) {
                discard();
                return;
            }
        }
        // Sample pre-cut contact only on effect ticks; this lets a destroyed
        // surface leave debris even when the beam's new endpoint is in air.
        boolean emitImpact = skill == GRANITE_BLAST && age % 3 == 0;
        BlockHitResult before = emitImpact ? contact(owner, forehead, dir, reach) : null;
        BlockState oldState = before != null && before.getType() == HitResult.Type.BLOCK
                && server.hasChunkAt(before.getBlockPos()) ? server.getBlockState(before.getBlockPos()) : null;
        replenishSteeringBudget(dir);
        remainingTerrainBudget = DischargeBeamTerrain.cut(server, owner, forehead, dir,
                reach + .55D, beamRadius(), terrainCharge, remainingTerrainBudget);
        BlockHitResult after = updateGeometry(owner, reach);
        if (emitImpact) {
            boolean brokeContact = oldState != null && !oldState.isAir()
                    && server.hasChunkAt(before.getBlockPos())
                    && server.getBlockState(before.getBlockPos()).isAir();
            if (brokeContact) impactParticles(server, before, oldState);
            else if (after.getType() == HitResult.Type.BLOCK) impactParticles(server, after, null);
        }
        if (beamLength() > .01F) hitTargets(server, owner);
        age++;
    }
    private void impactParticles(ServerLevel server, BlockHitResult contact, BlockState brokenState) {
        // Place the particles just outside the struck face; no damage or extra terrain work.
        Vec3 point = contact.getLocation().add(Vec3.atLowerCornerOf(contact.getDirection().getNormal()).scale(.12D));
        double spread = .10D + .35D * terrainCharge;
        int sparks = 3 + Math.round(5F * terrainCharge);
        server.sendParticles(IMPACT_DUST, point.x, point.y, point.z, sparks,
                spread, spread, spread, .06D);
        if (brokenState != null) {
            server.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, brokenState),
                    point.x, point.y, point.z, 3 + Math.round(4F * terrainCharge),
                    spread, spread, spread, .10D);
            if (terrainCharge >= .5F) server.sendParticles(ParticleTypes.EXPLOSION,
                    point.x, point.y, point.z, 1, .08D, .08D, .08D, 0D);
        } else if (terrainCharge >= .25F) {
            server.sendParticles(ParticleTypes.CLOUD, point.x, point.y, point.z, 3, spread, spread, spread, .025D);
        }
    }
    private void hitTargets(ServerLevel server, ServerPlayer owner) {
        Vec3 start = position();
        Vec3 end = start.add(beamDirection().scale(beamLength()));
        double radius = beamRadius();
        DamageSource source = new DamageSource(server.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(CURSED_DAMAGE), owner);
        for (LivingEntity target : server.getEntitiesOfClass(LivingEntity.class, new AABB(start, end).inflate(radius),
                t -> t != owner && t.isAlive() && !t.isSpectator())) {
            Integer last = lastHit.get(target.getUUID());
            if (last != null && age - last < HIT_INTERVAL) continue;
            var box = target.getBoundingBox().inflate(radius);
            if (!box.contains(start) && box.clip(start, end).isEmpty()) continue;
            // Stop the wide hitbox from reaching through walls near the beam's edges.
            Vec3 center = target.getBoundingBox().getCenter();
            if (clip(owner, start, center).distanceToSqr(center) > .0001D) continue;
            if (!LogicAttackProcedure.execute(server, owner, target)) continue;
            String key = "skill" + skill;
            MahoragaAdaptation.prepareTechniqueGuard(target, key);
            float before = target.getHealth();
            boolean accepted = target.hurt(source, damage);
            if (accepted || target.getHealth() < before) MahoragaAdaptation.expose(target, key);
            // Avoid hammering shields or other canceled damage hooks every tick.
            lastHit.put(target.getUUID(), age);
        }
    }
    @Override protected void readAdditionalSaveData(CompoundTag tag) {}
    @Override protected void addAdditionalSaveData(CompoundTag tag) {}
    @Override public boolean shouldBeSaved() { return false; }
    @Override public boolean shouldRenderAtSqrDistance(double distance) { return distance < 192D * 192D; }
    @Override public boolean isPickable() { return false; }
    @Override public boolean isAttackable() { return false; }
    @Override public Packet<ClientGamePacketListener> getAddEntityPacket() { return NetworkHooks.getEntitySpawningPacket(this); }
}
