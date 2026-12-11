package com.ghosts.abyss.angel;

import com.ghosts.abyss.domain.arena.DomainArenaService;
import com.ghosts.abyss.domain.arena.DomainOverworldShell;
import com.ghosts.abyss.domain.clash.DomainClashController;
import com.ghosts.abyss.domain.core.AbyssDomainCast;
import com.ghosts.abyss.domain.core.DomainCooldown;
import com.ghosts.abyss.domain.core.DomainDimension;
import com.ghosts.abyss.domain.core.DomainInstance;
import com.ghosts.abyss.domain.core.DomainInstanceManager;
import com.ghosts.abyss.domain.core.DomainLifecycle;
import com.ghosts.abyss.domain.open.OpenDomainLifecycle;
import com.ghosts.abyss.technique.TechniqueCooldownManager;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.TickTask;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Per-pillar exterior barrier contact. No changes to sure-hits or ordinary terrain. */
public final class DomainExtinguishment {
    public static final int CONTACT_TICKS = 20;
    private static final int SHELL_RADIUS = AbyssDomainCast.OVERWORLD_RADIUS;
    private static final ResourceLocation BARRIER = new ResourceLocation("jujutsucraft", "jujutsu_barrier");
    private record Contact(BlockPos block, int ticks) {}
    private final Map<DomainInstance, Contact> contacts = new HashMap<>();
    private final Set<DomainInstance> queued = new HashSet<>();

    public void tick(ServerLevel level, ServerPlayer owner, JacobsLadderPillarEntity pillar) {
        if (level.dimension().equals(DomainDimension.ID)) {
            contacts.clear();
            return;
        }
        Set<DomainInstance> touching = new HashSet<>();
        queued.removeIf(inst -> DomainInstanceManager.getBySlot(inst.slot) != inst);
        for (int slot = 0; slot < DomainDimension.MAX_SLOTS; slot++) {
            DomainInstance inst = DomainInstanceManager.getBySlot(slot);
            if (inst == null || queued.contains(inst) || !inst.returnDim.equals(level.dimension())
                    || inst.participants.contains(owner.getUUID()) || owner.getUUID().equals(inst.ownerId)
                    || OpenDomainLifecycle.isActive(inst.ownerId)) continue;
            BlockPos center = BlockPos.containing(inst.overworldCenter);
            Vec3 centerPoint = Vec3.atCenterOf(center);
            // A caster inside the exterior shell cannot extinguish it from within.
            if (owner.position().distanceToSqr(centerPoint) <= (SHELL_RADIUS + .5D) * (SHELL_RADIUS + .5D)) continue;
            double dx = pillar.getX() - centerPoint.x, dz = pillar.getZ() - centerPoint.z;
            double reach = SHELL_RADIUS + pillar.radius() + 2D;
            if (dx * dx + dz * dz > reach * reach
                    || pillar.getY() < centerPoint.y - SHELL_RADIUS - 2D
                    || pillar.getY() - pillar.height() > centerPoint.y + SHELL_RADIUS + 2D
                    || !DomainOverworldShell.isActive(level, inst.overworldCenter, SHELL_RADIUS)) continue;
            Contact old = contacts.get(inst);
            BlockPos hit = old != null && isContact(level, pillar, old.block())
                    ? old.block() : findContact(level, pillar, center);
            if (hit == null) continue;
            touching.add(inst);
            int ticks = old == null ? 1 : old.ticks() + 1;
            contacts.put(inst, new Contact(hit, ticks));
            if (ticks >= CONTACT_TICKS) {
                queued.add(inst);
                // Do not evacuate dimensions while iterating the pillar's target list.
                var server = level.getServer();
                server.tell(new TickTask(server.getTickCount() + 1, () -> collapse(level, inst)));
            }
        }
        contacts.keySet().retainAll(touching);
    }

    /** Look only at integer positions belonging to the actual outer sphere.
     * A cached contact costs one loaded-block lookup per tick. Never load chunks here. */
    private static BlockPos findContact(ServerLevel level, JacobsLadderPillarEntity pillar, BlockPos center) {
        double radius = pillar.radius();
        double minSq = (SHELL_RADIUS - .5D) * (SHELL_RADIUS - .5D);
        double maxSq = (SHELL_RADIUS + .5D) * (SHELL_RADIUS + .5D);
        int minX = Math.max(-SHELL_RADIUS-1, Mth.floor(pillar.getX()-radius)-center.getX());
        int maxX = Math.min(SHELL_RADIUS+1, Mth.floor(pillar.getX()+radius)-center.getX());
        int minZ = Math.max(-SHELL_RADIUS-1, Mth.floor(pillar.getZ()-radius)-center.getZ());
        int maxZ = Math.min(SHELL_RADIUS+1, Mth.floor(pillar.getZ()+radius)-center.getZ());
        int minY = Math.max(-SHELL_RADIUS-1, Math.max(level.getMinBuildHeight(), Mth.floor(pillar.getY()-pillar.height()))-center.getY());
        int maxY = Math.min(SHELL_RADIUS+1, Math.min(level.getMaxBuildHeight()-1, Mth.floor(pillar.getY()))-center.getY());
        for (int x = minX; x <= maxX; x++) for (int z = minZ; z <= maxZ; z++) {
            double horizontal = x*x + z*z;
            if (horizontal > maxSq) continue;
            int outer = (int)Math.floor(Math.sqrt(maxSq-horizontal));
            int inner = (int)Math.ceil(Math.sqrt(Math.max(0D, minSq-horizontal)));
            for (int y = Math.max(minY, -outer); y <= Math.min(maxY, outer); y++) {
                if (Math.abs(y) < inner) continue;
                BlockPos pos = center.offset(x, y, z);
                if (isContact(level, pillar, pos)) return pos;
            }
        }
        return null;
    }

    private static boolean isContact(ServerLevel level, JacobsLadderPillarEntity pillar, BlockPos pos) {
        if (pos.getY()+1D < pillar.getY()-pillar.height() || pos.getY() > pillar.getY()) return false;
        double x = Mth.clamp(pillar.getX(), pos.getX(), pos.getX()+1D)-pillar.getX();
        double z = Mth.clamp(pillar.getZ(), pos.getZ(), pos.getZ()+1D)-pillar.getZ();
        if (x*x+z*z > pillar.radius()*pillar.radius() || !level.hasChunkAt(pos)) return false;
        return BARRIER.equals(ForgeRegistries.BLOCKS.getKey(level.getBlockState(pos).getBlock()));
    }

    private static void collapse(ServerLevel level, DomainInstance inst) {
        if (DomainInstanceManager.getBySlot(inst.slot) != inst
                || DomainInstanceManager.getByOwner(inst.ownerId) != inst
                || OpenDomainLifecycle.isActive(inst.ownerId)
                || !DomainOverworldShell.isActive(level, inst.overworldCenter, SHELL_RADIUS)) return;
        ServerLevel arena = level.getServer().getLevel(DomainDimension.ID);
        Set<UUID> casters = new HashSet<>();
        casters.add(inst.ownerId);
        for (var participant : inst.participants.all()) casters.add(participant.entityId);
        // End every caster's expansion before evacuation, so a clash cannot transfer
        // ownership and keep the destroyed exterior barrier alive.
        for (UUID id : casters) {
            LivingEntity caster = DomainArenaService.findLivingIn(arena, id);
            if (caster == null) caster = DomainArenaService.findLivingIn(level, id);
            if (caster == null || !caster.isAlive()) continue;
            DomainLifecycle.clearCastState(caster);
            caster.getPersistentData().putBoolean("abyss_domain_clash_active", false);
            TechniqueCooldownManager.startPostDomainCooldown(caster);
            DomainCooldown.apply(caster);
        }
        DomainClashController.reset(inst.slot);
        // The existing forced end path evacuates everyone, restores the shell snapshot,
        // and retains the arena if teleportation needs a safe retry.
        DomainLifecycle.endByOwnerId(inst.ownerId);
    }
}
