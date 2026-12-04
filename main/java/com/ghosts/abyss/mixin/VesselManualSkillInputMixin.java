package com.ghosts.abyss.mixin;

import com.ghosts.abyss.client.VesselRenderContext;
import com.ghosts.abyss.vessel.VesselPossession;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Block manual JC/JJSK key actions, not the procedures used by AI. */
@Pseudo
@Mixin(targets = {
        "net.mcreator.jujutsucraft.network.KeyChangeTechniqueMessage",
        "net.mcreator.jujutsucraft.network.KeySimpleDomainMessage",
        "net.mcreator.jujutsucraft.network.KeyStartTechniqueMessage",
        "net.mcreator.jujutsucraft.network.KeySwitchCursedTechniqueMessage",
        "net.mcreator.jujutsucraft.network.KeyUseMainSkillMessage",
        "net.mcreator.jujutsucraft.network.KeyReverseCursedTechniqueMessage",
        "net.mcreator.jujutsucraft.network.KeyDomainAmplificationMessage",
        "net.mcreator.jujutsucraft.network.KeyResetTechniqueMessage",
        "net.mcreator.jujutsucraft.network.KeyForwardMessage",
        "net.mcreator.jujutsucraft.network.KeyBackstepMessage",
        "net.mcreator.jujutsucraft.network.KeyAMessage",
        "net.mcreator.jujutsucraft.network.KeyDMessage",
        "net.mcreator.jujutsucraft.network.KeySpaceMessage",
        "net.mcreator.jujutsucrafts.network.KenjakuChangeTechniqueMessage",
        "net.mcreator.jujutsucrafts.network.ExtensionTechniqueMessage"
}, priority = 20000, remap = false)
public abstract class VesselManualSkillInputMixin {
    @Inject(method = "pressAction(Lnet/minecraft/world/entity/player/Player;II)V",
            at = @At("HEAD"), cancellable = true, remap = false)
    private static void abyss$blockPossessedPress(Player player, int type, int pressedms, CallbackInfo ci) {
        if (player == null) {
            ci.cancel();
            return;
        }
        // JC's release handlers clear held flags/effects. Let those clean up.
        if (type != 0) return;
        if (player instanceof ServerPlayer serverPlayer) {
            if (VesselPossession.isActive(serverPlayer)) ci.cancel();
        } else if (player.level().isClientSide) {
            // This branch is only reached on the logical client.
            if (VesselRenderContext.isLocal(player) && VesselRenderContext.isViewing()) {
                ci.cancel();
            }
        }
    }
}
