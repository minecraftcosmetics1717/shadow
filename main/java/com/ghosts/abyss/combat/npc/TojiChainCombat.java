package com.ghosts.abyss.combat.npc;

import com.ghosts.abyss.combat.chain.ChainController;
import com.ghosts.abyss.combat.chain.ChainNetwork;
import com.ghosts.abyss.rct.CursedToolNullification;
import net.mcreator.jujutsucraft.entity.FushiguroTojiEntity;
import net.mcreator.jujutsucraft.entity.FushiguroTojiBugEntity;
import net.mcreator.jujutsucraft.init.JujutsucraftModMobEffects;
import net.mcreator.jujutsucraft.procedures.ChangeDamage1Procedure;
import net.mcreator.jujutsucraft.procedures.ChangeDamage2Procedure;
import net.mcreator.jujutsucraft.procedures.DamageFixProcedure;
import net.mcreator.jujutsucraft.procedures.LogicAttackProcedure;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.EntityLeaveLevelEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;

/** Toji's optional NPC-only chain cast. Native melee and other characters are untouched. */
@Mod.EventBusSubscriber(modid = "abyss", bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class TojiChainCombat {
    private TojiChainCombat() {}
    public static final double MIN_RANGE = 5D, MAX_RANGE = 16D;
    public static final int SWEEP_TICKS = 10, COOLDOWN_TICKS = 100;
    public static final float CAST_CHANCE = .60F;
    private static final float START_OFFSET = 75F, END_OFFSET = 55F;
    private static final double DAMAGE = 14D;
    private static final String SAVED = "abyss_toji_chain_previous_weapon", READY = "abyss_toji_chain_ready";
    private static final String SHARPENED = "abyss_berserk_start_weapon";
    private static final Map<FushiguroTojiEntity, State> ACTIVE = new WeakHashMap<>();
    private static final ResourceKey<DamageType> CURSE = ResourceKey.create(Registries.DAMAGE_TYPE,
            new ResourceLocation("jujutsucraft", "damage_curse"));
    private static final String[] TEMP = {"Damage", "attack", "knockback", "cnt6", "skill", "ignore", "effect", "PASSIVE_POWERFIX"};
    private static final class State {
        final ItemStack previous, chain;
        final float aimYaw, aimPitch, side;
        final double length;
        final int extension, retraction;
        final Set<UUID> contacts = new HashSet<>();
        int age;
        Vec3[] last;
        State(ItemStack previous, ItemStack chain, float yaw, float pitch, float side, double length) {
            this.previous=previous; this.chain=chain; this.aimYaw=yaw; this.aimPitch=pitch; this.side=side; this.length=length;
            extension=Math.max(1,(int)Math.ceil(length/ChainController.EXTEND_PER_TICK));
            retraction=Math.max(1,(int)Math.ceil(length/ChainController.RETRACT_PER_TICK));
        }
    }
    private static Item item(String namespace, String path) {
        Item i=ForgeRegistries.ITEMS.getValue(new ResourceLocation(namespace,path));
        return i == null || i == Items.AIR ? null : i;
    }
    public static boolean active(Entity entity) { return entity instanceof FushiguroTojiEntity toji && ACTIVE.containsKey(toji); }
    /** Called only at the native physical selection point. Preserve the inventory curse's original flags. */
    public static boolean tryStart(Entity entity) {
        if (!(entity instanceof FushiguroTojiEntity toji) || !(toji.level() instanceof ServerLevel level)) return false;
        if (active(toji)) return true;
        var data=toji.getPersistentData();
        if (!toji.isAlive() || !data.getBoolean("Armoury") || data.getDouble("skill")!=0D
                || data.getLong(READY)>level.getGameTime() || !eligible(toji)) return false;
        LivingEntity target=toji.getTarget();
        if (target==null || !target.isAlive() || target.isSpectator() || !toji.hasLineOfSight(target)
                || !LogicAttackProcedure.execute(level,toji,target)) return false;
        double distance=toji.distanceTo(target);
        if (distance<MIN_RANGE || distance>MAX_RANGE || toji.getRandom().nextFloat()>=CAST_CHANCE) return false;
        Item combined=item("abyss",ChainController.COMBINED_ID);
        if (combined==null) return false;
        ItemStack chain=new ItemStack(combined);
        chain.getOrCreateTag().putDouble("CursePower",1D);
        ItemStack prior=toji.getMainHandItem();
        Vec3 aim=target.getBoundingBox().getCenter().subtract(toji.getEyePosition().add(0,-.38,0));
        float yaw=(float)Math.toDegrees(Math.atan2(-aim.x,aim.z));
        float pitch=(float)-Math.toDegrees(Math.atan2(aim.y,Math.hypot(aim.x,aim.z)));
        float side=toji.getRandom().nextBoolean()?1F:-1F;
        State s=new State(prior,chain,yaw,pitch,side,Math.min(ChainController.MAX_LENGTH,Math.max(5D,aim.length()+.9D)));
        data.put(SAVED,prior.save(new CompoundTag()));
        data.putLong(READY,level.getGameTime()+COOLDOWN_TICKS);
        toji.setItemInHand(InteractionHand.MAIN_HAND,chain);
        ACTIVE.put(toji,s);
        toji.getNavigation().stop();
        face(toji,s);
        return true;
    }
    private static boolean eligible(FushiguroTojiEntity toji) {
        return !toji.hasEffect(JujutsucraftModMobEffects.CURSED_TECHNIQUE.get())
                && !toji.hasEffect(JujutsucraftModMobEffects.STUN.get())
                && !toji.hasEffect(JujutsucraftModMobEffects.GUARD.get());
    }
    private static void face(FushiguroTojiEntity toji, State s) {
        toji.setYRot(s.aimYaw); toji.setYHeadRot(s.aimYaw); toji.setYBodyRot(s.aimYaw); toji.setXRot(s.aimPitch);
    }
    @SubscribeEvent public static void tick(LivingEvent.LivingTickEvent event) {
        if (!(event.getEntity() instanceof FushiguroTojiEntity toji) || !(toji.level() instanceof ServerLevel level)) return;
        State s=ACTIVE.get(toji);
        if (s==null) return;
        if (!toji.isAlive() || toji.getMainHandItem()!=s.chain || toji.getPersistentData().getDouble("skill")!=0D || !eligible(toji)) {
            finish(toji); return;
        }
        toji.getNavigation().stop(); face(toji,s);
        int age=++s.age;
        if (age>s.extension+SWEEP_TICKS+s.retraction) { finish(toji); return; }
        boolean sweep=age>s.extension && age<=s.extension+SWEEP_TICKS;
        double length;
        float offset;
        if (age<=s.extension) {
            length=Math.min(s.length,age*ChainController.EXTEND_PER_TICK); offset=s.side*START_OFFSET;
        } else if (sweep) {
            length=s.length;
            float t=(age-s.extension)/(float)SWEEP_TICKS;
            offset=s.side*Mth.lerp(t,START_OFFSET,-END_OFFSET);
            if (age==s.extension+1) toji.setAnimation(s.side>0?"sword_to_left":"sword_to_right");
        } else {
            length=Math.max(0D,s.length-(age-s.extension-SWEEP_TICKS)*ChainController.RETRACT_PER_TICK);
            offset=-s.side*END_OFFSET;
        }
        if (age%3==1 && !sweep) level.playSound(null,toji.getX(),toji.getEyeY()-.38D,toji.getZ(),
                SoundEvents.CHAIN_PLACE,SoundSource.HOSTILE,.75F,sweep?1F:age<=s.extension?.92F:1.15F);
        Vec3[] nodes=pose(toji,s,length,offset,sweep);
        if (sweep && s.last!=null && s.last[0].distanceToSqr(nodes[0])<=9D) sweepContacts(toji,s,s.last,nodes);
        if (ACTIVE.get(toji)!=s) return;
        s.last=nodes;
        ChainNetwork.broadcastNpc(toji,new ChainNetwork.Pose(toji.getId(),toji.getUUID(),true,true,sweep,nodes));
    }
    private static Vec3[] pose(FushiguroTojiEntity toji, State s,double length,float offset,boolean sweep) {
        Vec3 eye=toji.getEyePosition();
        Vec3 grip=eye.add(Vec3.directionFromRotation(0,s.aimYaw+90F).scale(toji.getMainArm()==HumanoidArm.RIGHT?.30D:-.30D))
                .add(0,-.38D,0).add(Vec3.directionFromRotation(s.aimPitch,s.aimYaw).scale(.32D));
        Vec3[] nodes=new Vec3[ChainController.SEGMENTS+1];
        var root=toji.level().clip(new ClipContext(eye,grip,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,toji));
        boolean blocked=root.getType()!=HitResult.Type.MISS;
        nodes[0]=blocked?root.getLocation():grip;
        for(int i=0;i<ChainController.SEGMENTS;i++) {
            Vec3 a=nodes[i];
            if(blocked||length<1E-6D){nodes[i+1]=a;continue;}
            // The outer links trail the hand through the sweep instead of forming a rigid stick.
            float fraction=i/(float)(ChainController.SEGMENTS-1);
            float bend=sweep?s.side*22F*fraction:0F;
            Vec3 b=a.add(Vec3.directionFromRotation(s.aimPitch,s.aimYaw+offset+bend).scale(length/ChainController.SEGMENTS));
            var hit=toji.level().clip(new ClipContext(a,b,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,toji));
            blocked=hit.getType()!=HitResult.Type.MISS;
            nodes[i+1]=blocked?hit.getLocation():b;
        }
        return nodes;
    }
    /** Only the lateral sweep can deal damage. Re-clip interpolated segments against blocks. */
    private static void sweepContacts(FushiguroTojiEntity toji,State s,Vec3[] previous,Vec3[] current) {
        AABB bounds=new AABB(current[0],current[0]); double motion=0D;
        for(int i=0;i<current.length;i++) {bounds=bounds.minmax(new AABB(previous[i],current[i]));motion=Math.max(motion,previous[i].distanceTo(current[i]));}
        var targets=toji.level().getEntitiesOfClass(LivingEntity.class,bounds.inflate(.28D),e->e!=toji&&e.isAlive()&&e.isPickable()
                && !e.isSpectator() && !(e instanceof Player p && p.isCreative()) && !s.contacts.contains(e.getUUID()));
        if(targets.isEmpty())return;
        int steps=Math.min(128,Math.max(1,(int)Math.ceil(motion/.14D)));
        for(int sample=1;sample<=steps;sample++) {
            if(ACTIVE.get(toji)!=s)return;
            double t=sample/(double)steps;
            Vec3 a=previous[0].lerp(current[0],t);
            if(!clear(toji,toji.getEyePosition(),a))continue;
            for(int i=0;i<current.length-1;i++) {
                Vec3 b=previous[i+1].lerp(current[i+1],t);
                var obstruction=toji.level().clip(new ClipContext(a,b,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,toji));
                boolean blocked=obstruction.getType()!=HitResult.Type.MISS;
                if(blocked)b=obstruction.getLocation();
                if(a.distanceToSqr(b)>1E-8D) for(LivingEntity target:targets) {
                    if(!target.isAlive()||s.contacts.contains(target.getUUID()))continue;
                    AABB box=target.getBoundingBox().inflate(.28D);
                    Vec3 contact=box.contains(a)?a:box.clip(a,b).orElse(null);
                    if(contact==null)continue;
                    AABB actual=target.getBoundingBox();
                    Vec3 nearest=new Vec3(Mth.clamp(contact.x,actual.minX,actual.maxX),Mth.clamp(contact.y,actual.minY,actual.maxY),Mth.clamp(contact.z,actual.minZ,actual.maxZ));
                    if(!clear(toji,contact,nearest)||!LogicAttackProcedure.execute(toji.level(),toji,target))continue;
                    s.contacts.add(target.getUUID());
                    hit(toji,target);
                    if(ACTIVE.get(toji)!=s)return;
                }
                if(blocked)break;
                a=b;
            }
        }
    }
    private static boolean clear(FushiguroTojiEntity toji,Vec3 a,Vec3 b) {
        return a.distanceToSqr(b)<1E-8D||toji.level().clip(new ClipContext(a,b,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,toji)).getType()==HitResult.Type.MISS;
    }
    private static void hit(FushiguroTojiEntity toji,LivingEntity target) {
        var holder=toji.level().registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolder(CURSE);
        if(holder.isEmpty())return;
        CompoundTag data=toji.getPersistentData(), saved=new CompoundTag();
        for(String key:TEMP){Tag old=data.get(key);if(old!=null)saved.put(key,old.copy());}
        try {
            data.putDouble("skill",4200D);data.putBoolean("attack",true);data.putDouble("Damage",DAMAGE);
            data.putDouble("knockback",.25D);data.putDouble("cnt6",0D);data.putBoolean("ignore",false);
            data.putDouble("effect",0D);data.putDouble("PASSIVE_POWERFIX",0D);
            if(CursedToolNullification.tryRemoveOrb(target))return;
            DamageFixProcedure.execute(toji);
            double damage=data.getDouble("Damage")*ChangeDamage1Procedure.execute(toji.level(),toji,target)*ChangeDamage2Procedure.execute();
            if(!Double.isFinite(damage)||damage<=0D)return;
            target.removeEffect(JujutsucraftModMobEffects.INFINITY_EFFECT.get());
            float health=target.getHealth(),absorption=target.getAbsorptionAmount();
            boolean accepted=target.hurt(new DamageSource(holder.get(),toji),(float)Math.min(damage,Float.MAX_VALUE));
            if((accepted||target.getHealth()<health||target.getAbsorptionAmount()<absorption)&&target.isAlive()) {
                target.addEffect(new MobEffectInstance(JujutsucraftModMobEffects.CANCEL_CURSED_TECHNIQUE.get(),1,0));
                target.addEffect(new MobEffectInstance(JujutsucraftModMobEffects.UNSTABLE.get(),10,0));
                CursedToolNullification.onContact(target);
            }
        } finally {
            for(String key:TEMP){Tag old=saved.get(key);if(old==null)data.remove(key);else data.put(key,old);}
        }
    }
    public static void finish(FushiguroTojiEntity toji) {
        State s=ACTIVE.remove(toji);
        if(s==null)return;
        if(toji.getMainHandItem()==s.chain || ChainController.isCombined(toji.getMainHandItem()))toji.setItemInHand(InteractionHand.MAIN_HAND,s.previous);
        toji.getPersistentData().remove(SAVED);
        if(toji.level() instanceof ServerLevel)ChainNetwork.broadcastNpc(toji,new ChainNetwork.Pose(toji.getId(),toji.getUUID(),false,true,false,new Vec3[0]));
    }
    @SubscribeEvent public static void join(EntityJoinLevelEvent event) {
        if(!(event.getLevel() instanceof ServerLevel))return;
        if(event.getEntity() instanceof FushiguroTojiEntity toji && !active(toji) && toji.getPersistentData().contains(SAVED)) {
            if(ChainController.isCombined(toji.getMainHandItem()))toji.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.of(toji.getPersistentData().getCompound(SAVED)));
            toji.getPersistentData().remove(SAVED);
        }
        if(event.getEntity() instanceof FushiguroTojiBugEntity berserk && !berserk.getPersistentData().getBoolean(SHARPENED)) {
            Item normal=item("jujutsucraft","playful_cloud");
            Item sharp=item("jujutsucraftv","sharpened_playful_cloud");
            if(sharp==null)sharp=item("jujutsucrafts","sharpened_playful_cloud");
            if(sharp!=null && normal!=null && berserk.getMainHandItem().is(normal)) {
                berserk.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(sharp));
                berserk.getPersistentData().putBoolean(SHARPENED,true);
            }
        }
    }
    @SubscribeEvent(priority=EventPriority.HIGHEST) public static void death(LivingDeathEvent e){if(e.getEntity() instanceof FushiguroTojiEntity toji)finish(toji);}
    @SubscribeEvent public static void leave(EntityLeaveLevelEvent e){if(e.getEntity() instanceof FushiguroTojiEntity toji)finish(toji);}
}
