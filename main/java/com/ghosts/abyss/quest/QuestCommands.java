package com.ghosts.abyss.quest;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;

public final class QuestCommands {
    private QuestCommands() {}

    public static void addTo(LiteralArgumentBuilder<CommandSourceStack> root) {
        root.then(Commands.literal("quest")
                .requires(source -> source.hasPermission(2))
                .then(Commands.literal("enter").executes(ctx ->
                        QuestTravel.enterTest(ctx.getSource().getPlayerOrException()) ? 1 : 0))
                .then(Commands.literal("exit").executes(ctx ->
                        QuestTravel.exit(ctx.getSource().getPlayerOrException()) ? 1 : 0)));
    }
}
