package com.ghosts.abyss.blood;

import com.ghosts.abyss.ModItems;
import com.ghosts.abyss.entity.ThrownBloodBagEntity;
import net.mcreator.jujutsucraft.entity.BloodBallEntity;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import java.util.Comparator;

public final class BloodReserveManager {
    public static final String BAG_ID = "abyss_active_blood_bag";
    private BloodReserveManager() {}
    public static BloodBallEntity ball(ServerPlayer p) {
        double owner = p.getPersistentData().getDouble("NameRanged");
        if (owner == 0D) return null;
        return p.serverLevel().getEntitiesOfClass(BloodBallEntity.class, p.getBoundingBox().inflate(25), b -> b.isAlive()
            && !b.getPersistentData().getBoolean("despawn") && !b.getPersistentData().getBoolean("explode")
            && b.getPersistentData().getDouble("NameRanged_ranged") == owner
            && p.getStringUUID().equals(b.getPersistentData().getString("OWNER_UUID")))
            .stream().min(Comparator.comparingDouble(p::distanceToSqr)).orElse(null);
    }
    public static ThrownBloodBagEntity bag(ServerPlayer p) {
        var d = p.getPersistentData();
        if (!d.hasUUID(BAG_ID)) return null;
        var e = p.serverLevel().getEntity(d.getUUID(BAG_ID));
        return e instanceof ThrownBloodBagEntity b && b.isAlive() && b.isFloating() && b.belongsTo(p) && b.distanceToSqr(p) <= 25*25 ? b : null;
    }
    public static boolean available(ServerPlayer p) { return bag(p) != null || ball(p) != null; }
    public static void consumeBall(BloodBallEntity b) { b.getPersistentData().putBoolean("despawn", true); b.discard(); }
    public static boolean hasInventoryBag(ServerPlayer p) {
        for (int i=0;i<p.getInventory().getContainerSize();i++) {
            if (p.getInventory().getItem(i).is(ModItems.BLOOD_BAG.get())) return true;
        }
        return false;
    }
    public static boolean consumeForOtherSkill(ServerPlayer p) {
        var b = ball(p);
        if (b != null) { consumeBall(b); return true; }
        // Other skills use inventory blood; a thrown bag is reserved for a quick blast.
        for (int i=0;i<p.getInventory().getContainerSize();i++) {
            ItemStack stack = p.getInventory().getItem(i);
            if (stack.is(ModItems.BLOOD_BAG.get())) {
                if (!p.isCreative()) stack.shrink(1);
                p.getInventory().setChanged();
                return true;
            }
        }
        return false;
    }
}
