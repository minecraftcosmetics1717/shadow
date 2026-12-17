package com.ghosts.abyss.mixin.simpledomain;
import com.ghosts.abyss.domain.surehit.SimpleDomainMastery;
import com.ghosts.abyss.domain.surehit.SimpleDomainController;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
@Mixin(targets="net.mcreator.jujutsucraft.procedures.KeySimpleDomainOnKeyPressedProcedure",remap=false,priority=30000)
public abstract class SimpleDomainLearningGateMixin {
    @Inject(method="execute(Lnet/minecraft/world/level/LevelAccessor;DDDLnet/minecraft/world/entity/Entity;)V",at=@At("HEAD"),cancellable=true,remap=false)
    private static void abyss$learned(LevelAccessor world,double x,double y,double z,Entity e,CallbackInfo ci){
        if(!(e instanceof ServerPlayer p))return;
        SimpleDomainMastery.migrate(p);
        if(!SimpleDomainController.nativeCast(p)&&!SimpleDomainMastery.learned(p)){
            p.displayClientMessage(Component.translatable("jujutsu.message.not_mastered"),true);ci.cancel();
        }
    }
}
