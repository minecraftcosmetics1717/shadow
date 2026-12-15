package com.ghosts.abyss.mixin.heavenlyrestriction;

import com.ghosts.abyss.heavenlyrestriction.HeavenlySkillSet;
import com.ghosts.abyss.combat.CombatProfiles;
import com.ghosts.abyss.vessel.VesselAwakening;
import com.ghosts.abyss.vessel.VesselPossession;
import net.mcreator.jujutsucraft.procedures.KeyChangeTechniqueOnKeyPressedProcedure;
import net.mcreator.jujutsucraft.procedures.TechniqueDecideProcedure;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = KeyChangeTechniqueOnKeyPressedProcedure.class, priority = Integer.MAX_VALUE, remap = false)
public abstract class HeavenlySkillSelectMixin {
    @Inject(method = "execute", at = @At("HEAD"), cancellable = true, remap = false)
    private static void abyss$select(LevelAccessor world, double x, double y, double z, Entity entity, CallbackInfo ci) {
        if (!(entity instanceof Player p) || !HeavenlySkillSet.active(p)) return;
        if (p instanceof ServerPlayer s && s.isAlive() && !s.isSpectator()
                && !VesselPossession.isActive(s) && !VesselAwakening.isAwakening(s)) HeavenlySkillSet.select(s);
        ci.cancel();
    }
    // JC-S also injects at maximum priority on the selector. Handle the actual wheel
    // packet before that shared procedure, while still using TechniqueDecide normally.
    @Mixin(targets = "net.mcreator.jujutsucraft.network.KeyChangeTechniqueMessage", remap = false)
    public static abstract class WheelInput {
        @Inject(method = "pressAction", at = @At("HEAD"), cancellable = true, remap = false)
        private static void abyss$wheel(Player p, int type, int pressedms, CallbackInfo ci) {
            if (type != 0 || !(p instanceof ServerPlayer s) || !HeavenlySkillSet.active(s)) return;
            if (s.isAlive() && !s.isSpectator() && s.level().hasChunkAt(s.blockPosition())
                    && !VesselPossession.isActive(s) && !VesselAwakening.isAwakening(s)) HeavenlySkillSet.select(s);
            ci.cancel();
        }
    }
    /** Defense against add-on selection attempts; never write capability fields here. */
    @Mixin(value = TechniqueDecideProcedure.class, priority = Integer.MAX_VALUE, remap = false)
    public static abstract class Guard {
        @Inject(method = "execute", at = @At("HEAD"), cancellable = true, remap = false)
        private static void abyss$guard(Entity e, boolean passive, boolean physical, double cost,
                                         double ct, double slot, String name, CallbackInfo ci) {
            if (!(e instanceof ServerPlayer p) || !HeavenlySkillSet.active(p) || CombatProfiles.nativeItemCast(p)) return;
            if (ct != HeavenlySkillSet.TECHNIQUE || passive || !physical || cost != 0D
                    || !HeavenlySkillSet.canonical(slot, name)) ci.cancel();
        }
    }
}
