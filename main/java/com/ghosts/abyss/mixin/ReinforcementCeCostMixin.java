package com.ghosts.abyss.mixin;

import com.ghosts.abyss.reinforcement.CeEfficiency;
import net.mcreator.jujutsucraft.network.JujutsucraftModVariables;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.common.util.NonNullConsumer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.LevelAccessor;
import net.minecraftforge.event.TickEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Specific verified payment sites only. No global tick-balance rewrite. */
public final class ReinforcementCeCostMixin {
    private ReinforcementCeCostMixin() {}

    @Mixin(targets="net.mcreator.jujutsucraft.procedures.InfinityActiveTickProcedure", remap=false)
    public static class NativeInfinity {
        @Redirect(method="execute(Lnet/minecraft/world/level/LevelAccessor;Lnet/minecraft/world/entity/Entity;)V",
                at=@At(value="FIELD", target="Lnet/mcreator/jujutsucraft/network/JujutsucraftModVariables$PlayerVariables;PlayerCursePowerChange:D", opcode=181), remap=false)
        private static void abyss$infinity(JujutsucraftModVariables.PlayerVariables vars, double updated,
                                           LevelAccessor world, Entity entity) {
            vars.PlayerCursePowerChange += CeEfficiency.change(entity, updated - vars.PlayerCursePowerChange);
        }
    }

    @Mixin(targets="net.mcreator.jujutsucraft.procedures.KeySimpleDomainOnKeyPressedProcedure", remap=false)
    public static class NativeSimpleDomain {
        // Base cost, before JC's own Six Eyes rounding. GroundedSimpleDomainMixin still validates activation.
        @ModifyConstant(method="execute(Lnet/minecraft/world/level/LevelAccessor;DDDLnet/minecraft/world/entity/Entity;)V",
                constant=@Constant(doubleValue=50D, ordinal=0), remap=false, require=1)
        private static double abyss$cost(double value, LevelAccessor world, double x, double y, double z, Entity entity) {
            return CeEfficiency.cost(entity, value);
        }
    }

    @Mixin(targets="com.ghosts.abyss.gojo.ControlledBlueManager", remap=false)
    public static class Blue {
        @ModifyConstant(method="consumeEnergy(Lnet/minecraft/server/level/ServerPlayer;)Z",
                constant=@Constant(doubleValue=1D), remap=false, require=2)
        private static double abyss$cost(double value, ServerPlayer p) { return CeEfficiency.cost(p,value); }
    }

    @Mixin(targets="com.ghosts.abyss.gojo.ControlledRedManager", remap=false)
    public static class Red {
        @ModifyConstant(method="consumeEnergy(Lnet/minecraft/server/level/ServerPlayer;)Z",
                constant=@Constant(doubleValue=5D), remap=false, require=2)
        private static double abyss$cost(double value, ServerPlayer p) { return CeEfficiency.cost(p,value); }
    }

    @Mixin(targets="com.ghosts.abyss.blood.AbyssPiercingBlood", remap=false)
    public static class PiercingBlood {
        @ModifyVariable(method={"hasEnergy(Lnet/minecraft/server/level/ServerPlayer;D)Z", "consumeEnergy(Lnet/minecraft/server/level/ServerPlayer;D)Z"},
                at=@At("HEAD"), argsOnly=true, ordinal=0, remap=false, require=2)
        private static double abyss$cost(double value, ServerPlayer p, double original) { return CeEfficiency.cost(p,value); }
    }

    @Mixin(targets="com.ghosts.abyss.domain.core.AbyssDomainCast", remap=false)
    public static class Domain {
        @ModifyConstant(method="payDomainActivationCost(Lnet/minecraft/world/entity/LivingEntity;)Z",
                constant=@Constant(doubleValue=1250D), remap=false, require=2)
        private static double abyss$cost(double value, LivingEntity entity) { return CeEfficiency.cost(entity,value); }
    }

    @Mixin(targets="com.ghosts.abyss.blood.FlowingRedScaleDrain", remap=false)
    public static class RedScale {
        @ModifyConstant(method="onPlayerTick(Lnet/minecraftforge/event/TickEvent$PlayerTickEvent;)V",
                constant=@Constant(doubleValue=1D), remap=false, require=2)
        private static double abyss$cost(double value, TickEvent.PlayerTickEvent event) { return CeEfficiency.cost(event.player,value); }
    }

    @Mixin(targets="com.ghosts.abyss.rct.AutomaticRct", remap=false)
    public static class AutomaticRct {
        @ModifyConstant(method="allowRefresh(Lnet/minecraft/server/level/ServerPlayer;)Z",
                constant=@Constant(doubleValue=10D), remap=false, require=2)
        private static double abyss$infinity(double value, ServerPlayer p) { return CeEfficiency.cost(p,value); }
        @ModifyConstant(method="healAutomatically(Lnet/minecraft/server/level/ServerPlayer;)V",
                constant=@Constant(doubleValue=10D), remap=false, require=1)
        private static double abyss$healing(double value, ServerPlayer p) { return CeEfficiency.cost(p,value); }
    }

    @Mixin(targets="net.mcreator.jujutsucraft.procedures.ReverseCursedTechniqueOnEffectActiveTickProcedure", remap=false)
    public static class NativeRct {
        @Redirect(method="execute(Lnet/minecraft/world/level/LevelAccessor;DDDLnet/minecraft/world/entity/Entity;)V",
                at=@At(value="INVOKE", target="Lnet/minecraftforge/common/util/LazyOptional;ifPresent(Lnet/minecraftforge/common/util/NonNullConsumer;)V"), remap=false)
        private static void abyss$rct(LazyOptional<JujutsucraftModVariables.PlayerVariables> optional,
                NonNullConsumer<? super JujutsucraftModVariables.PlayerVariables> original,
                LevelAccessor world, double x, double y, double z, Entity entity) {
            optional.ifPresent(v -> {
                double before = v.PlayerCursePowerChange;
                original.accept(v);
                v.PlayerCursePowerChange = before + CeEfficiency.change(entity, v.PlayerCursePowerChange-before);
            });
        }
    }

    @Mixin(targets="net.mcreator.jujutsucraft.procedures.FallingBlossomEmotionOnEffectActiveTickProcedure", remap=false)
    public static class NativeFbe {
        @Redirect(method="execute(Lnet/minecraft/world/level/LevelAccessor;Lnet/minecraft/world/entity/Entity;)V",
                at=@At(value="INVOKE", target="Lnet/minecraftforge/common/util/LazyOptional;ifPresent(Lnet/minecraftforge/common/util/NonNullConsumer;)V"), remap=false)
        private static void abyss$fbe(LazyOptional<JujutsucraftModVariables.PlayerVariables> optional,
                NonNullConsumer<? super JujutsucraftModVariables.PlayerVariables> original,
                LevelAccessor world, Entity entity) {
            optional.ifPresent(v -> {
                double before = v.PlayerCursePowerChange;
                original.accept(v);
                v.PlayerCursePowerChange = before + CeEfficiency.change(entity, v.PlayerCursePowerChange-before);
            });
        }
    }
}
