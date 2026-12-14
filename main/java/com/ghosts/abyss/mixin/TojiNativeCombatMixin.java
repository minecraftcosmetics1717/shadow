package com.ghosts.abyss.mixin;

import com.ghosts.abyss.combat.npc.TojiChainCombat;
import com.ghosts.abyss.combat.npc.TojiWeaponRetention;
import com.ghosts.abyss.combat.CombatBlocking;
import net.mcreator.jujutsucraft.entity.FushiguroTojiEntity;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.mcreator.jujutsucraft.procedures.AIFushiguroTojiProcedure;
import net.mcreator.jujutsucraft.procedures.CalculateAttackProcedure;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Reserve only the active chain cast; all ordinary Toji decisions stay native. */
@Mixin(value=AIFushiguroTojiProcedure.class,remap=false)
public abstract class TojiNativeCombatMixin {
    @Inject(method="execute",at=@At("HEAD"),cancellable=true,remap=false)
    private static void abyss$pauseDuringChain(LevelAccessor world,double x,double y,double z,Entity entity,CallbackInfo ci){
        if(TojiChainCombat.active(entity)){ci.cancel();return;}
        TojiWeaponRetention.before(entity);
    }
    @Inject(method="execute",at=@At("RETURN"),remap=false)
    private static void abyss$retainWeapon(LevelAccessor world,double x,double y,double z,Entity entity,CallbackInfo ci){
        TojiWeaponRetention.after(entity);
    }
    @Mixin(value=CombatBlocking.class,remap=false)
    public static abstract class Parry {
        @Inject(method="playParryFeedback",at=@At("HEAD"),remap=false)
        private static void abyss$interruptChain(ServerPlayer defender,LivingEntity attacker,CallbackInfo ci){
            if(attacker instanceof FushiguroTojiEntity toji&&TojiChainCombat.active(toji))TojiChainCombat.finish(toji);
        }
    }
    @Mixin(value=CalculateAttackProcedure.class,remap=false)
    public static abstract class Selection {
        @Inject(method="execute",at=@At("HEAD"),cancellable=true,remap=false)
        private static void abyss$chainChoice(LevelAccessor world,Entity entity,CallbackInfo ci){
            if(TojiChainCombat.tryStart(entity))ci.cancel();
        }
    }
}
