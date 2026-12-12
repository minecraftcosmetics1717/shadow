package com.ghosts.abyss.mixin;

import com.ghosts.abyss.progression.GojoProgression;
import com.ghosts.abyss.rct.AutomaticRct;
import net.mcreator.jujutsucraft.network.JujutsucraftModVariables;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "net.mcreator.jujutsucraft.procedures.WhenPlayerActiveTickInfinityProcedure", remap = false)
public abstract class ManualInfinityMixin {
    @Inject(method = "execute", at = @At("HEAD"), cancellable = true, remap = false)
    private static void abyss$manualUpkeep(Entity entity, CallbackInfo ci) {
        if (entity instanceof ServerPlayer p && !AutomaticRct.allowRefresh(p)) ci.cancel();
    }

    @Mixin(targets = "net.mcreator.jujutsucraft.procedures.InfinityProcedure", remap = false)
    public static abstract class Toggle {
        @Inject(method = "execute", at = @At("RETURN"), remap = false)
        private static void abyss$stopOrValidate(LevelAccessor world, double x, double y, double z, Entity entity, CallbackInfo ci) {
            if (!(entity instanceof ServerPlayer p) || !GojoProgression.isGojo(p)) return;
            if (!p.getPersistentData().getBoolean("infinity") || !AutomaticRct.infinityUnlocked(p)) {
                AutomaticRct.deactivate(p, false);
            }
        }
    }

    @Mixin(targets = "net.mcreator.jujutsucraft.procedures.TechniqueDecideProcedure", remap = false)
    public static abstract class Display {
        @Inject(method = "execute", at = @At("RETURN"), remap = false)
        private static void abyss$manualName(Entity entity, boolean passive, boolean physical, double cost,
                                            double ct, double select, String name, CallbackInfo ci) {
            if (!(entity instanceof ServerPlayer p) || ct != 2D || select != 5D || !GojoProgression.isGojo(p)) return;
            p.getCapability(JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY).ifPresent(v -> {
                String label = AutomaticRct.infinityName(p);
                if (!label.equals(v.PlayerSelectCurseTechniqueName)) {
                    v.PlayerSelectCurseTechniqueName = label;
                    v.syncPlayerVariables(p);
                }
            });
        }
    }
}
