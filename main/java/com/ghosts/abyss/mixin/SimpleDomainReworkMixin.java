package com.ghosts.abyss.mixin;

import com.ghosts.abyss.domain.core.DomainDimension;
import com.ghosts.abyss.domain.core.DomainInstance;
import com.ghosts.abyss.domain.surehit.SimpleDomainController;
import com.ghosts.abyss.domain.surehit.NewShadowStyleRings;
import com.ghosts.abyss.domain.surehit.NpcHollowWickerBasket;
import com.ghosts.abyss.domain.surehit.NpcDomainAwareness;
import net.mcreator.jujutsucraft.entity.SeaSerpentEntity;
import net.mcreator.jujutsucraft.network.JujutsucraftModVariables;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

public final class SimpleDomainReworkMixin {
    private SimpleDomainReworkMixin() {}
    @Mixin(targets="net.mcreator.jujutsucraft.procedures.KeySimpleDomainOnKeyPressedProcedure",remap=false)
    public static class Key {
        @Inject(method="execute(Lnet/minecraft/world/level/LevelAccessor;DDDLnet/minecraft/world/entity/Entity;)V",at=@At("RETURN"),remap=false)
        private static void abyss$afterKey(LevelAccessor world,double x,double y,double z,Entity e,CallbackInfo ci){
            if(e instanceof ServerPlayer p)SimpleDomainController.afterKey(p);
            else if(e instanceof Mob mob)SimpleDomainController.afterNpcKey(mob);
        }
    }
    @Mixin(targets="net.mcreator.jujutsucraft.procedures.SimpleDomainEffectStartedappliedProcedure",remap=false)
    public static class Particles {
        @Inject(method="execute(Lnet/minecraft/world/level/LevelAccessor;DDDLnet/minecraft/world/entity/Entity;)V",at=@At("HEAD"),cancellable=true,remap=false)
        private static void abyss$noNativeRing(LevelAccessor world,double x,double y,double z,Entity e,CallbackInfo ci){if(NewShadowStyleRings.isSkill(e)||e instanceof Player||SimpleDomainController.managesNpc(e)||NpcHollowWickerBasket.knows(e))ci.cancel();}
    }
    @Mixin(targets="net.mcreator.jujutsucraft.procedures.SimpleDomainOnEffectActiveTickProcedure",remap=false)
    public static class Tick {
        @Inject(method="execute(Lnet/minecraft/world/level/LevelAccessor;DDDLnet/minecraft/world/entity/Entity;)V",at=@At("HEAD"),cancellable=true,remap=false)
        private static void abyss$replaceTick(LevelAccessor world,double x,double y,double z,Entity e,CallbackInfo ci){
            // Native NSS owns its duration, range and attack timing. Only its dust ring is replaced.
            if(NewShadowStyleRings.isSkill(e))return;
            if(e instanceof LivingEntity living&&(e instanceof Player||SimpleDomainController.managesNpc(e)||NpcHollowWickerBasket.knows(e))&&SimpleDomainController.nativeCast(living))ci.cancel();
        }
    }
    @Mixin(targets="net.mcreator.jujutsucraft.procedures.LogicAttackDomainProcedure",remap=false)
    public static class Target {
        @Inject(method="execute(Lnet/minecraft/world/level/LevelAccessor;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/entity/Entity;)Z",at=@At("HEAD"),cancellable=true,remap=false)
        private static void abyss$protect(LevelAccessor world,Entity source,Entity target,CallbackInfoReturnable<Boolean> ci){
            if(world instanceof ServerLevel&&target instanceof LivingEntity living&&SimpleDomainController.blockSureHit(source,living))ci.setReturnValue(false);
        }
    }
    @Mixin(targets="com.ghosts.abyss.domain.surehit.DomainNeutralization",remap=false)
    public static class Arena {
        // Only called after DomainSureHit has checked for clashes, defeated owners and active domains.
        @Inject(method="refresh(Lnet/minecraft/server/level/ServerLevel;Lcom/ghosts/abyss/domain/core/DomainInstance;)V",at=@At("RETURN"),remap=false)
        private static void abyss$pressure(ServerLevel level,DomainInstance inst,CallbackInfo ci){
            NpcDomainAwareness.beforeSureHit(level,inst);
            if(level!=null&&inst!=null&&inst.skillDomain!=12D&&inst.skillDomain!=27D)SimpleDomainController.territory(level,level.getEntity(inst.ownerId),Vec3.atCenterOf(inst.arenaCenter),DomainDimension.INNER_RADIUS);
        }
    }
    @Mixin(targets="net.mcreator.jujutsucraft.procedures.DomainActiveProcedure",remap=false)
    public static class NativeTerritory {
        @Inject(method="execute(Lnet/minecraft/world/level/LevelAccessor;DDDLnet/minecraft/world/entity/Entity;)V",at=@At("HEAD"),remap=false)
        private static void abyss$pressure(LevelAccessor world,double x,double y,double z,Entity e,CallbackInfo ci){
            if(!(world instanceof ServerLevel level)||e==null||level.dimension().equals(DomainDimension.ID))return;
            var data=e.getPersistentData();if(data.getBoolean("Failed")||data.getBoolean("Cover")||data.getBoolean("DomainDefeated")||data.getDouble("skill_domain")<=0)return;
            if(!data.contains("x_pos_doma")||!data.contains("y_pos_doma")||!data.contains("z_pos_doma"))return;
            SimpleDomainController.territory(level,e,new Vec3(data.getDouble("x_pos_doma"),data.getDouble("y_pos_doma"),data.getDouble("z_pos_doma")),JujutsucraftModVariables.MapVariables.get(level).DomainExpansionRadius);
        }
    }
    @Mixin(targets="net.mcreator.jujutsucraft.procedures.LogicAttackProcedure",remap=false)
    public static class FishContact {
        // Custom Dagon fish use ordinary native range damage, including collateral contacts.
        @Inject(method="execute(Lnet/minecraft/world/level/LevelAccessor;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/entity/Entity;)Z",at=@At("HEAD"),cancellable=true,remap=false)
        private static void abyss$fishContact(LevelAccessor world,Entity attacker,Entity target,CallbackInfoReturnable<Boolean> ci){
            if(world instanceof ServerLevel&&attacker!=null&&attacker.getPersistentData().getBoolean("abyss_dagon_domain_fish")
                    &&target instanceof LivingEntity living&&SimpleDomainController.protects(living))ci.setReturnValue(false);
        }
    }
    @Mixin(targets="com.ghosts.abyss.domain.surehit.DagonDomainFish",remap=false)
    public static class Dagon {
        @Inject(method="isValidTarget(Lnet/minecraft/server/level/ServerLevel;Lnet/mcreator/jujutsucraft/entity/SeaSerpentEntity;Lnet/minecraft/world/entity/LivingEntity;Lcom/ghosts/abyss/domain/core/DomainInstance;)Z",at=@At("HEAD"),cancellable=true,remap=false)
        private static void abyss$fish(ServerLevel level,SeaSerpentEntity fish,LivingEntity target,DomainInstance inst,CallbackInfoReturnable<Boolean> ci){if(SimpleDomainController.protects(target))ci.setReturnValue(false);}
    }
}
