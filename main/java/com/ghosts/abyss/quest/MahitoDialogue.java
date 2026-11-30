package com.ghosts.abyss.quest;

import com.ghosts.abyss.item.TechniqueImprintItem;
import com.ghosts.abyss.technique.TechniqueTransferService;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Private, server-authoritative dialogue for the sewer encounter. */
@Mod.EventBusSubscriber(modid = "abyss", bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class MahitoDialogue {
    private static final String INTRO_SEEN = "abyss_sewer_mahito_intro_seen";
    private static final String CHOICE_COMMAND = "abyss_sewer_choice";
    private static final int LINE_TICKS = 60; // Three seconds at 20 TPS.
    private static final int OFFER_TICKS = 20 * 60;
    private static final double MAX_DISTANCE_SQ = 7.0D * 7.0D;

    private static final String[] INTRO = {
            "You know, most humans would usually avoid places that smell *this* bad.",
            "Hold on. Your refinement of cursed energy is above average. Say, are you a sorcerer?",
            "Guess it doesn't really matter.",
            "Would you mind aiding me with a little project of mine?",
            "Have you ever wondered about the possibility of removing one's own cursed technique in place for a new technique?",
            "Techniques are engraved in the prefrontal cortex. Normally, you can't just mess with the brain.",
            "But what if I told you I can? Bring me some items of interest back and I can potentially help us both out."
    };
    private static final String[] OFFER = {
            "I'm a little surprised. You actually found something that benefits us both",
            "Reach out your hand and I'll get to reshaping you"
    };
    private static final String[] SUCCESS = {
            "That should do it. Go on, test out your new abilities",
            "I have a feeling we'll meet again."
    };
    private static final String[] REMINDER = {
            "Back already? Surely you haven't forgotten what I asked for"
    };

    private enum Stage { INTRO, OFFER, CHOICE, SUCCESS, REMINDER }

    // Transient sessions are deliberately never saved to disk. Progress is saved separately.
    private static final Map<UUID, Session> SESSIONS = new HashMap<>();

    private static final class Session {
        final ServerPlayer player;
        final BlockPos wall;
        final String[] lines;
        final ItemStack imprint;
        final int slot;
        final String token = UUID.randomUUID().toString();
        Stage stage;
        int nextLine;
        long nextAt;

        Session(ServerPlayer player, BlockPos wall, Stage stage, String[] lines,
                ItemStack imprint, long now) {
            this.player = player;
            this.wall = wall.immutable();
            this.stage = stage;
            this.lines = lines;
            this.imprint = imprint.copy();
            this.slot = player.getInventory().selected;
            this.nextAt = now;
        }
    }

    private MahitoDialogue() {}

    public static void interact(ServerPlayer player, BlockPos wall) {
        if (!validWall(player, wall)) return;
        UUID id = player.getUUID();
        Session active = SESSIONS.get(id);
        if (active != null) {
            if (active.player == player && validSession(active)) return;
            SESSIONS.remove(id);
        }
        long now = now(player);
        if (!hasSeenIntro(player)) {
            start(player, wall, Stage.INTRO, INTRO, ItemStack.EMPTY, now);
            return;
        }
        ItemStack held = player.getMainHandItem();
        if (!held.isEmpty() && held.getItem() instanceof TechniqueImprintItem) {
            start(player, wall, Stage.OFFER, OFFER, held, now);
        } else {
            start(player, wall, Stage.REMINDER, REMINDER, ItemStack.EMPTY, now);
        }
    }

    private static void start(ServerPlayer player, BlockPos wall, Stage stage,
                              String[] lines, ItemStack imprint, long now) {
        Session session = new Session(player, wall, stage, lines, imprint, now);
        SESSIONS.put(player.getUUID(), session);
        advance(session, now); // First line immediately; the rest are timed.
    }

    private static long now(ServerPlayer player) {
        return player.server.overworld().getGameTime();
    }

    private static boolean validWall(ServerPlayer player, BlockPos wall) {
        return player.isAlive() && !player.isSpectator()
                && QuestDimension.isQuestWorld(player.level())
                && SewerLocation.isMahitoWall(wall)
                && player.getEyePosition().distanceToSqr(Vec3.atCenterOf(wall)) <= MAX_DISTANCE_SQ
                && player.level().getBlockState(wall).is(Blocks.BLACK_CONCRETE);
    }

    private static boolean validSession(Session session) {
        if (!validWall(session.player, session.wall)) return false;
        if (session.stage == Stage.OFFER || session.stage == Stage.CHOICE) {
            return session.player.getInventory().selected == session.slot
                    && ItemStack.matches(session.imprint, session.player.getMainHandItem())
                    && (session.stage != Stage.CHOICE || now(session.player) < session.nextAt);
        }
        return true;
    }

    private static boolean hasSeenIntro(ServerPlayer player) {
        return player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG)
                .getBoolean(INTRO_SEEN);
    }

    private static void markIntroSeen(ServerPlayer player) {
        CompoundTag persisted = player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
        persisted.putBoolean(INTRO_SEEN, true);
        player.getPersistentData().put(Player.PERSISTED_NBT_TAG, persisted);
    }

    private static void speak(ServerPlayer player, String line) {
        MutableComponent message = Component.literal("???: ").withStyle(ChatFormatting.DARK_PURPLE);
        // The approved first line emphasizes "this"; render it in italics,
        // rather than displaying literal Markdown asterisks in Minecraft chat.
        int begin = line.indexOf('*');
        int end = begin < 0 ? -1 : line.indexOf('*', begin + 1);
        if (begin >= 0 && end > begin) {
            message.append(Component.literal(line.substring(0, begin)).withStyle(ChatFormatting.WHITE));
            message.append(Component.literal(line.substring(begin + 1, end))
                    .withStyle(ChatFormatting.WHITE, ChatFormatting.ITALIC));
            message.append(Component.literal(line.substring(end + 1)).withStyle(ChatFormatting.WHITE));
        } else {
            message.append(Component.literal(line).withStyle(ChatFormatting.WHITE));
        }
        player.sendSystemMessage(message);
    }

    private static void advance(Session session, long now) {
        if (now < session.nextAt) return;
        ServerPlayer player = session.player;
        if (session.stage == Stage.CHOICE) {
            cancel(player);
            return;
        }
        if (session.nextLine < session.lines.length) {
            speak(player, session.lines[session.nextLine++]);
            session.nextAt = now + LINE_TICKS;
            if (session.stage == Stage.INTRO && session.nextLine == session.lines.length) {
                markIntroSeen(player);
            }
            return;
        }
        if (session.stage == Stage.OFFER) {
            session.stage = Stage.CHOICE;
            session.nextAt = now + OFFER_TICKS;
            showChoices(session);
        } else {
            cancel(player);
        }
    }

    private static void showChoices(Session session) {
        MutableComponent reach = Component.literal("[Reach Out]").withStyle(style -> style
                .withColor(ChatFormatting.GREEN)
                .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND,
                        "/" + CHOICE_COMMAND + " reach " + session.token)));
        MutableComponent decline = Component.literal("[Decline]").withStyle(style -> style
                .withColor(ChatFormatting.RED)
                .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND,
                        "/" + CHOICE_COMMAND + " decline " + session.token)));
        session.player.sendSystemMessage(Component.empty().append(reach)
                .append(Component.literal("  ")).append(decline));
    }

    // This is a separate public command, not a subcommand of operator-only /abyss.
    // A token alone is not authorization: check the actual player and live session.
    @SubscribeEvent
    public static void registerChoices(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal(CHOICE_COMMAND)
                .then(Commands.literal("reach")
                        .then(Commands.argument("token", StringArgumentType.word())
                                .executes(ctx -> ctx.getSource().getEntity() instanceof ServerPlayer player
                                        ? choose(player, StringArgumentType.getString(ctx, "token"), true) : 0)))
                .then(Commands.literal("decline")
                        .then(Commands.argument("token", StringArgumentType.word())
                                .executes(ctx -> ctx.getSource().getEntity() instanceof ServerPlayer player
                                        ? choose(player, StringArgumentType.getString(ctx, "token"), false) : 0))));
    }

    private static int choose(ServerPlayer player, String token, boolean accept) {
        Session session = SESSIONS.get(player.getUUID());
        if (session == null || session.player != player || session.stage != Stage.CHOICE
                || !session.token.equals(token)) {
            if (accept) player.sendSystemMessage(Component.literal("That offer is no longer available.")
                    .withStyle(ChatFormatting.GRAY));
            return 0;
        }
        // Consume this offer before invoking any transfer code. Even a failed
        // transfer requires a new interaction, and old chat buttons cannot replay it.
        cancel(player);
        if (!accept) return 1; // No dialogue and no inventory changes on decline.
        if (!validSession(session)) {
            player.sendSystemMessage(Component.literal("That offer is no longer available.")
                    .withStyle(ChatFormatting.GRAY));
            return 0;
        }
        TechniqueTransferService.Result result = TechniqueTransferService.transferHeldImprint(player);
        if (!result.success()) {
            player.sendSystemMessage(result.message().copy().withStyle(ChatFormatting.RED));
            return 0;
        }
        // Existing service consumes the imprint exactly once on success.
        start(player, session.wall, Stage.SUCCESS, SUCCESS, ItemStack.EMPTY, now(player));
        return 1;
    }

    public static void cancel(ServerPlayer player) {
        Session session = SESSIONS.get(player.getUUID());
        if (session != null && session.player == player) SESSIONS.remove(player.getUUID());
    }

    @SubscribeEvent
    public static void tick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)) return;
        Session session = SESSIONS.get(player.getUUID());
        if (session == null) return;
        if (session.player != player || !validSession(session)) {
            SESSIONS.remove(player.getUUID());
            return;
        }
        advance(session, now(player));
    }

    @SubscribeEvent
    public static void logout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) cancel(player);
    }

    @SubscribeEvent
    public static void dimensionChange(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) cancel(player);
    }

    @SubscribeEvent
    public static void clone(PlayerEvent.Clone event) {
        SESSIONS.remove(event.getOriginal().getUUID());
    }
}
