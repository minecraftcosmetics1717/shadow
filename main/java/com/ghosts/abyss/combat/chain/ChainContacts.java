package com.ghosts.abyss.combat.chain;

import com.ghosts.abyss.combat.CombatImpact;
import com.ghosts.abyss.combat.CombatProfiles;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Minecraft entity contacts from the server's already block-clipped chain pose.
 * A target is considered once per tick, regardless of how many links touch it. */
final class ChainContacts {
    static final double CONTACT_RADIUS = .28D;
    static final double MIN_MOVEMENT = .075D;
    static final int TARGET_COOLDOWN = 12;
    static final double BASE_DAMAGE = 12D, COMBINED_BASE_DAMAGE = 14D;
    static final double KNOCKBACK = 1.45D;
    private static final double SAMPLE_STEP = .14D;
    private static final int MAX_SAMPLES = 128;
    private ChainContacts() {}

    private record Contact(LivingEntity target, Vec3 motion, double order) {}

    static void resolve(ServerPlayer player, Vec3[] previous, Vec3[] current,
                        boolean combined, Map<UUID, Long> nextContact) {
        long now = player.level().getGameTime();
        nextContact.entrySet().removeIf(e -> e.getValue() <= now);
        if (previous == null || previous.length != current.length || current.length < 2) return;
        // Do not sweep the whole intervening world if a player teleports between updates.
        if (previous[0].distanceToSqr(current[0]) > 9D) return;
        double largest = 0D;
        AABB bounds = new AABB(current[0], current[0]);
        for (int i=0;i<current.length;i++) {
            largest=Math.max(largest, previous[i].distanceTo(current[i]));
            bounds=bounds.minmax(new AABB(previous[i], current[i]));
        }
        if (largest < MIN_MOVEMENT) return;
        List<LivingEntity> targets=player.level().getEntitiesOfClass(LivingEntity.class,
                bounds.inflate(CONTACT_RADIUS), target -> target != player && target.isAlive()
                        && !target.isSpectator() && target.isPickable()
                        && (!(target instanceof Player other) || player.canHarmPlayer(other))
                        && !nextContact.containsKey(target.getUUID()));
        if (targets.isEmpty()) return;
        int samples=Math.min(MAX_SAMPLES, Math.max(1,(int)Math.ceil(largest/SAMPLE_STEP)));
        Map<UUID,Contact> contacts=new HashMap<>();
        for (int sample=1;sample<=samples;sample++) {
            double fraction=sample/(double)samples;
            // Re-clip interpolated poses: a moving link cannot sweep through a wall.
            Vec3 a=previous[0].lerp(current[0],fraction);
            if (!clear(player, player.getEyePosition(), a)) continue;
            for (int i=0;i<current.length-1;i++) {
                Vec3 rawEnd=previous[i+1].lerp(current[i+1],fraction);
                Vec3 direction=rawEnd.subtract(a);
                double fullLength=direction.length();
                if (fullLength<1E-6D) continue;
                var obstruction=player.level().clip(new ClipContext(a,rawEnd,
                        ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,player));
                boolean blocked=obstruction.getType()!=HitResult.Type.MISS;
                Vec3 b=blocked?obstruction.getLocation():rawEnd;
                double length=a.distanceTo(b);
                if (length>1E-6D) {
                    Vec3 firstMotion=current[i].subtract(previous[i]);
                    Vec3 lastMotion=current[i+1].subtract(previous[i+1]);
                    for (LivingEntity target:targets) {
                        if (contacts.containsKey(target.getUUID())) continue;
                        AABB actual=target.getBoundingBox();
                        AABB box=actual.inflate(CONTACT_RADIUS);
                        Vec3 contact=box.contains(a)?a:box.clip(a,b).orElse(null);
                        if (contact==null) continue;
                        Vec3 nearest=new Vec3(clamp(contact.x,actual.minX,actual.maxX),
                                clamp(contact.y,actual.minY,actual.maxY),clamp(contact.z,actual.minZ,actual.maxZ));
                        if (!clear(player,contact,nearest)) continue;
                        double along=clamp(contact.subtract(a).dot(direction)/(fullLength*fullLength),0D,1D);
                        Vec3 motion=firstMotion.lerp(lastMotion,along);
                        if (motion.lengthSqr()<MIN_MOVEMENT*MIN_MOVEMENT) {
                            // A link may rotate around the contact point: still accept a moving link,
                            // but never a completely stationary one.
                            motion = firstMotion.lengthSqr() > lastMotion.lengthSqr() ? firstMotion : lastMotion;
                            if (motion.lengthSqr()<MIN_MOVEMENT*MIN_MOVEMENT) continue;
                        }
                        contacts.put(target.getUUID(),new Contact(target,motion,sample*(double)current.length+i+along));
                    }
                }
                if (blocked) break;
                a=b;
            }
        }
        List<Contact> ordered=new ArrayList<>(contacts.values());
        ordered.sort(Comparator.comparingDouble(Contact::order));
        for (Contact contact:ordered) {
            // A successful parry cancels the entire deployed chain immediately.
            if (!ChainController.active(player)||!CombatProfiles.eligible(player)) break;
            LivingEntity target=contact.target();
            if (!target.isAlive()||target.isRemoved()) continue;
            Vec3 direction=contact.motion().normalize();
            boolean hit = CombatImpact.resolveChainHit(player,target,combined,
                    combined?COMBINED_BASE_DAMAGE:BASE_DAMAGE,direction,KNOCKBACK);
            nextContact.put(target.getUUID(),now+(hit?TARGET_COOLDOWN:2));
        }
    }
    private static boolean clear(ServerPlayer player, Vec3 a, Vec3 b) {
        return a.distanceToSqr(b)<1E-8D || player.level().clip(new ClipContext(a,b,
                ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,player)).getType()==HitResult.Type.MISS;
    }
    private static double clamp(double v,double min,double max) {return Math.max(min,Math.min(max,v));}
}
