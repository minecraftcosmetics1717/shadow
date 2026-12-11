package com.ghosts.abyss.mixin;

import com.ghosts.abyss.ability.AbilityScanHandler;
import com.ghosts.abyss.angel.JacobsTrumpet;
import net.mcreator.jujutsucraft.network.JujutsucraftModVariables;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Keep JC's NPC and copied-skill paths intact. The direct Angel selection becomes an item summon. */
@Mixin(targets = "net.mcreator.jujutsucraft.procedures.StartCursedTechniqueProcedure", priority = 900, remap = false)
public abstract class JacobsTrumpetMixins {
    @Inject(method = "execute", at = @At("HEAD"), cancellable = true, remap = false)
    private static void abyss$trumpetStart(LevelAccessor world, double x, double y, double z, Entity entity, CallbackInfo ci) {
        if (!(entity instanceof ServerPlayer p)) return;
        if (JacobsTrumpet.active(p)) { ci.cancel(); return; }
        if (!JacobsTrumpet.selected(p)) return;
        var tag = p.getMainHandItem().getTag();
        if (tag != null && tag.getBoolean("used_item")) return;
        JacobsTrumpet.summon(p);
        ci.cancel();
    }
    @Mixin(targets = "net.mcreator.jujutsucraft.procedures.ChangeTechniqueTestProcedure", remap = false)
    public static abstract class Selection {
        @Inject(method = "execute", at = @At("HEAD"), cancellable = true, remap = false)
        private static void abyss$hideWhileSummoned(LevelAccessor w, double x, double y, double z, Entity entity, double ct, double slot, CallbackInfoReturnable<Boolean> cir) {
            if (entity instanceof ServerPlayer p && ct == 28D && slot == 15D
                    && !AbilityScanHandler.isPermissive() && JacobsTrumpet.hasTrumpet(p)) cir.setReturnValue(true);
        }
    }
    @Mixin(targets = "net.mcreator.jujutsucraft.procedures.TechniqueDecideProcedure", remap = false)
    public static abstract class Cost {
        @Inject(method = "execute", at = @At("RETURN"), remap = false)
        private static void abyss$showFreeSummon(Entity entity, boolean passive, boolean physical, double cost, double ct, double slot, String name, CallbackInfo ci) {
            if (!(entity instanceof ServerPlayer p) || ct != 28D || slot != 15D
                    || AbilityScanHandler.isPermissive() || !JacobsTrumpet.angelSelected(p)) return;
            p.getCapability(JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY).ifPresent(v -> {
                v.PlayerSelectCurseTechniqueCost = 0D;
                v.PlayerSelectCurseTechniqueCostOrgin = 0D;
                v.syncPlayerVariables(p);
            });
        }
    }
}
