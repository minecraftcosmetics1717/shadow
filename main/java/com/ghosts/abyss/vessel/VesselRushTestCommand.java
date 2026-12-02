package com.ghosts.abyss.vessel;

import com.ghosts.abyss.entity.VesselBodyEntity;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Temporary operator-only command for testing before Enchain is connected. */
@Mod.EventBusSubscriber(modid = "abyss", bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class VesselRushTestCommand {
    private VesselRushTestCommand() {}
    @SubscribeEvent public static void register(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("abyss").requires(s -> s.hasPermission(2))
                .then(Commands.literal("testvesselrush")
                        .then(Commands.argument("owner", EntityArgument.player())
                                .then(Commands.argument("target", EntityArgument.entity()).executes(ctx -> {
                                    ServerPlayer owner = EntityArgument.getPlayer(ctx, "owner");
                                    if (!(EntityArgument.getEntity(ctx, "target") instanceof LivingEntity target)) {
                                        ctx.getSource().sendFailure(Component.literal("Choose a living target.")); return 0;
                                    }
                                    VesselBodyEntity body = owner.serverLevel().getEntitiesOfClass(VesselBodyEntity.class,
                                            owner.getBoundingBox().inflate(32D), b -> VesselPossession.ownsBody(owner, b))
                                            .stream().findFirst().orElse(null);
                                    if (body == null || !VesselRush.start(body, target, true)) {
                                        ctx.getSource().sendFailure(Component.literal("Rush needs an idle active vessel and a valid visible target within 12 blocks.")); return 0;
                                    }
                                    ctx.getSource().sendSuccess(() -> Component.literal("Scripted vessel Rush started."), false);
                                    return 1;
                                })))));
    }
}
