package com.ghosts.abyss.domain.surehit;

import com.ghosts.abyss.angel.JacobsLadderPillarEntity;
import com.ghosts.abyss.angel.TechniqueExtinguishment;
import com.ghosts.abyss.domain.core.DomainDimension;
import com.ghosts.abyss.domain.core.DomainInstance;
import com.ghosts.abyss.domain.core.DomainInstanceManager;
import com.ghosts.abyss.tenshadows.MahoragaAdaptation;
import com.ghosts.abyss.yuta.YutaTechniqueRegistry;
import net.minecraft.server.level.ServerPlayer;
import net.mcreator.jujutsucraft.init.JujutsucraftModMobEffects;
import net.mcreator.jujutsucraft.procedures.LogicAttackDomainProcedure;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.living.MobEffectEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;

/** One query per uncontested Angel arena, one visual-only pillar per eligible target. */
@Mod.EventBusSubscriber(modid = "abyss", bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class AngelDomainSureHit {
    public static final int DOMAIN = 28;
    public static final int HIT_INTERVAL = 20;
    // Same base per hit as a fully charged overworld Ladder (not the same DPS).
    public static final double BASE_DAMAGE = JacobsLadderPillarEntity.FULL_CHARGE_BASE_DAMAGE;
    public static final double SPEED_REDUCTION = .40D;
    private static final UUID SLOW_ID = UUID.fromString("ba5b927c-7642-4a19-aa8d-f2e273ba5745");
    private static final ResourceKey<DamageType> CURSE = ResourceKey.create(Registries.DAMAGE_TYPE,
            new ResourceLocation("jujutsucraft", "damage_curse"));
    private static final TagKey<EntityType<?>> RANGED = TagKey.create(Registries.ENTITY_TYPE, new ResourceLocation("forge", "ranged_ammo"));
    private static final Map<LivingEntity, Exposure> EXPOSURES = new WeakHashMap<>();
    // Scope to the synchronous damage call, not to the arena or the target's
    // whole exposure. Unrelated hits (even inside this domain) may still stun.
    private static final ThreadLocal<LivingEntity> SURE_HIT_DAMAGE_TARGET = new ThreadLocal<>();
    private static final class Exposure {
        final DomainInstance arena;
        final UUID owner;
        long seen, nextHit;
        UUID beam;
        Exposure(DomainInstance arena, long now) {
            this.arena = arena;
            this.owner = arena.ownerId;
            this.seen = now;
            this.nextHit = now + HIT_INTERVAL;
        }
    }
    private AngelDomainSureHit() {}

    public static boolean selected(DomainInstance inst, LivingEntity owner) {
        if (inst.skillDomain == DOMAIN) return true;
        if (inst.skillDomain != 5D || !(owner instanceof ServerPlayer p) || !YutaTechniqueRegistry.hasYutaCT(p)) return false;
        var entries = YutaTechniqueRegistry.getList(p);
        int index = YutaTechniqueRegistry.getDomainIdx(p);
        return index >= 0 && index < entries.size() && entries.getCompound(index).getDouble("skill") == 2815D;
    }
    private static boolean inArena(LivingEntity target, DomainInstance inst) {
        return target.position().distanceToSqr(Vec3.atCenterOf(inst.arenaCenter)) <=
                (double)DomainDimension.INNER_RADIUS * DomainDimension.INNER_RADIUS;
    }
    private static boolean defended(LivingEntity target, DomainInstance inst) {
        return target.hasEffect(JujutsucraftModMobEffects.SIMPLE_DOMAIN.get())
                || target.getPersistentData().getBoolean("hwb_active")
                || target.hasEffect(JujutsucraftModMobEffects.DOMAIN_EXPANSION.get())
                || MahoragaAdaptation.domainAdapted(target, (int)inst.skillDomain);
    }
    /** Fast live test for activation gates. The dispatcher renews this every tick. */
    public static boolean active(LivingEntity target) {
        if (!(target.level() instanceof ServerLevel level) || !level.dimension().equals(DomainDimension.ID)
                || !target.isAlive() || target.isSpectator()) return false;
        Exposure e = EXPOSURES.get(target);
        if (e == null || level.getGameTime() - e.seen > 1L
                || DomainInstanceManager.getBySlot(e.arena.slot) != e.arena
                || !e.owner.equals(e.arena.ownerId)
                || e.arena.participants.size() > 1 || !inArena(target, e.arena) || defended(target, e.arena)) return false;
        return level.getEntity(e.owner) instanceof LivingEntity owner && owner.isAlive()
                && selected(e.arena, owner)
                && owner.hasEffect(JujutsucraftModMobEffects.DOMAIN_EXPANSION.get())
                && !owner.getPersistentData().getBoolean("Failed")
                && !owner.getPersistentData().getBoolean("Cover")
                && !owner.getPersistentData().getBoolean("DomainDefeated");
    }
    public static boolean ownsBeam(LivingEntity target, UUID id) {
        Exposure e = EXPOSURES.get(target);
        return e != null && id.equals(e.beam) && active(target);
    }
    public static void tick(ServerLevel level, DomainInstance inst, LivingEntity owner) {
        if (!selected(inst, owner) || inst.participants.size() > 1) return;
        long now = level.getGameTime();
        AABB bounds = new AABB(inst.arenaCenter).inflate(DomainDimension.INNER_RADIUS + 1);
        for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, bounds,
                t -> t.isAlive() && t != owner && !t.isSpectator() && !t.getType().is(RANGED)
                        && !t.getPersistentData().getBoolean("abyss_domain_decoration"))) {
            if (!target.isAlive() || target.isRemoved() || !inArena(target, inst) || defended(target, inst) || !LogicAttackDomainProcedure.execute(level, owner, target)) continue;
            // Native domain eligibility may advance adaptation on this very tick.
            if (MahoragaAdaptation.domainAdapted(target, (int)inst.skillDomain)) continue;
            boolean previouslyBlocked = TechniqueExtinguishment.blocked(target);
            Exposure e = EXPOSURES.get(target);
            if (e == null || e.arena != inst || !e.owner.equals(owner.getUUID()) || now - e.seen > 1L) {
                e = new Exposure(inst, now);
                EXPOSURES.put(target, e);
            }
            e.seen = now;
            if (e.beam == null || !(level.getEntity(e.beam) instanceof JacobsLadderPillarEntity beam) || beam.isRemoved()) {
                JacobsLadderPillarEntity personal = new JacobsLadderPillarEntity(level, target);
                if (level.addFreshEntity(personal)) e.beam = personal.getUUID();
            }
            if (!previouslyBlocked) TechniqueExtinguishment.domainContact(target, false);
            slow(target, true);
            if (now >= e.nextHit) {
                e.nextHit = now + HIT_INTERVAL;
                damage(level, inst, owner, target);
            }
        }
    }
    /** Dispatcher runs at server tick END. Remove sources not renewed this tick, including a newly started clash. */
    public static void finishTick(ServerLevel level) {
        long now = level.getGameTime();
        var it = EXPOSURES.entrySet().iterator();
        while (it.hasNext()) {
            var entry = it.next();
            LivingEntity target = entry.getKey();
            Exposure e = entry.getValue();
            if (target != null && target.level() == level && e.seen == now && active(target)) continue;
            if (target != null) slow(target, false);
            if (e.beam != null && level.getEntity(e.beam) instanceof JacobsLadderPillarEntity beam) beam.discard();
            it.remove();
        }
    }
    private static void damage(ServerLevel level, DomainInstance inst, LivingEntity owner, LivingEntity target) {
        // Match JC's grade/Strength/Weakness/Zone scaling without writing to the caster's active attack NBT.
        var attack = owner.getAttribute(Attributes.ATTACK_DAMAGE);
        double strength = attack == null ? 0D : attack.getValue() * .333D;
        var buff = owner.getEffect(MobEffects.DAMAGE_BOOST);
        if (buff != null) strength += 1D + buff.getAmplifier();
        var weak = owner.getEffect(MobEffects.WEAKNESS);
        if (weak != null) strength -= 1D + weak.getAmplifier();
        double amount = BASE_DAMAGE * Math.max(0D, 1D + strength * .333D);
        var zone = owner.getEffect(JujutsucraftModMobEffects.ZONE.get());
        if (zone != null) amount *= 1.2D + zone.getAmplifier() * .1D;
        // Preserve Ladder's native target multipliers without changing the owner's selected skill.
        var d = target.getPersistentData();
        if (!d.getBoolean("CursedSpirit") && !d.getBoolean("CurseUser")) {
            if (d.getBoolean("JujutsuSorcerer")) amount *= .5D;
            if (target instanceof net.mcreator.jujutsucraft.entity.KurusuHanaEntity
                    || target.getCapability(net.mcreator.jujutsucraft.network.JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY)
                    .map(v -> v.PlayerCurseTechnique == 28D || v.PlayerCurseTechnique2 == 28D).orElse(false)) amount *= .1D;
        }
        if (JacobsLadderPillarEntity.isIncarnated(target)) amount *= 2D;
        if (!(amount > 0D) || !Double.isFinite(amount)) return;
        MahoragaAdaptation.prepareTechniqueGuard(target, "domain" + (int)inst.skillDomain);
        LivingEntity previous = SURE_HIT_DAMAGE_TARGET.get();
        SURE_HIT_DAMAGE_TARGET.set(target);
        try {
            target.hurt(new DamageSource(level.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE)
                    .getHolderOrThrow(CURSE), owner), (float)amount);
        } finally {
            if (previous == null) SURE_HIT_DAMAGE_TARGET.remove();
            else SURE_HIT_DAMAGE_TARGET.set(previous);
        }
    }

    /** JC's generic damage handler can apply Stun before hurt() returns.
     * Deny application (including refreshes) before its animation and skill
     * reset run. Never remove a stun already earned from another source. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onSureHitStun(MobEffectEvent.Applicable event) {
        LivingEntity target = event.getEntity();
        if (target.level().isClientSide() || SURE_HIT_DAMAGE_TARGET.get() != target) return;
        if (event.getEffectInstance().getEffect() == JujutsucraftModMobEffects.STUN.get()) {
            event.setResult(Event.Result.DENY);
        }
    }

    private static void slow(LivingEntity target, boolean enabled) {
        var speed = target.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed == null) return;
        if (enabled && speed.getModifier(SLOW_ID) == null) {
            speed.addTransientModifier(new AttributeModifier(SLOW_ID, "Angel domain light pressure",
                    -SPEED_REDUCTION, AttributeModifier.Operation.MULTIPLY_TOTAL));
        } else if (!enabled && speed.getModifier(SLOW_ID) != null) speed.removeModifier(SLOW_ID);
    }
    @SubscribeEvent
    public static void onLivingTick(LivingEvent.LivingTickEvent event) {
        LivingEntity target = event.getEntity();
        if (target.level().isClientSide() || !EXPOSURES.containsKey(target) || active(target)) return;
        slow(target, false);
        Exposure old = EXPOSURES.remove(target);
        if (old != null && old.beam != null && target.level() instanceof ServerLevel level
                && level.getEntity(old.beam) instanceof JacobsLadderPillarEntity beam) beam.discard();
    }
}
