package com.ghosts.abyss.entity;

import com.ghosts.abyss.blood.AbyssPiercingBlood;
import com.ghosts.abyss.init.JujutsuSlopEntities;
import net.mcreator.jujutsucraft.network.JujutsucraftModVariables;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.network.NetworkHooks;
import java.util.UUID;

public class PiercingBloodEntity extends Entity {
    private static final EntityDataAccessor<Integer> OWNER_ID = SynchedEntityData.defineId(PiercingBloodEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> BEAM_LENGTH = SynchedEntityData.defineId(PiercingBloodEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Boolean> WATER_VARIANT = SynchedEntityData.defineId(PiercingBloodEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> FIXED = SynchedEntityData.defineId(PiercingBloodEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Float> DX = SynchedEntityData.defineId(PiercingBloodEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> DY = SynchedEntityData.defineId(PiercingBloodEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> DZ = SynchedEntityData.defineId(PiercingBloodEntity.class, EntityDataSerializers.FLOAT);
    private UUID ownerUUID;
    // A native NPC cast owns damage and timing. This entity is only its visual.
    // The existing FIXED sync fields render it on clients without a player owner.
    private boolean npcVisual;
    private long npcVisualUntil;
    public PiercingBloodEntity(EntityType<? extends PiercingBloodEntity> type, Level level) { super(type,level); noPhysics=true; }
    public PiercingBloodEntity(Level level, ServerPlayer owner) { this(JujutsuSlopEntities.PIERCING_BLOOD.get(),level); setOwner(owner); followOwner(owner); }
    public PiercingBloodEntity(Level level, Mob owner) {
        this(JujutsuSlopEntities.PIERCING_BLOOD.get(), level);
        npcVisual = true;
        ownerUUID = owner.getUUID();
        entityData.set(OWNER_ID, owner.getId());
        entityData.set(WATER_VARIANT, false);
        entityData.set(FIXED, true);
        entityData.set(BEAM_LENGTH, 0F);
        npcVisualUntil = level.getGameTime() + 4L;
    }
    @Override protected void defineSynchedData() {
        entityData.define(OWNER_ID,-1); entityData.define(BEAM_LENGTH,48F); entityData.define(WATER_VARIANT,false);
        entityData.define(FIXED,false); entityData.define(DX,0F); entityData.define(DY,0F); entityData.define(DZ,1F);
    }
    public void setBeamLength(float length) { entityData.set(BEAM_LENGTH,Math.max(0F,Math.min(48F,length))); }
    public float getBeamLength() { return entityData.get(BEAM_LENGTH); }
    public void setOwner(Player p) {
        ownerUUID=p.getUUID(); entityData.set(OWNER_ID,p.getId());
        entityData.set(WATER_VARIANT,p.getCapability(JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY).map(v -> (v.SecondTechnique?v.PlayerCurseTechnique2:v.PlayerCurseTechnique)==6D).orElse(false));
    }
    public boolean isWaterVariant() { return entityData.get(WATER_VARIANT); }
    public Player getOwnerPlayer() { Entity e=level().getEntity(entityData.get(OWNER_ID)); return e instanceof Player p?p:null; }
    public boolean belongsTo(Player p) { return p.getUUID().equals(ownerUUID); }
    public boolean isNpcVisualFor(Mob mob) {
        return npcVisual && !isRemoved() && level() == mob.level()
                && mob.getUUID().equals(ownerUUID) && mob.getId() == entityData.get(OWNER_ID);
    }
    public boolean isFixed() { return entityData.get(FIXED); }
    public Vec3 fixedDirection() { return new Vec3(entityData.get(DX),entityData.get(DY),entityData.get(DZ)).normalize(); }
    public void lock(Vec3 origin,Vec3 direction) {
        direction=direction.normalize(); setPos(origin.x,origin.y,origin.z); setDeltaMovement(Vec3.ZERO);
        entityData.set(DX,(float)direction.x); entityData.set(DY,(float)direction.y); entityData.set(DZ,(float)direction.z); entityData.set(FIXED,true);
    }
    /** Native JC extends its endpoint each tick; show the same path, without changing player range. */
    public void refreshNpcVisual(Vec3 origin, Vec3 end) {
        if (!npcVisual || level().isClientSide) return;
        Vec3 delta = end.subtract(origin);
        double length = delta.length();
        if (!Double.isFinite(length) || length < 1E-6) {
            entityData.set(BEAM_LENGTH, 0F);
            return;
        }
        lock(origin, delta.scale(1D / length));
        entityData.set(BEAM_LENGTH, (float)Math.min(128D, length));
        npcVisualUntil = level().getGameTime() + 4L;
    }
    public void followOwner(Player p) {
        if (isFixed()) return;
        Vec3 eye=p.getEyePosition(); setPos(eye.x,eye.y-.28,eye.z); setYRot(p.getYRot()); setXRot(p.getXRot());
    }
    @Override public void tick() {
        super.tick(); if (level().isClientSide) return;
        if (npcVisual) {
            Entity e = level().getEntity(entityData.get(OWNER_ID));
            if (!(e instanceof Mob mob) || !mob.isAlive() || !isNpcVisualFor(mob)
                    || mob.getPersistentData().getDouble("skill") != AbyssPiercingBlood.BLOOD_SKILL
                    || level().getGameTime() >= npcVisualUntil) discard();
            return;
        }
        Player p=getOwnerPlayer(); if (p==null || !p.isAlive() || !AbyssPiercingBlood.isReady(p)) { discard(); return; }
        followOwner(p);
    }
    @Override protected void readAdditionalSaveData(CompoundTag n) { if(n.hasUUID("Owner")) ownerUUID=n.getUUID("Owner"); }
    @Override protected void addAdditionalSaveData(CompoundTag n) { if(ownerUUID!=null)n.putUUID("Owner",ownerUUID); }
    @Override public Packet<ClientGamePacketListener> getAddEntityPacket() { return NetworkHooks.getEntitySpawningPacket(this); }
    @Override public boolean shouldBeSaved() { return false; }
    @Override public boolean shouldRenderAtSqrDistance(double d) { return d<256D*256D; }
    @Override public boolean isPickable() { return false; }
    @Override public boolean isAttackable() { return false; }
}
