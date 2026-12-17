package com.ghosts.abyss.angel;

import com.ghosts.abyss.init.JujutsuSlopEntities;
import com.ghosts.abyss.domain.surehit.AngelDomainSureHit;
import com.ghosts.abyss.tenshadows.MahoragaAdaptation;
import net.mcreator.jujutsucraft.entity.EntityJacobsLadderCircleEntity;
import com.ghosts.abyss.entity.VesselBodyEntity;
import net.mcreator.jujutsucraft.init.JujutsucraftModItems;
import net.mcreator.jujutsucraft.procedures.ReturnInsideItemProcedure;
import net.minecraft.tags.TagKey;
import net.mcreator.jujutsucraft.procedures.ChangeDamage1Procedure;
import net.mcreator.jujutsucraft.procedures.ChangeDamage2Procedure;
import net.mcreator.jujutsucraft.procedures.DamageFixProcedure;
import net.mcreator.jujutsucraft.procedures.EffectConfirmProcedure;
import net.mcreator.jujutsucraft.procedures.LogicAttackProcedure;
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
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.network.NetworkHooks;

import java.util.UUID;
import java.util.List;

/** One short-lived pillar per native circle. The circle remains the JC attack source. */
public final class JacobsLadderPillarEntity extends Entity {
    public static final int ACTIVE_TICKS = 24;
    public static final int FADE_TICKS = 5;
    public static final int DESCENT_TICKS = 4;
    private static final int HIT_INTERVAL = 6;
    public static final double FULL_CHARGE_BASE_DAMAGE = 25D * 1.5D;
    public static final float LOWER_EXTENSION = 5F;
    private static final EntityDataAccessor<Float> RADIUS = SynchedEntityData.defineId(JacobsLadderPillarEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> HEIGHT = SynchedEntityData.defineId(JacobsLadderPillarEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Boolean> CHANNEL = SynchedEntityData.defineId(JacobsLadderPillarEntity.class, EntityDataSerializers.BOOLEAN);
    private static final TagKey<EntityType<?>> INCARNATED = TagKey.create(Registries.ENTITY_TYPE, new ResourceLocation("abyss", "incarnated_sorcerers"));
    private static final EntityDataAccessor<Integer> AGE = SynchedEntityData.defineId(JacobsLadderPillarEntity.class, EntityDataSerializers.INT);
    private static final ResourceKey<DamageType> CURSE_DAMAGE = ResourceKey.create(Registries.DAMAGE_TYPE, new ResourceLocation("jujutsucraft", "damage_curse"));
    private static final EntityDataAccessor<Integer> PERSONAL_TARGET = SynchedEntityData.defineId(JacobsLadderPillarEntity.class, EntityDataSerializers.INT);
    private UUID circleId, ownerId, personalTargetId;
    private double chargeMultiplier;
    private int age;
    private int clientAge;
    private boolean playedGroundEffect;
    private final DomainExtinguishment barrierContact = new DomainExtinguishment();

    public JacobsLadderPillarEntity(EntityType<? extends JacobsLadderPillarEntity> type, Level level) {
        super(type, level);
        noPhysics = true;
        setNoGravity(true);
    }

    public JacobsLadderPillarEntity(ServerLevel level, EntityJacobsLadderCircleEntity circle, ServerPlayer owner) {
        this(level, circle, (LivingEntity)owner, false);
    }

    public JacobsLadderPillarEntity(ServerLevel level, EntityJacobsLadderCircleEntity circle, LivingEntity owner) {
        this(level, circle, owner, false);
    }

    public JacobsLadderPillarEntity(ServerLevel level, EntityJacobsLadderCircleEntity circle, ServerPlayer owner, boolean channel) {
        this(level, circle, (LivingEntity)owner, channel);
    }

    private JacobsLadderPillarEntity(ServerLevel level, EntityJacobsLadderCircleEntity circle, LivingEntity owner, boolean channel) {
        this(JujutsuSlopEntities.JACOBS_LADDER_PILLAR.get(), level);
        entityData.set(CHANNEL, channel);
        circleId = circle.getUUID();
        ownerId = owner.getUUID();
        double charge = Mth.clamp(circle.getPersistentData().getDouble("cnt6"), 0D, 5D);
        chargeMultiplier = 1D + charge * .1D;
        float radius = (float)(8D * chargeMultiplier);
        double top = circle.getY() - .05D;
        // Keep the ring at its original position. Extend the SAME cylinder used by
        // rendering, damage, suppression and barrier contact below the locked aim.
        double targetY = circle.getPersistentData().contains("abyss_jacob_target_y")
                ? circle.getPersistentData().getDouble("abyss_jacob_target_y") : top - (14D + radius);
        double height = Math.max(14D + radius, top - targetY + LOWER_EXTENSION);
        height = Math.max(.1D, Math.min(height, top - level.getMinBuildHeight()));
        entityData.set(RADIUS, radius);
        entityData.set(HEIGHT, (float)height);
        setPos(circle.getX(), top, circle.getZ());
    }

    /** A visual-only personal beam. Damage and suppression belong to DomainSureHit. */
    public JacobsLadderPillarEntity(ServerLevel level, LivingEntity target) {
        this(JujutsuSlopEntities.JACOBS_LADDER_PILLAR.get(), level);
        personalTargetId = target.getUUID();
        entityData.set(PERSONAL_TARGET, target.getId());
        updatePersonal(target);
    }
    private void updatePersonal(LivingEntity target) {
        // Normal player: 1.5 block diameter. Scale to larger targets.
        entityData.set(RADIUS, Math.max(.75F, target.getBbWidth() * .60F + .15F));
        entityData.set(HEIGHT, Math.max(12F, target.getBbHeight() + 10F));
        setPos(target.getX(), target.getY() + .02D, target.getZ());
    }
    public boolean personal() { return entityData.get(PERSONAL_TARGET) >= 0; }
    public Entity personalTarget() { return level().getEntity(entityData.get(PERSONAL_TARGET)); }

    @Override protected void defineSynchedData() {
        entityData.define(RADIUS, 8F);
        entityData.define(HEIGHT, 22F);
        entityData.define(AGE, 0);
        entityData.define(CHANNEL, false);
        entityData.define(PERSONAL_TARGET, -1);
    }
    public float radius() { return entityData.get(RADIUS); }
    public float height() { return entityData.get(HEIGHT); }
    public float renderAge(float partialTick) {
        // Let the animation advance smoothly between authoritative samples.
        float time = Math.max(clientAge, entityData.get(AGE)) + partialTick;
        return (channel() || personal()) ? time : Math.min(ACTIVE_TICKS + FADE_TICKS, time);
    }
    public boolean channel() { return entityData.get(CHANNEL); }
    public float visualFade(float time) { return (channel() || personal()) ? 1F : fade(time); }
    public static float descent(float time) { return Mth.clamp(time / DESCENT_TICKS, 0F, 1F); }
    public static float fade(float time) { return 1F - Mth.clamp((time - ACTIVE_TICKS) / FADE_TICKS, 0F, 1F); }

    private boolean validOwner(LivingEntity owner, EntityJacobsLadderCircleEntity circle) {
        if (!owner.isAlive() || owner.isRemoved() || owner.isSpectator() || owner.level() != level()) return false;
        if (channel()) return owner instanceof ServerPlayer player && JacobsTrumpet.ownsCircle(player, circle);
        return owner instanceof ServerPlayer || owner instanceof Mob;
    }

    @Override public void tick() {
        super.tick();
        setDeltaMovement(Vec3.ZERO);
        if (!(level() instanceof ServerLevel server)) {
            clientAge = Math.max(clientAge + 1, entityData.get(AGE));
            return;
        }
        if (personal()) {
            if (!(server.getEntity(personalTargetId) instanceof LivingEntity target) || !AngelDomainSureHit.ownsBeam(target, getUUID())) {
                discard();
                return;
            }
            updatePersonal(target);
            return; // Never run area attacks, thunder, or exterior barrier checks.
        }
        Entity circleEntity = circleId == null ? null : server.getEntity(circleId);
        Entity ownerEntity = ownerId == null ? null : server.getEntity(ownerId);
        if (!(circleEntity instanceof EntityJacobsLadderCircleEntity circle) || !circle.isAlive()
                || !(ownerEntity instanceof LivingEntity owner) || !validOwner(owner, circle)
                || (!channel() && age >= ACTIVE_TICKS + FADE_TICKS)) {
            discard();
            return;
        }
        age++;
        entityData.set(AGE, age);
        // JC plays both sounds on the first 1–5 damaging ticks, depending on charge.
        if (age <= Math.min(1D + (chargeMultiplier - 1D) * 10D, 5D) + 1e-6D) {
            server.playSound(null, getX(), getY(), getZ(), SoundEvents.LIGHTNING_BOLT_THUNDER,
                    SoundSource.NEUTRAL, (float)(2D * chargeMultiplier), 1F);
            server.playSound(null, getX(), getY(), getZ(), SoundEvents.LIGHTNING_BOLT_IMPACT,
                    SoundSource.NEUTRAL, (float)(2D * chargeMultiplier), 1F);
        }
        if (age == DESCENT_TICKS && !playedGroundEffect) {
            playedGroundEffect = true;
            // The light now reaches below terrain; keep the impact particles at the aim point.
            double impactY = circle.getPersistentData().contains("abyss_jacob_target_y")
                    ? circle.getPersistentData().getDouble("abyss_jacob_target_y") : getY() - height();
            server.sendParticles(ParticleTypes.END_ROD, getX(), impactY + .15D, getZ(),
                    18, radius() * .35D, .2D, radius() * .35D, .035D);
        }
        // One cylinder query per active tick, shared by entry detection and damage.
        if (age >= DESCENT_TICKS && (channel() || age <= ACTIVE_TICKS)) {
            double r = radius();
            AABB bounds = new AABB(getX() - r, getY() - height(), getZ() - r,
                    getX() + r, getY(), getZ() + r);
            List<Entity> targets = server.getEntities(circle, bounds, t -> t != owner
                    && !(t instanceof JacobsLadderPillarEntity) && t.isAlive() && !t.isSpectator()
                    && withinCylinder(t.getBoundingBox(), r));
            targets.removeIf(t -> !LogicAttackProcedure.execute(server, circle, t));
            for (Entity target : targets) TechniqueExtinguishment.contact(this, target);
            if ((age - DESCENT_TICKS) % HIT_INTERVAL == 0) pulse(server, circle, targets, owner instanceof Mob);
            barrierContact.tick(server, owner, this);
        }
    }

    /** The restriction is derived from the actual live pillar, not a countdown. */
    public boolean extinguishes(LivingEntity target) {
        if (personal() || isRemoved() || target.level() != level() || !target.isAlive() || target.isSpectator()
                || age < DESCENT_TICKS || (!channel() && age > ACTIVE_TICKS)
                || ownerId == null || ownerId.equals(target.getUUID())
                || !(level() instanceof ServerLevel server)) return false;
        if (!(server.getEntity(circleId) instanceof EntityJacobsLadderCircleEntity circle) || !circle.isAlive()
                || !(server.getEntity(ownerId) instanceof LivingEntity owner) || !validOwner(owner, circle)) return false;
        AABB box = target.getBoundingBox();
        return box.maxY >= getY() - height() && box.minY <= getY() && withinCylinder(box, radius());
    }

    private void pulse(ServerLevel server, EntityJacobsLadderCircleEntity circle, List<Entity> targets, boolean npcCast) {
        double radius = radius();
        CompoundTag data = circle.getPersistentData();
        // JC's normal DamageFix, effectConfirm=4, and target-specific multipliers.
        // Keeping the native circle as direct source preserves its copied Strength and owner tags.
        data.putDouble("skill", 2815D);
        data.putDouble("Damage", (25D + Math.min(age, ACTIVE_TICKS) * .01D) * chargeMultiplier);
        data.putDouble("Range", radius * 2D);
        data.putDouble("effectConfirm", 4D);
        data.putDouble("knockback", .25D);
        data.putBoolean("attack", false);
        data.putBoolean("ignore", true);
        DamageFixProcedure.execute(circle);
        double scaled = data.getDouble("Damage");
        DamageSource source = new DamageSource(server.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE)
                .getHolderOrThrow(CURSE_DAMAGE), circle);
        try {
            for (Entity target : targets) {
                if (target.isRemoved() || !target.isAlive()) continue;
                Vec3 point = target.getBoundingBox().getCenter();
                TechniqueExtinguishment.nativeConfirmation(target, () ->
                        EffectConfirmProcedure.execute(server, point.x, point.y, point.z, circle, target));
                if (target.isRemoved()) continue;
                double amount = scaled * ChangeDamage1Procedure.execute(server, circle, target) * ChangeDamage2Procedure.execute();
                if ((channel() || npcCast) && isIncarnated(target)) amount *= 2D;
                if (!(amount > 0D) || !Double.isFinite(amount)) continue;
                if (target instanceof LivingEntity living) {
                    MahoragaAdaptation.prepareTechniqueGuard(living, "skill2815");
                    float before = living.getHealth();
                    boolean accepted = living.hurt(source, (float)amount);
                    if (accepted || living.getHealth() < before) {
                        MahoragaAdaptation.expose(living, "skill2815");
                        living.knockback(.25D, getX() - living.getX(), getZ() - living.getZ());
                    }
                } else {
                    target.hurt(source, (float)amount);
                }
            }
        } finally {
            data.putBoolean("ignore", false);
        }
    }

    public static boolean isIncarnated(Entity target) {
        if (target instanceof VesselBodyEntity || target.getType().is(INCARNATED)) return true;
        // Also recognize native Yuji/Sukuna vessels, not just the player implementation.
        // Do not interpret a consumed Death Painting on Yuji as a second incarnation.
        return ReturnInsideItemProcedure.execute(target).is(JujutsucraftModItems.SUKUNA_FINGER.get());
    }

    private boolean withinCylinder(AABB box, double radius) {
        double x = Mth.clamp(getX(), box.minX, box.maxX) - getX();
        double z = Mth.clamp(getZ(), box.minZ, box.maxZ) - getZ();
        return x * x + z * z <= radius * radius;
    }

    @Override protected void readAdditionalSaveData(CompoundTag tag) {}
    @Override protected void addAdditionalSaveData(CompoundTag tag) {}
    @Override public boolean shouldBeSaved() { return false; }
    @Override public boolean isPickable() { return false; }
    @Override public boolean isAttackable() { return false; }
    @Override public boolean shouldRenderAtSqrDistance(double distance) { return distance < 192D * 192D; }
    @Override public Packet<ClientGamePacketListener> getAddEntityPacket() { return NetworkHooks.getEntitySpawningPacket(this); }
}
