package com.ghosts.abyss.entity;

import com.ghosts.abyss.vessel.VesselCombatAI;
import com.ghosts.abyss.vessel.VesselShrineAI;
import com.ghosts.abyss.vessel.VesselDefenseAI;
import com.ghosts.abyss.vessel.VesselRush;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.RandomStrollGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.level.Level;
import net.minecraftforge.network.NetworkHooks;

import java.util.Optional;
import java.util.UUID;

/** The player's temporary body while Sukuna is controlling it. */
public final class VesselBodyEntity extends Monster {
    private static final EntityDataAccessor<Optional<UUID>> OWNER =
            SynchedEntityData.defineId(VesselBodyEntity.class, EntityDataSerializers.OPTIONAL_UUID);

    private static final EntityDataAccessor<Integer> POSSESSION_SKILL =
            SynchedEntityData.defineId(VesselBodyEntity.class, EntityDataSerializers.INT);

    private final VesselCombatAI combatAI = new VesselCombatAI(this);

    public VesselBodyEntity(EntityType<? extends VesselBodyEntity> type, Level level) {
        super(type, level);
        setPersistenceRequired();
        xpReward = 0;
        setMaxUpStep(0.6F);
    }

    @Override protected void defineSynchedData() {
        super.defineSynchedData();
        entityData.define(OWNER, Optional.empty());
        entityData.define(POSSESSION_SKILL, 105);
    }

    public void setVesselOwner(UUID owner) {
        entityData.set(OWNER, Optional.of(owner));
        // VesselPossession assigns the owner before changing the player's game mode.
        // Snapshot the combat stats at that point, not from the spectator later.
        if (level() instanceof ServerLevel serverLevel) {
            ServerPlayer player = serverLevel.getServer().getPlayerList().getPlayer(owner);
            if (player != null) VesselCombatAI.inheritCombatStats(this, player);
        }
    }

    public Optional<UUID> vesselOwner() { return entityData.get(OWNER); }

    public int possessionSkill() { return entityData.get(POSSESSION_SKILL); }
    public void setPossessionSkill(int skill) { entityData.set(POSSESSION_SKILL, skill); }

    // changeDimension/restoreFrom copies NBT, not arbitrary SynchedEntityData.
    // Do not call setVesselOwner here: that would reinitialize combat stats.
    @Override public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        vesselOwner().ifPresent(id -> tag.putUUID("AbyssVesselOwner", id));
        tag.putInt("AbyssVesselSkill", possessionSkill());
    }

    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.hasUUID("AbyssVesselOwner")) {
            entityData.set(OWNER, Optional.of(tag.getUUID("AbyssVesselOwner")));
        }
        if (tag.contains("AbyssVesselSkill")) setPossessionSkill(tag.getInt("AbyssVesselSkill"));
    }

    @Override public void tick() {
        boolean scripted = !level().isClientSide() && VesselRush.active(this);
        if (!level().isClientSide() && !scripted) {
            VesselDefenseAI.tickBeforeEffects(this);
            VesselShrineAI.tickHealing(this);
        }
        // Suppress vanilla goals only for the duration of this tick. Never persist NoAI
        // on the body as part of a temporary cinematic/session.
        if (scripted) {
            boolean previousNoAi = isNoAi();
            setNoAi(true);
            try { super.tick(); }
            finally { setNoAi(previousNoAi); }
        } else super.tick();
        if (!level().isClientSide() && isAlive()) {
            if (VesselRush.active(this)) VesselRush.tick(this);
            else if (!scripted) VesselShrineAI.syncCooldown(this);
        }
    }

    @Override public void aiStep() {
        super.aiStep();
        if (!level().isClientSide() && isAlive() && !VesselRush.active(this)) combatAI.tick();
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 20.0D)
                .add(Attributes.MOVEMENT_SPEED, 0.28D)
                .add(Attributes.FOLLOW_RANGE, 24.0D)
                .add(Attributes.ATTACK_DAMAGE, 1.0D)
                .add(Attributes.ARMOR, 0.0D)
                .add(Attributes.ARMOR_TOUGHNESS, 0.0D)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.0D)
                .add(Attributes.ATTACK_KNOCKBACK, 0.0D);
    }

    @Override protected void registerGoals() {
        super.registerGoals();
        goalSelector.addGoal(1, VesselCombatAI.pursuit(this));
        goalSelector.addGoal(6, new RandomStrollGoal(this, 1.0D));
        goalSelector.addGoal(7, new RandomLookAroundGoal(this));
        goalSelector.addGoal(8, new FloatGoal(this));
    }

    // Never independently drop the vessel's inventory or gear.
    @Override protected boolean shouldDropLoot() { return false; }
    @Override public boolean removeWhenFarAway(double distance) { return false; }
    // Possession must not end just because the world is set to Peaceful.
    @Override protected boolean shouldDespawnInPeaceful() { return false; }

    @Override public Packet<ClientGamePacketListener> getAddEntityPacket() {
        return NetworkHooks.getEntitySpawningPacket(this);
    }
}
