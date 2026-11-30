package com.ghosts.abyss.quest;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = "abyss", bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class SewerInteractionEvents {
    private static final String BREATHING_SEEN = "abyss_sewer_breathing_seen";

    private SewerInteractionEvents() {}

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onRightClick(PlayerInteractEvent.RightClickBlock event) {
        if (!QuestDimension.isQuestWorld(event.getLevel())) return;
        var pos = event.getPos();
        var state = event.getLevel().getBlockState(pos);
        boolean exit = state.is(Blocks.LADDER) && SewerLocation.isExit(pos);
        boolean breathing = state.is(Blocks.BLUE_TERRACOTTA) && SewerLocation.isBreathingWall(pos);
        boolean mahito = state.is(Blocks.BLACK_CONCRETE) && SewerLocation.isMahitoWall(pos);
        if (!exit && !breathing && !mahito) return;

        // Consume the interaction before the held item can place a block or do
        // something else. Run dialogue/travel only on the server, once per click.
        event.setCancellationResult(InteractionResult.SUCCESS);
        event.setCanceled(true);
        if (event.getHand() != InteractionHand.MAIN_HAND
                || !(event.getEntity() instanceof ServerPlayer player)
                || !player.isAlive() || player.isSpectator()) return;

        if (exit) {
            MahitoDialogue.cancel(player);
            QuestTravel.exit(player);
            return;
        }
        if (breathing) {
            var persisted = player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
            if (persisted.getBoolean(BREATHING_SEEN)) return;
            persisted.putBoolean(BREATHING_SEEN, true);
            player.getPersistentData().put(Player.PERSISTED_NBT_TAG, persisted);
            player.sendSystemMessage(Component.literal("Whatever it is, it's breathing...")
                    .withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
            return;
        }
        MahitoDialogue.interact(player, pos);
    }
}
