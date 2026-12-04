package com.ghosts.abyss.blood;

import net.mcreator.jujutsucraft.init.JujutsucraftModMobEffects;
import net.mcreator.jujutsucraft.network.JujutsucraftModVariables;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Reuses JC's existing Flowing Red Scale effect, including its attribute
 * cleanup on removal. No separate status effect is registered. */
@Mod.EventBusSubscriber(modid = "abyss", bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class FlowingRedScaleDrain {
    public static final double CE_PER_SECOND = 20.0D;
    private static final double CE_PER_TICK = CE_PER_SECOND / 20.0D;

    private FlowingRedScaleDrain() {}

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END
                || !(event.player instanceof ServerPlayer player)
                || !player.isAlive() || player.isCreative() || player.isSpectator()) return;

        var effect = JujutsucraftModMobEffects.DEATH_PAINTING_BLOOD.get();
        var active = player.getEffect(effect);
        // The zero-amplifier native blood-poison effect is not Red Scale.
        if (active == null || active.getAmplifier() <= 0) return;

        var vars = player.getCapability(JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY).orElse(null);
        if (vars == null || (vars.PlayerCurseTechnique != 10D
                && vars.PlayerCurseTechnique2 != 10D)) return;

        // Match RCT Burnout's CE accounting: include pending gains/costs.
        double available = Math.max(0D, vars.PlayerCursePower + vars.PlayerCursePowerChange);
        double payment = Math.min(available, CE_PER_TICK);
        if (payment > 0D) {
            vars.PlayerCursePowerChange -= payment;
            vars.syncPlayerVariables(player);
        }
        if (available <= CE_PER_TICK) {
            player.removeEffect(effect);
        }
    }
}
