package com.ghosts.abyss.client.domain;

import com.ghosts.abyss.domain.expansion.DomainCastWarningNetwork;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Cosmetic outline state only, scoped to the receiving client's current level. */
@Mod.EventBusSubscriber(modid = "abyss", value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class DomainCastGlowClient {
    private static final int TIMEOUT = 12;
    private static final Map<UUID, View> ACTIVE = new HashMap<>();
    private static ClientLevel level;
    private static int clock;

    private record View(int entityId, int color, int refreshed) {}

    private DomainCastGlowClient() {}

    private static void syncLevel(ClientLevel next) {
        if (level == next) return;
        level = next;
        ACTIVE.clear();
        clock = 0;
    }

    public static void receive(DomainCastWarningNetwork.State state) {
        syncLevel(Minecraft.getInstance().level);
        if (level == null || !level.dimension().location().equals(state.dimension())) return;
        if (!state.active()) {
            View old = ACTIVE.get(state.uuid());
            if (old != null && old.entityId == state.entityId()) ACTIVE.remove(state.uuid());
            return;
        }
        ACTIVE.put(state.uuid(), new View(state.entityId(), themeColor(state.domainId()), clock));
    }

    /** -1 means no domain warning; all actual colors are 24-bit RGB. */
    public static int color(Entity entity) {
        if (!(entity instanceof LivingEntity living) || !living.isAlive()
                || level == null || entity.level() != level || level != Minecraft.getInstance().level) return -1;
        View view = ACTIVE.get(entity.getUUID());
        if (view == null || view.entityId != entity.getId() || clock - view.refreshed > TIMEOUT) return -1;
        return view.color;
    }

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        syncLevel(mc.level);
        if (level == null || mc.isPaused()) return;
        clock++;
        ACTIVE.entrySet().removeIf(e -> clock - e.getValue().refreshed > TIMEOUT);
    }

    @SubscribeEvent
    public static void logout(ClientPlayerNetworkEvent.LoggingOut event) {
        ACTIVE.clear();
        syncLevel(null);
    }

    /** Secondary/accent colors from the reference HUD, with Abyss's Ryu blue. */
    private static int themeColor(int domainId) {
        return switch (domainId) {
            case 1, 21 -> 0xFF0000;   // Sukuna
            case 2 -> 0xDDDDFF;   // Gojo
            case 3 -> 0xD4AF37;
            case 4 -> 0xFFAA66;   // Jogo
            case 5 -> 0xFF69B4;   // Yuta
            case 6 -> 0x00FF00;   // Megumi
            case 7, 8 -> 0x00FFFF; // Kashimo, Dagon, Mahito
            case 9, 15 -> 0x8A2BE2;   // Yuki
            case 10 -> 0xFF0000;  // Choso
            case 11 -> 0x00CED1;
            case 12 -> 0x66C2FF;  // Ryu (Abyss beam color)
            case 13, 20 -> 0xFFFF00;
            case 14 -> 0x006400;
            case 16, 19, 27, 29, 39 -> 0xFFD700;
            case 17, 26 -> 0xFF4500;
            case 18 -> 0xFF9999;  // Kenjaku
            case 22 -> 0xA9A9A9;
            case 23 -> 0x8B4513;
            case 24 -> 0xADD8E6;  // Uraume
            case 25 -> 0x9370DB;
            case 28 -> 0xFFFACD;  // Angel
            case 30 -> 0x556B2F;
            case 31 -> 0x87CEEB;
            case 32 -> 0x8D6E63;
            case 33 -> 0x32CD32;
            case 34 -> 0xFF8C00;
            case 35 -> 0x40E0D0;
            case 36 -> 0x87CEFA;
            case 37 -> 0xC0C0C0;
            case 38 -> 0xFFC0CB;  // Uro
            case 40 -> 0x00FF7F;
            case 41 -> 0x9400D3;
            case 43 -> 0x8B4513;
            default -> 0xFFFFFF;
        };
    }
}
