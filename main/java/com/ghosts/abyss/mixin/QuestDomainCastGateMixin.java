package com.ghosts.abyss.mixin;

import com.ghosts.abyss.quest.QuestDimension;
import net.mcreator.jujutsucraft.network.JujutsucraftModVariables;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = "net.mcreator.jujutsucraft.procedures.StartCursedTechniqueProcedure", remap = false)
public class QuestDomainCastGateMixin {
    @Inject(method = "execute", at = @At("HEAD"), cancellable = true, remap = false)
    private static void abyss$blockQuestDomain(LevelAccessor world, double x, double y, double z,
                                              Entity entity, CallbackInfo ci) {
        if (!(entity instanceof ServerPlayer player) || !QuestDimension.isQuestWorld(player.level())) return;
        var vars = player.getCapability(JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY).orElse(null);
        if (vars != null && vars.PlayerSelectCurseTechnique == 20.0D) {
            player.getPersistentData().putBoolean("PRESS_Z", false);
            player.displayClientMessage(Component.literal("Domain Expansion is unavailable here."), true);
            ci.cancel();
        }
    }
}
