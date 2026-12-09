package com.ghosts.abyss.ishigori.beam;

import com.ghosts.abyss.init.JujutsuSlopEntities;
import com.ghosts.abyss.ishigori.MultipleGraniteBlast;
import com.ghosts.abyss.tenshadows.MahoragaAdaptation;
import net.mcreator.jujutsucraft.init.JujutsucraftModMobEffects;
import net.mcreator.jujutsucraft.procedures.LogicAttackProcedure;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.syncher.*;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.*;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.*;
import net.minecraftforge.network.NetworkHooks;
import java.util.*;

/** One controller, seven independent steered streams. Only newly reached segments interact with the world. */
public final class MultipleDischargeEntity extends Entity {
    private static final int COUNT = DischargeCurve.COUNT;
    private static final int LAUNCH_INTERVAL = 3, TAIL_TICKS = 6, HIT_INTERVAL = 6;
    private static final int MAX_IMPACT_TICKS = 8;
    private static final double PROXIMITY_RADIUS = 1.5D;
    private static final int LAST_LAUNCH = (COUNT - 1) * LAUNCH_INTERVAL;
    public static final int MAX_LIFETIME = LAST_LAUNCH + DischargeCurve.FLIGHT_TICKS + Math.max(TAIL_TICKS, MAX_IMPACT_TICKS) + 3;
    private static final TagKey<EntityType<?>> RANGED_AMMO = TagKey.create(Registries.ENTITY_TYPE,
            new ResourceLocation("forge", "ranged_ammo"));
    private static final EntityDataAccessor<Integer> OWNER = SynchedEntityData.defineId(MultipleDischargeEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> CHARGE = SynchedEntityData.defineId(MultipleDischargeEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<CompoundTag> PATH = SynchedEntityData.defineId(MultipleDischargeEntity.class, EntityDataSerializers.COMPOUND_TAG);
    private static final ResourceKey<DamageType> CURSED_DAMAGE = ResourceKey.create(Registries.DAMAGE_TYPE, new ResourceLocation("jujutsucraft", "damage_curse"));
    private final DischargeCurve[] curves = new DischargeCurve[COUNT];
    private final float[] heads = new float[COUNT], tails = new float[COUNT];
    private final int[] impacts = new int[COUNT], flightTicks = new int[COUNT];
    private final boolean[] aimReached = new boolean[COUNT];
    private final Vec3[] velocities = new Vec3[COUNT], destinations = new Vec3[COUNT];
    // Null for streams that expired or encountered unloaded terrain without an impact.
    private final Vec3[] impactCenters = new Vec3[COUNT];
    private final double[] budgets = new double[COUNT];
    private final DischargeBeamTerrain.ImpactWork[] terrainImpacts = new DischargeBeamTerrain.ImpactWork[COUNT];
    private final Map<UUID,Integer> lastHit = new HashMap<>();
    private UUID ownerId;
    private float damage;
    private int age;
    private boolean launching = true;
    private final float[] previousHeads = new float[COUNT], previousTails = new float[COUNT];
    private final float[] clientHeads = new float[COUNT], clientTails = new float[COUNT];

    public MultipleDischargeEntity(EntityType<? extends MultipleDischargeEntity> type, Level level) {
        super(type, level); noPhysics = true; setNoGravity(true); Arrays.fill(impacts, -1);
        for (int i=0;i<COUNT;i++) curves[i]=new DischargeCurve();
    }
    public MultipleDischargeEntity(ServerPlayer owner, float charge, float damage) {
        this(JujutsuSlopEntities.MULTIPLE_DISCHARGE.get(), owner.level());
        ownerId = owner.getUUID(); entityData.set(OWNER, owner.getId());
        entityData.set(CHARGE, Math.max(0F, Math.min(1F, charge))); this.damage = damage;
        // Stationary network anchor; every stream records its own launch position.
        Vec3 eye = owner.getEyePosition();
        setPos(eye.x,eye.y,eye.z);
        for (int i=0;i<COUNT;i++) {
            // Keep the previous aggregate charged terrain budget, now split across seven streams.
            budgets[i] = 5D + (DischargeBeamTerrain.initialBudget(1F) / COUNT - 5D) * charge() * charge();
        }
        publish();
    }
    @Override protected void defineSynchedData() {
        entityData.define(OWNER,-1); entityData.define(CHARGE,0F); entityData.define(PATH,new CompoundTag());
    }
    public float charge() { return entityData.get(CHARGE); }
    public float radius() { return .18F + .42F * charge(); }
    public float explosionRadius() { return 4F + .5F * charge(); }
    private int impactDuration() { return 6 + Math.round(2F * charge()); }
    public boolean isOwnedBy(Entity e) { return e != null && e.getId() == entityData.get(OWNER); }
    public boolean isLaunching() { return level().isClientSide ? entityData.get(PATH).getBoolean("launch") : launching; }
    private static BlockHitResult clip(ServerPlayer p, Vec3 a, Vec3 b) {
        return p.serverLevel().clip(new ClipContext(a,b,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,p));
    }
    static boolean loaded(ServerLevel level, Vec3 a, Vec3 b) {
        int minX = ((int)Math.floor(Math.min(a.x,b.x))) >> 4, maxX = ((int)Math.floor(Math.max(a.x,b.x))) >> 4;
        int minZ = ((int)Math.floor(Math.min(a.z,b.z))) >> 4, maxZ = ((int)Math.floor(Math.max(a.z,b.z))) >> 4;
        for (int x=minX;x<=maxX;x++) for(int z=minZ;z<=maxZ;z++) if (level.getChunkSource().getChunkNow(x,z)==null) return false;
        return true;
    }
    /** The actual crosshair wins over aim assistance. Sample each launch separately. */
    private static Vec3 chooseTarget(ServerPlayer p, Vec3 eye, Vec3 look) {
        ServerLevel level=p.serverLevel();
        Vec3 end=eye;
        for(int i=1;i<=48;i++) {
            Vec3 next=eye.add(look.scale(i));
            if(!loaded(level,end,next))break;
            end=next;
        }
        if(end.distanceToSqr(eye)<1E-6)return eye.add(look.scale(.05));
        BlockHitResult block=level.clip(new ClipContext(eye,end,ClipContext.Block.OUTLINE,ClipContext.Fluid.NONE,p));
        end=block.getLocation();
        double reach=eye.distanceTo(end);
        Vec3 exact=null,assist=null;
        double exactDistance=Double.POSITIVE_INFINITY,assistDistance=Double.POSITIVE_INFINITY;
        double assistDepth=Double.POSITIVE_INFINITY;
        for(LivingEntity t:level.getEntitiesOfClass(LivingEntity.class,new AABB(eye,end).inflate(1.5D),
                t->t!=p&&t.isAlive()&&!t.isSpectator()&&!t.getType().is(RANGED_AMMO))) {
            if(!LogicAttackProcedure.execute(level,p,t))continue;
            AABB box=t.getBoundingBox().inflate(.1D);
            var hit=box.contains(eye)?Optional.of(eye):box.clip(eye,end);
            if(hit.isPresent()) {
                double d=eye.distanceToSqr(hit.get());
                if(d<exactDistance){exactDistance=d;exact=hit.get();}
                continue;
            }
            // Never let nearby mobs steal a deliberately aimed block impact.
            if(block.getType()==HitResult.Type.BLOCK)continue;
            Vec3 center=t.getBoundingBox().getCenter();
            double depth=center.subtract(eye).dot(look);
            if(depth<=0D||depth>reach||!loaded(level,eye,center))continue;
            double off=center.distanceToSqr(eye.add(look.scale(depth)));
            if(off>2.25D||clip(p,eye,center).getType()!=HitResult.Type.MISS)continue;
            if(off<assistDistance||(Math.abs(off-assistDistance)<1E-6&&depth<assistDepth)) {
                assistDistance=off;assistDepth=depth;assist=center;
            }
        }
        return exact!=null?exact:assist!=null?assist:end;
    }
    private boolean launch(ServerPlayer p,int i) {
        Vec3 eye=p.getEyePosition(),look=p.getLookAngle().normalize();
        Vec3 forehead=eye.add(0,.12,0), ahead=forehead.add(look.scale(.55));
        if(!loaded(p.serverLevel(),forehead,ahead)){impacts[i]=age;return false;}
        BlockHitResult contact=clip(p,forehead,ahead);
        Vec3 muzzle=contact.getLocation();
        if(contact.getType()==HitResult.Type.BLOCK)muzzle=muzzle.subtract(look.scale(.002D));
        curves[i].append(muzzle.subtract(position()));
        destinations[i]=chooseTarget(p,eye,look);
        // Close shots have less room to arc before they arrive.
        float spread=(float)(.35D+.65D*Math.min(1D,muzzle.distanceTo(destinations[i])/24D));
        float yaw=p.getYRot()+(p.getRandom().nextFloat()*135F-67.5F)*spread;
        float pitch=Math.max(-90F,Math.min(90F,p.getXRot()-p.getRandom().nextFloat()*67.5F*spread));
        velocities[i]=Vec3.directionFromRotation(pitch,yaw).normalize().scale(DischargeCurve.SPEED);
        return true;
    }
    private void publish() {
        // A bounded full snapshot also works for players who begin tracking midway through a cast.
        CompoundTag tag=new CompoundTag();
        tag.putBoolean("launch",launching);
        for(int i=0;i<COUNT;i++){
            tag.putIntArray("p"+i,curves[i].encode());
            tag.putFloat("h"+i,heads[i]);tag.putFloat("t"+i,tails[i]);
        }
        entityData.set(PATH,tag);
    }
    @Override public void tick() {
        super.tick();
        if (level().isClientSide) {
            CompoundTag tag=entityData.get(PATH);
            for(int i=0;i<COUNT;i++) {
                previousHeads[i]=clientHeads[i];previousTails[i]=clientTails[i];
                float head=tag.getFloat("h"+i),tail=tag.getFloat("t"+i);
                if(head!=clientHeads[i] || curves[i].segments()==0)
                    curves[i]=DischargeCurve.decode(tag.getIntArray("p"+i));
                clientHeads[i]=Math.min(head,curves[i].segments());clientTails[i]=Math.min(tail,clientHeads[i]);
            }
            return;
        }
        if (!(level() instanceof ServerLevel level)) return;
        Entity e=ownerId==null?null:level.getEntity(ownerId);
        if (!(e instanceof ServerPlayer p) || !p.isAlive() || p.isSpectator() || p.getPersistentData().getDouble("skill")!=MultipleGraniteBlast.SKILL
                || !p.hasEffect(JujutsucraftModMobEffects.CURSED_TECHNIQUE.get()) || age>=MAX_LIFETIME) {discard();return;}
        if(launching) DischargeBeamMovement.lock(p);
        int writes=Math.round(8+4*charge()); // one cap across every stream and impact
        boolean any=age<LAST_LAUNCH, moving=any;
        // Rotate update order so one stream cannot always consume the write allowance first.
        for(int n=0;n<COUNT;n++) {
            int i=(n+age)%COUNT;
            if(age<i*LAUNCH_INTERVAL)continue;
            if(impacts[i]>=0) {
                tails[i]=Math.min(heads[i],heads[i]*(age-impacts[i])/(float)TAIL_TICKS);
                if(tails[i]<heads[i])any=true;
                int elapsed=age-impacts[i];
                Vec3 blast=impactCenters[i];
                if(blast!=null && elapsed<impactDuration()) {
                    // Keep the impact active even after its visible trail disappears.
                    // New targets can enter; the controller-wide hit timer prevents stacking.
                    any=true;
                    if(elapsed>0) {
                        damageImpact(level,p,blast,null);
                        impactParticles(level,blast);
                        if(terrainImpacts[i]!=null)
                            writes-=terrainImpacts[i].tick(level,p,Math.min(writes,4));
                    }
                }
                continue;
            }
            if(velocities[i]==null&&!launch(p,i))continue;
            Vec3 origin=position().add(curves[i].last());
            if(!aimReached[i]) velocities[i]=DischargeCurve.steer(origin,velocities[i],destinations[i],flightTicks[i]);
            Vec3 delta=velocities[i];
            // Two short collision passes per movement tick, storing just the final reached point.
            // Geometry remains continuous; no checks along the old visible trail.
            Vec3 current=origin;
            for(int j=1;j<=2&&impacts[i]<0;j++) {
                Vec3 end=origin.add(delta.scale(j/2D));
                if(!loaded(level,current,end)){impacts[i]=age;break;}
                Vec3 step=end.subtract(current);double len=step.length();
                if(len<1E-7)continue;
                LivingEntity direct=null;double entityFraction=1D;
                for(LivingEntity target:level.getEntitiesOfClass(LivingEntity.class,new AABB(current,end).inflate(PROXIMITY_RADIUS),
                        t->t!=p&&t.isAlive()&&!t.isSpectator()&&!t.getType().is(RANGED_AMMO))) {
                    AABB box=target.getBoundingBox().inflate(PROXIMITY_RADIUS);
                    var h=box.contains(current)?Optional.of(current):box.clip(current,end);
                    if(h.isEmpty()||!LogicAttackProcedure.execute(level,p,target))continue;
                    Vec3 center=target.getBoundingBox().getCenter();
                    if(!loaded(level,h.get(),center)||clip(p,h.get(),center).getType()!=HitResult.Type.MISS)continue;
                    double f=Math.max(0,Math.min(1,h.get().subtract(current).dot(step)/(len*len)));
                    if(direct==null||f<entityFraction){direct=target;entityFraction=f;}
                }
                Vec3 limit=current.lerp(end,entityFraction);
                var cut=DischargeBeamTerrain.cutSegment(level,p,current,limit,radius(),charge(),budgets[i],Math.min(writes,3));
                writes-=cut.writes();budgets[i]=cut.budget();
                boolean blocked=cut.contact().getType()==HitResult.Type.BLOCK;
                current=blocked?cut.contact().getLocation():limit;
                if(blocked||direct!=null) {
                    impacts[i]=age;
                    Vec3 dir=step.scale(1D/len);
                    Vec3 blast=blocked?current.subtract(dir.scale(.06)):current;
                    impactCenters[i]=blast;
                    explode(level,p,blast,blocked?null:direct);
                    terrainImpacts[i]=new DischargeBeamTerrain.ImpactWork(level,blast,dir,explosionRadius(),charge());
                    writes-=terrainImpacts[i].tick(level,p,Math.min(writes,4));
                    // The blast has its own finite budget; the flight reserve is finished.
                    budgets[i]=0D;
                }
            }
            if(current.distanceToSqr(origin)>1E-10) {
                curves[i].append(current.subtract(position()));
                // Once the stream passes its aim point, continue forward instead of looping back.
                Vec3 traveled=current.subtract(origin);
                double f=Math.max(0D,Math.min(1D,destinations[i].subtract(origin).dot(traveled)/traveled.lengthSqr()));
                if(origin.add(traveled.scale(f)).distanceToSqr(destinations[i])<=.25D)aimReached[i]=true;
            }
            heads[i]=curves[i].segments();
            // Native Granite Blast 2 can overshoot its target. Do not snap or force an explosion there.
            if(++flightTicks[i]>=DischargeCurve.FLIGHT_TICKS&&impacts[i]<0)impacts[i]=age;
            if(impacts[i]<0)moving=true;
            if(heads[i]>0||impacts[i]<0||impactCenters[i]!=null)any=true;
        }
        launching=moving;age++;publish();
        if(!any)discard();
    }
    private void explode(ServerLevel level,ServerPlayer owner,Vec3 at,LivingEntity direct) {
        impactParticles(level,at);
        level.playSound(null,at.x,at.y,at.z,SoundEvents.GENERIC_EXPLODE,SoundSource.PLAYERS,.65F,1.15F);
        damageImpact(level,owner,at,direct);
    }
    /** Match JC's dense, repeated explosion visuals with a separate bounded terrain job.
     * One particle packet per active impact per tick; vanilla clients distribute the burst. */
    private void impactParticles(ServerLevel level,Vec3 at) {
        float r=explosionRadius();
        if(!loaded(level,at,at))return;
        int count=Math.round(10F*r); // 40-45 per tick, for 6-8 ticks
        double spread=r*.75D; // JC-style broad scatter; Gaussian, not a hard radius
        level.sendParticles(ParticleTypes.EXPLOSION,at.x,at.y,at.z,count,spread,spread,spread,1D);
    }
    private void damageImpact(ServerLevel level,ServerPlayer owner,Vec3 at,LivingEntity direct) {
        if(!loaded(level,at,at))return;
        float r=explosionRadius();
        if(direct!=null && direct.isAlive()) hit(level,owner,direct,damage,at);
        for(LivingEntity target:level.getEntitiesOfClass(LivingEntity.class,new AABB(at,at).inflate(r),
                t->t!=owner&&t.isAlive()&&!t.isSpectator())) {
            // Avoid repeated LOS traces for targets that cannot be hit this tick.
            Integer last=lastHit.get(target.getUUID());
            if(last!=null&&age-last<HIT_INTERVAL)continue;
            Vec3 center=target.getBoundingBox().getCenter();double distance=center.distanceTo(at);
            // Preserve Abyss's spherical falloff and wall shielding.
            if(distance>r||!loaded(level,at,center)||clip(owner,at,center).getType()!=HitResult.Type.MISS)continue;
            hit(level,owner,target,damage*(float)(.65+.35*(1-distance/r)),at);
        }
    }
    private void hit(ServerLevel level,ServerPlayer p,LivingEntity target,float amount,Vec3 blast) {
        Integer last=lastHit.get(target.getUUID());if(last!=null&&age-last<HIT_INTERVAL)return;
        if(!LogicAttackProcedure.execute(level,p,target))return;
        lastHit.put(target.getUUID(),age);
        String key="skill"+MultipleGraniteBlast.SKILL;
        MahoragaAdaptation.prepareTechniqueGuard(target,key);
        DamageSource source=new DamageSource(level.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(CURSED_DAMAGE),p);
        float before=target.getHealth();boolean accepted=target.hurt(source,amount);
        if(accepted||target.getHealth()<before) {
            MahoragaAdaptation.expose(target,key);
            // Vanilla knockback respects knockback resistance. Only on accepted damage.
            double dx=blast.x-target.getX(),dz=blast.z-target.getZ();
            if(dx*dx+dz*dz<1E-6) {dx=p.getX()-target.getX();dz=p.getZ()-target.getZ();}
            if(dx*dx+dz*dz>=1E-6)target.knockback(.65D+.35D*charge(),dx,dz);
        }
    }
    Vec3 renderPoint(int index,double progress) {return curves[index].point(progress);}
    AABB renderBounds() {
        AABB bounds=new AABB(position(),position());
        for(int i=0;i<COUNT;i++) for(int j=0;j<=curves[i].segments();j++) {
            Vec3 world=position().add(curves[i].point(j));
            bounds=bounds.minmax(new AABB(world,world));
        }
        return bounds.inflate(radius()+2D);
    }
    float renderHead(int i,float partial){return previousHeads[i]+(clientHeads[i]-previousHeads[i])*partial;}
    float renderTail(int i,float partial){return previousTails[i]+(clientTails[i]-previousTails[i])*partial;}
    @Override protected void readAdditionalSaveData(CompoundTag tag) {}
    @Override protected void addAdditionalSaveData(CompoundTag tag) {}
    @Override public boolean shouldBeSaved(){return false;}
    @Override public boolean shouldRenderAtSqrDistance(double d){return d<192D*192D;}
    @Override public boolean isPickable(){return false;}
    @Override public boolean isAttackable(){return false;}
    @Override public Packet<ClientGamePacketListener> getAddEntityPacket(){return NetworkHooks.getEntitySpawningPacket(this);}
}
