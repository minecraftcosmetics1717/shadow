package com.ghosts.abyss.mixin;

import com.ghosts.abyss.tenshadows.NueOwnerFlightGoal;
import net.mcreator.jujutsucraft.entity.NueEntity;
import net.mcreator.jujutsucraft.procedures.GetHeightFromGroundProcedure;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(NueEntity.class)
public abstract class NueAutonomousFlightMixin extends Monster {
    protected NueAutonomousFlightMixin(EntityType<? extends Monster> type, Level level) { super(type, level); }

    @Inject(method = "registerGoals()V", at = @At("TAIL"))
    private void abyss$addOwnerFlight(CallbackInfo ci) {
        goalSelector.addGoal(0, new NueOwnerFlightGoal((NueEntity)(Object)this));
    }

    @Mixin(targets = "net.mcreator.jujutsucraft.procedures.AINueProcedure", priority = 20000, remap = false)
    public static abstract class IdleAltitude {
        @Redirect(method = "execute(Lnet/minecraft/world/level/LevelAccessor;DDDLnet/minecraft/world/entity/Entity;)V",
                at = @At(value = "INVOKE", target = "Lnet/mcreator/jujutsucraft/procedures/GetHeightFromGroundProcedure;execute(Lnet/minecraft/world/level/LevelAccessor;Lnet/minecraft/world/entity/Entity;)D"),
                remap = false, require = 2)
        private static double abyss$ownerRelativeAltitude(LevelAccessor world, Entity entity) {
            if (entity instanceof NueEntity nue && NueOwnerFlightGoal.shouldFollow(nue)) return 6D;
            return GetHeightFromGroundProcedure.execute(world, entity);
        }
    }
}
