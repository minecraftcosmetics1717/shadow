package com.ghosts.abyss.entity;

import com.ghosts.abyss.ModItems;
import com.ghosts.abyss.blood.BloodReserveManager;
import com.ghosts.abyss.init.JujutsuSlopEntities;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.projectile.ItemSupplier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.network.NetworkHooks;
import java.util.UUID;

/** One short, heavy toss followed by a three-second floating reserve. */
public final class ThrownBloodBagEntity extends Entity implements ItemSupplier {
    private UUID owner;
    private int flightTicks, floatingTicks;
    private boolean floating, recoverable = true;
    public ThrownBloodBagEntity(EntityType<? extends ThrownBloodBagEntity> type, Level level) { super(type, level); }
    public ThrownBloodBagEntity(ServerPlayer p) {
        this(JujutsuSlopEntities.THROWN_BLOOD_BAG.get(), p.level());
        owner = p.getUUID(); recoverable = !p.isCreative();
        Vec3 look = p.getLookAngle();
        Vec3 flat = new Vec3(look.x, 0, look.z).normalize();
        setPos(p.getX() + flat.x*.45, p.getEyeY()-.25, p.getZ()+flat.z*.45);
        setDeltaMovement(flat.scale(.18).add(0,.36,0));
    }
    public boolean isFloating() { return floating; }
    public boolean belongsTo(ServerPlayer p) { return p.getUUID().equals(owner); }
    @Override protected void defineSynchedData() {}
    @Override public ItemStack getItem() { return new ItemStack(ModItems.BLOOD_BAG.get()); }
    @Override public void tick() {
        super.tick();
        if (level().isClientSide) return;
        if (!floating) {
            move(MoverType.SELF, getDeltaMovement());
            setDeltaMovement(getDeltaMovement().multiply(.75,.80,.75).add(0,-.07,0));
            if (++flightTicks >= 5 || horizontalCollision || verticalCollision) {
                floating = true; setDeltaMovement(Vec3.ZERO); setNoGravity(true);
            }
        } else if (++floatingTicks >= 60) {
            if (recoverable) spawnAtLocation(getItem());
            discard();
        }
    }
    @Override protected void readAdditionalSaveData(CompoundTag n) {
        if (n.hasUUID("Owner")) owner=n.getUUID("Owner");
        flightTicks=n.getInt("Flight"); floatingTicks=n.getInt("FloatTicks"); floating=n.getBoolean("Floating"); recoverable=n.getBoolean("Recoverable");
    }
    @Override protected void addAdditionalSaveData(CompoundTag n) {
        if (owner!=null) n.putUUID("Owner",owner);
        n.putInt("Flight",flightTicks); n.putInt("FloatTicks",floatingTicks); n.putBoolean("Floating",floating); n.putBoolean("Recoverable",recoverable);
    }
    @Override public Packet<ClientGamePacketListener> getAddEntityPacket() { return NetworkHooks.getEntitySpawningPacket(this); }
}
