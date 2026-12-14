package com.ghosts.abyss.movement;

import com.ghosts.abyss.reinforcement.ReinforcementData;
import com.ghosts.abyss.reinforcement.ReinforcementNetwork;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = "abyss", bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class MovementReinforcementCommands {
    private MovementReinforcementCommands() {}
    @SubscribeEvent public static void register(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("abyssreinforcement")
                .requires(source -> source.hasPermission(2))
                .then(Commands.literal("speed")
                        .then(Commands.argument("level", IntegerArgumentType.integer(0, MovementReinforcement.MAX_SPEED_LEVEL))
                                .executes(ctx -> {
                                    var player = ctx.getSource().getPlayerOrException();
                                    int level = IntegerArgumentType.getInteger(ctx, "level");
                                    MovementReinforcement.setLevel(player, level);
                                    ReinforcementNetwork.sync(player);
                                    ctx.getSource().sendSuccess(() -> Component.literal("Test reinforcement speed level: " + level), false);
                                    MovementReinforcement.feedback(player);
                                    return 1;
                                })))
                .then(Commands.literal("points")
                        .then(Commands.argument("amount", IntegerArgumentType.integer(1, ReinforcementData.MAX_POINTS))
                                .executes(ctx -> {
                                    var player = ctx.getSource().getPlayerOrException();
                                    ReinforcementData.grantPoints(player, IntegerArgumentType.getInteger(ctx,"amount"));
                                    ctx.getSource().sendSuccess(() -> Component.literal("Reinforcement points: " + ReinforcementData.points(player)), false);
                                    return 1;
                                }))));
    }
}
