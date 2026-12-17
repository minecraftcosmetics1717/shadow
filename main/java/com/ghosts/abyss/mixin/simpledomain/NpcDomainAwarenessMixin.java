package com.ghosts.abyss.mixin.simpledomain;

import com.ghosts.abyss.domain.surehit.NpcDomainAwareness;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Group;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Keep native tags, timers, cooldowns and defensive choices intact. */
@Mixin(targets="net.mcreator.jujutsucraft.procedures.AIActiveProcedure",remap=false)
public abstract class NpcDomainAwarenessMixin {
    @Group(name="abyss$npcDomainAwareness",min=1)
    @Redirect(method="execute(Lnet/minecraft/world/level/LevelAccessor;DDDLnet/minecraft/world/entity/Entity;)V",
            at=@At(value="INVOKE",target="Lnet/minecraft/world/entity/LivingEntity;m_21124_(Lnet/minecraft/world/effect/MobEffect;)Lnet/minecraft/world/effect/MobEffectInstance;",remap=false),remap=false,require=0)
    private static MobEffectInstance abyss$nativeEffect(LivingEntity entity,MobEffect effect) {
        return NpcDomainAwareness.effectForAi(entity,effect);
    }
    @Group(name="abyss$npcDomainAwareness",min=1)
    @Redirect(method="execute(Lnet/minecraft/world/level/LevelAccessor;DDDLnet/minecraft/world/entity/Entity;)V",
            at=@At(value="INVOKE",target="Lnet/minecraft/world/entity/LivingEntity;getEffect(Lnet/minecraft/world/effect/MobEffect;)Lnet/minecraft/world/effect/MobEffectInstance;",remap=false),remap=false,require=0)
    private static MobEffectInstance abyss$mappedEffect(LivingEntity entity,MobEffect effect) {
        return NpcDomainAwareness.effectForAi(entity,effect);
    }

    /** Translate the marker for the rest of JC's combat decisions as well. */
    @Mixin(targets="net.mcreator.jujutsucraft.procedures.AIActive2Procedure",remap=false)
    public static class Combat {
        @Group(name="abyss$getNeutralization",min=1)
        @Redirect(method="execute(Lnet/minecraft/world/level/LevelAccessor;DDDLnet/minecraft/world/entity/Entity;)V",
                at=@At(value="INVOKE",target="Lnet/minecraft/world/entity/LivingEntity;m_21124_(Lnet/minecraft/world/effect/MobEffect;)Lnet/minecraft/world/effect/MobEffectInstance;",remap=false),remap=false,require=0)
        private static MobEffectInstance abyss$m_21124_(LivingEntity entity,MobEffect effect){return NpcDomainAwareness.effectForAi(entity,effect);}
        @Group(name="abyss$getNeutralization",min=1)
        @Redirect(method="execute(Lnet/minecraft/world/level/LevelAccessor;DDDLnet/minecraft/world/entity/Entity;)V",
                at=@At(value="INVOKE",target="Lnet/minecraft/world/entity/LivingEntity;getEffect(Lnet/minecraft/world/effect/MobEffect;)Lnet/minecraft/world/effect/MobEffectInstance;",remap=false),remap=false,require=0)
        private static MobEffectInstance abyss$getEffect(LivingEntity entity,MobEffect effect){return NpcDomainAwareness.effectForAi(entity,effect);}
        @Group(name="abyss$hasNeutralization",min=1)
        @Redirect(method="execute(Lnet/minecraft/world/level/LevelAccessor;DDDLnet/minecraft/world/entity/Entity;)V",
                at=@At(value="INVOKE",target="Lnet/minecraft/world/entity/LivingEntity;m_21023_(Lnet/minecraft/world/effect/MobEffect;)Z",remap=false),remap=false,require=0)
        private static boolean abyss$m_21023_(LivingEntity entity,MobEffect effect){return NpcDomainAwareness.hasEffectForAi(entity,effect);}
        @Group(name="abyss$hasNeutralization",min=1)
        @Redirect(method="execute(Lnet/minecraft/world/level/LevelAccessor;DDDLnet/minecraft/world/entity/Entity;)V",
                at=@At(value="INVOKE",target="Lnet/minecraft/world/entity/LivingEntity;hasEffect(Lnet/minecraft/world/effect/MobEffect;)Z",remap=false),remap=false,require=0)
        private static boolean abyss$hasEffect(LivingEntity entity,MobEffect effect){return NpcDomainAwareness.hasEffectForAi(entity,effect);}
    }

    /** Translate the marker for the rest of JC's combat decisions as well. */
    @Mixin(targets="net.mcreator.jujutsucraft.procedures.AIDomainLogicProcedure",remap=false)
    public static class CounterDomain {
        @Group(name="abyss$getNeutralization",min=1)
        @Redirect(method="execute(Lnet/minecraft/world/level/LevelAccessor;DDDLnet/minecraft/world/entity/Entity;)Z",
                at=@At(value="INVOKE",target="Lnet/minecraft/world/entity/LivingEntity;m_21124_(Lnet/minecraft/world/effect/MobEffect;)Lnet/minecraft/world/effect/MobEffectInstance;",remap=false),remap=false,require=0)
        private static MobEffectInstance abyss$m_21124_(LivingEntity entity,MobEffect effect){return NpcDomainAwareness.effectForAi(entity,effect);}
        @Group(name="abyss$getNeutralization",min=1)
        @Redirect(method="execute(Lnet/minecraft/world/level/LevelAccessor;DDDLnet/minecraft/world/entity/Entity;)Z",
                at=@At(value="INVOKE",target="Lnet/minecraft/world/entity/LivingEntity;getEffect(Lnet/minecraft/world/effect/MobEffect;)Lnet/minecraft/world/effect/MobEffectInstance;",remap=false),remap=false,require=0)
        private static MobEffectInstance abyss$getEffect(LivingEntity entity,MobEffect effect){return NpcDomainAwareness.effectForAi(entity,effect);}
        @Group(name="abyss$hasNeutralization",min=1)
        @Redirect(method="execute(Lnet/minecraft/world/level/LevelAccessor;DDDLnet/minecraft/world/entity/Entity;)Z",
                at=@At(value="INVOKE",target="Lnet/minecraft/world/entity/LivingEntity;m_21023_(Lnet/minecraft/world/effect/MobEffect;)Z",remap=false),remap=false,require=0)
        private static boolean abyss$m_21023_(LivingEntity entity,MobEffect effect){return NpcDomainAwareness.hasEffectForAi(entity,effect);}
        @Group(name="abyss$hasNeutralization",min=1)
        @Redirect(method="execute(Lnet/minecraft/world/level/LevelAccessor;DDDLnet/minecraft/world/entity/Entity;)Z",
                at=@At(value="INVOKE",target="Lnet/minecraft/world/entity/LivingEntity;hasEffect(Lnet/minecraft/world/effect/MobEffect;)Z",remap=false),remap=false,require=0)
        private static boolean abyss$hasEffect(LivingEntity entity,MobEffect effect){return NpcDomainAwareness.hasEffectForAi(entity,effect);}
    }
}
