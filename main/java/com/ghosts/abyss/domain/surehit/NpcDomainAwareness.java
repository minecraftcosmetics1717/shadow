package com.ghosts.abyss.domain.surehit;

import com.ghosts.abyss.domain.clash.DomainClash;
import com.ghosts.abyss.domain.core.DomainDimension;
import com.ghosts.abyss.domain.core.DomainInstance;
import net.mcreator.jujutsucraft.init.JujutsucraftModMobEffects;
import net.mcreator.jujutsucraft.procedures.KeySimpleDomainOnKeyPressedProcedure;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import java.util.Map;
import java.util.WeakHashMap;

/** Arena-driven NPC awareness. No damage, artificial aggro or real effect-amplifier changes. */
public final class NpcDomainAwareness {
    private static final TagKey<EntityType<?>> BLOSSOM=TagKey.create(Registries.ENTITY_TYPE,new ResourceLocation("jujutsucraft","can_use_falling_blossom_emotion"));
    private static final TagKey<EntityType<?>> NO_CE=TagKey.create(Registries.ENTITY_TYPE,new ResourceLocation("forge","no_curse_power"));
    private static final TagKey<EntityType<?>> RANGED=TagKey.create(Registries.ENTITY_TYPE,new ResourceLocation("forge","ranged_ammo"));
    private static final TagKey<EntityType<?>> NOT_LIVING=TagKey.create(Registries.ENTITY_TYPE,new ResourceLocation("forge","not_living"));
    private static final boolean DEBUG=Boolean.getBoolean("abyss.debugNpcDomain");
    private static final Map<Mob,Long> NEXT_ATTEMPT=new WeakHashMap<>();
    private NpcDomainAwareness() {}

    public record Context(DomainInstance arena, LivingEntity owner, boolean inside,
                          boolean own, boolean allied, boolean clashing, boolean sureHitActive) {
        public boolean hostileSureHit() {
            return inside && !own && !allied && !clashing && sureHitActive;
        }
    }

    public static Context context(Mob mob) {
        if (!(mob.level() instanceof ServerLevel level)
                || !level.dimension().equals(DomainDimension.ID)) return null;
        DomainInstance arena = DomainClash.findInstanceContaining(mob.position());
        if (arena == null) return null;
        LivingEntity owner = level.getEntity(arena.ownerId) instanceof LivingEntity living ? living : null;
        boolean clashing = arena.clashTimerPaused || arena.participants.size() > 1
                || DomainClash.findActiveDomainInArena(level, arena, arena.ownerId) != null;
        return context(mob,arena,owner,clashing);
    }

    private static Context context(Mob mob,DomainInstance arena,LivingEntity owner,boolean clashing){
        double radius = DomainDimension.INNER_RADIUS;
        boolean inside = mob.position().distanceToSqr(Vec3.atCenterOf(arena.arenaCenter)) <= radius * radius;
        boolean own = mob.getUUID().equals(arena.ownerId);
        boolean allied = owner != null && allied(mob, owner);
        return new Context(arena,owner,inside,own,allied,clashing,active(arena,owner));
    }

    private static boolean active(DomainInstance arena,LivingEntity owner){
        double skill=arena.skillDomain;
        // Ryu decorations, Higuruma's courtroom and Hakari's rules are not
        // ordinary hostile sure-hits to be blocked by these defenses.
        boolean fast=skill==4D||skill==8D||skill==9D||skill==15D;
        return owner!=null&&owner.isAlive()&&!owner.isRemoved()
                &&skill>0D&&skill!=12D&&skill!=27D&&skill!=29D
                &&!owner.getPersistentData().getBoolean("Failed")
                &&!owner.getPersistentData().getBoolean("Cover")
                &&!owner.getPersistentData().getBoolean("DomainDefeated")
                &&(fast||owner.hasEffect(JujutsucraftModMobEffects.DOMAIN_EXPANSION.get()));
    }

    private static boolean allied(Mob mob, LivingEntity owner) {
        if (mob.isAlliedTo(owner) || owner.isAlliedTo(mob)) return true;
        double friend = mob.getPersistentData().getDouble("friend_num");
        if(friend!=0D&&friend==owner.getPersistentData().getDouble("friend_num"))return true;
        String mobOwner=mob.getPersistentData().getString("OWNER_UUID");
        String ownerOwner=owner.getPersistentData().getString("OWNER_UUID");
        if(!mobOwner.isEmpty()&&(mobOwner.equals(owner.getStringUUID())||mobOwner.equals(ownerOwner)))return true;
        if(!ownerOwner.isEmpty()&&ownerOwner.equals(mob.getStringUUID()))return true;
        // JC also excludes summons from their caster's sure-hit using these identifiers.
        double myName=owner.getPersistentData().getDouble("NameRanged");
        double myRanged=owner.getPersistentData().getDouble("NameRanged_ranged");
        double theirName=mob.getPersistentData().getDouble("NameRanged");
        double theirRanged=mob.getPersistentData().getDouble("NameRanged_ranged");
        return (myName!=0D&&(myName==theirName||myName==theirRanged))
                ||(myRanged!=0D&&(myRanged==theirName||myRanged==theirRanged));
    }

    /** Shared native AI decision marker. JC normally uses skill_domain + 10,
     * not amplifier zero. Only these AI reads see the synthetic effect. */
    public static MobEffectInstance effectForAi(LivingEntity entity, MobEffect effect) {
        MobEffectInstance nativeEffect = entity.getEffect(effect);
        if (effect != JujutsucraftModMobEffects.NEUTRALIZATION.get()
                || !(entity instanceof Mob mob)
                || !(mob.level() instanceof ServerLevel level)
                || !level.dimension().equals(DomainDimension.ID)) return nativeEffect;
        Context context = context(mob);
        if (context == null || !context.hostileSureHit()) return null;
        return new MobEffectInstance(effect,20,Math.max(1,(int)context.arena().skillDomain+10),false,false,false);
    }
    public static boolean hasEffectForAi(LivingEntity entity,MobEffect effect){
        if(effect!=JujutsucraftModMobEffects.NEUTRALIZATION.get())return entity.hasEffect(effect);
        return effectForAi(entity,effect)!=null;
    }

    /** Called by the arena after its real neutralization refresh and before
     * the sure-hit dispatcher runs. This does not wait for a target, a damage
     * event, or a character-specific AIActiveProcedure invocation. */
    public static void beforeSureHit(ServerLevel level,DomainInstance arena){
        if(level==null||arena==null||!level.dimension().equals(DomainDimension.ID))return;
        if(arena.participants.size()>1||arena.clashTimerPaused)return;
        LivingEntity owner=level.getEntity(arena.ownerId) instanceof LivingEntity living?living:null;
        if(!active(arena,owner))return;
        Vec3 center=Vec3.atCenterOf(arena.arenaCenter);
        double radius=DomainDimension.INNER_RADIUS;
        AABB bounds=new AABB(center,center).inflate(radius+1D);
        for(Mob mob:level.getEntitiesOfClass(Mob.class,bounds,m->m.isAlive()&&!m.isRemoved())){
            if(!context(mob,arena,owner,false).hostileSureHit())continue;
            respond(mob,level);
        }
    }

    private static void respond(Mob mob,ServerLevel level){
        if(mob.isNoAi()||mob.isSpectator()||mob.isPassenger()||mob.isFallFlying()
                ||mob.getType().is(NO_CE)||mob.getType().is(RANGED)||mob.getType().is(NOT_LIVING)
                ||mob.getPersistentData().getBoolean("abyss_domain_decoration")
                ||mob.getPersistentData().getBoolean("abyss_domain_transferring"))return;
        boolean hwb=NpcHollowWickerBasket.knows(mob);
        boolean simple=SimpleDomainController.managesNpc(mob);
        boolean blossom=mob.getType().is(BLOSSOM);
        if(!hwb&&!simple&&!blossom)return;
        if(mob.hasEffect(JujutsucraftModMobEffects.DOMAIN_EXPANSION.get())
                ||mob.hasEffect(JujutsucraftModMobEffects.CURSED_TECHNIQUE.get())
                ||mob.getPersistentData().getDouble("skill")!=0D
                ||mob.getPersistentData().getDouble("select")!=0D
                ||mob.getPersistentData().getBoolean("abyss_domain_pending")
                ||mob.isUsingItem())return;
        if(NpcHollowWickerBasket.protects(mob)||SimpleDomainController.nativeCast(mob)
                ||SimpleDomainController.protects(mob)
                ||mob.hasEffect(JujutsucraftModMobEffects.FALLING_BLOSSOM_EMOTION.get()))return;
        long now=level.getGameTime();
        Long retry=NEXT_ATTEMPT.get(mob);
        if(retry!=null&&now<retry)return;
        boolean cooldown=mob.hasEffect(JujutsucraftModMobEffects.COOLDOWN_TIME_SIMPLE_DOMAIN.get());
        // Baskets and blue rings require the existing grounded stance.
        if(!mob.onGround()&&(hwb||simple))return;
        if(cooldown&&!blossom)return;
        NEXT_ATTEMPT.put(mob,now+5L);
        if(hwb&&!cooldown){
            boolean started=NpcHollowWickerBasket.reactToArena(mob);
            if(DEBUG)com.ghosts.abyss.Abyss.LOGGER.info("[NPC Domain] {} HWB response: {}",mob.getName().getString(),started);
            return;
        }
        // Native key preserves eligibility, effect amplifier, duration, animation,
        // and FBE fallback for NPCs that actually know that art.
        if(simple||blossom){
            KeySimpleDomainOnKeyPressedProcedure.execute(level,mob.getX(),mob.getY(),mob.getZ(),mob);
            if(simple&&SimpleDomainController.nativeCast(mob))SimpleDomainController.afterNpcKey(mob);
        }
        if(DEBUG)com.ghosts.abyss.Abyss.LOGGER.info("[NPC Domain] {} response: SD={}, FBE={}",mob.getName().getString(),SimpleDomainController.nativeCast(mob),mob.hasEffect(JujutsucraftModMobEffects.FALLING_BLOSSOM_EMOTION.get()));
        if(SimpleDomainController.nativeCast(mob)||mob.hasEffect(JujutsucraftModMobEffects.FALLING_BLOSSOM_EMOTION.get()))
            mob.getPersistentData().putDouble("cnt_simpleDomain_spread",0D);
    }
}
