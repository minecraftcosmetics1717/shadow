package com.ghosts.abyss.client.combat;

import com.ghosts.abyss.combat.CombatNetwork;
import com.ghosts.abyss.combat.CombatProfiles;
import dev.kosmx.playerAnim.api.firstPerson.FirstPersonConfiguration;
import dev.kosmx.playerAnim.api.firstPerson.FirstPersonMode;
import dev.kosmx.playerAnim.api.layered.IAnimation;
import dev.kosmx.playerAnim.api.layered.KeyframeAnimationPlayer;
import dev.kosmx.playerAnim.api.layered.ModifierLayer;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationAccess;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationRegistry;
import net.bettercombat.client.BetterCombatClient;
import net.bettercombat.client.animation.AnimationRegistry;
import net.bettercombat.client.animation.PlayerAttackAnimatable;
import net.bettercombat.logic.AnimatedHand;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundSource;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.client.event.MovementInputUpdateEvent;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import static com.ghosts.abyss.combat.CombatNetwork.*;

/** Stage 1 input and visual presentation. Only the server starts combat animations. */
@Mod.EventBusSubscriber(modid = "abyss", bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class CombatAnimationPreview {
    private static final String BLOCK_ANIMATION = "combat_block_preview";
    private static boolean enabled, captured, queued, bcCaptured, savedBcEnabled;
    private static boolean lastEnabled, lastHeld, lastBlock;
    private static int heartbeat;
    private static LocalPlayer owner;
    private static ClientLevel level;
    private static final Map<UUID, VisualState> VISUALS = new HashMap<>();
    private CombatAnimationPreview() {}
    private static final class VisualState {
        final AbstractClientPlayer player;
        boolean blocking, swing, firstPerson, classicWeapon;
        KeyframeAnimationPlayer blockPlayback;
        VisualState(AbstractClientPlayer player) { this.player = player; }
    }

    private static boolean eligible(Minecraft mc) {
        return enabled && mc.screen == null && mc.level != null && CombatProfiles.eligible(mc.player);
    }
    private static void suspendNativeBetterCombat() {
        if (!bcCaptured) {
            if (BetterCombatClient.config == null) return;
            savedBcEnabled = BetterCombatClient.ENABLED;
            bcCaptured = true;
        }
        BetterCombatClient.ENABLED = false;
    }
    private static void restoreNativeBetterCombat() {
        if (bcCaptured) BetterCombatClient.ENABLED = savedBcEnabled;
        bcCaptured = false;
    }
    /** Retain the V2 Start Technique mixin and its complete press/release capture. */
    public static boolean handleTechniqueKey(boolean down, boolean nativeWasDown) {
        if (captured) {
            if (!down) captured = false;
            return true;
        }
        if (!down || nativeWasDown || !eligible(Minecraft.getInstance())) return false;
        captured = true;
        if (!CombatAnimationSetup.BLOCK.isDown()) queued = true;
        return true;
    }
    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        if (owner != mc.player || level != mc.level) {
            // New player/world: discard held inputs and all old entity animations.
            clearVisuals();
            restoreNativeBetterCombat();
            owner = mc.player; level = mc.level;
            enabled = captured = queued = lastEnabled = lastHeld = lastBlock = false;
            heartbeat = 0;
        }
        if (owner == null || level == null || mc.getConnection() == null) return;
        while (CombatAnimationSetup.PREVIEW.consumeClick()) {
            if (mc.screen != null) continue;
            enabled = !enabled;
            queued = false;
            if (enabled) suspendNativeBetterCombat(); else restoreNativeBetterCombat();
            owner.displayClientMessage(Component.literal("Abyss combat foundation: "
                    + (enabled ? "ON (combat test)" : "OFF")), true);
        }
        if (enabled) suspendNativeBetterCombat();
        boolean valid = eligible(mc);
        boolean block = valid && CombatAnimationSetup.BLOCK.isDown();
        boolean held = valid && captured && !block;
        boolean tap = valid && queued && !block;
        // Heartbeat prevents a stuck block/hold if a client changes screen or disconnects.
        if (enabled != lastEnabled || held != lastHeld || block != lastBlock || tap
                || (enabled && ++heartbeat >= 10)) {
            CombatNetwork.CHANNEL.sendToServer(new CombatNetwork.Input(enabled, held, block, tap));
            lastEnabled = enabled; lastHeld = held; lastBlock = block; heartbeat = 0;
        }
        queued = false;
        VISUALS.entrySet().removeIf(entry -> {
            VisualState v = entry.getValue();
            if (level.getEntity(v.player.getId()) != v.player || !v.player.isAlive()) {
                stop(v, true); return true;
            }
            if (v.blocking && v.player == owner && (v.firstPerson != mc.options.getCameraType().isFirstPerson()
                    || v.classicWeapon != (mc.options.getCameraType().isFirstPerson()
                    && !owner.getMainHandItem().isEmpty()))) {
                int tick = v.blockPlayback == null ? 0 : v.blockPlayback.getTick();
                playBlock(v, tick);
            }
            return false;
        });
    }
    @SubscribeEvent
    public static void onMovementInput(MovementInputUpdateEvent event) {
        if (event.getEntity() != owner || owner == null) return;
        VisualState v = VISUALS.get(owner.getUUID());
        // The server's movement-speed attribute is the slowdown; don't multiply it again here.
        if (v != null && v.blocking) owner.setSprinting(false);
    }
    @SubscribeEvent
    public static void logout(ClientPlayerNetworkEvent.LoggingOut event) {
        clearVisuals(); restoreNativeBetterCombat();
        owner = null; level = null;
        enabled = captured = queued = lastEnabled = lastHeld = lastBlock = false;
    }

    public static void receive(CombatNetwork.Visual m) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        if (!(mc.level.getEntity(m.entityId()) instanceof AbstractClientPlayer p)
                || !p.getUUID().equals(m.uuid())) return;
        if (m.kind() == SOUND) {
            CombatSwingEffects.spawn(p, m);
            playSound(p, m);
            return;
        }
        VisualState v = VISUALS.computeIfAbsent(p.getUUID(), id -> new VisualState(p));
        if (v.player != p) {
            stop(v, true); v = new VisualState(p); VISUALS.put(p.getUUID(), v);
        }
        switch (m.kind()) {
            case SWING -> {
                clearBlock(v);
                String name = CombatProfiles.animation(m.type(), m.index());
                if (p instanceof PlayerAttackAnimatable animator && AnimationRegistry.animations.containsKey(name)) {
                    animator.playAttackAnimation(name, m.offHand() ? AnimatedHand.OFF_HAND : AnimatedHand.MAIN_HAND,
                            m.length(), m.upswing());
                    v.swing = true;
                }
            }
            case BLOCK -> {
                if (v.swing && p instanceof PlayerAttackAnimatable animator) animator.stopAttackAnimation(2F);
                v.swing = false;
                if (!v.blocking) playBlock(v, 0);
            }
            case IDLE -> clearBlock(v); // Don't cut off BC's authored follow-through.
            case CANCEL -> stop(v, true);
            default -> { }
        }
    }
    private static void playSound(AbstractClientPlayer p, CombatNetwork.Visual m) {
        var sound = ForgeRegistries.SOUND_EVENTS.getValue(new ResourceLocation("bettercombat", CombatProfiles.sound(m.type())));
        if (sound == null || BetterCombatClient.config == null) return;
        float volume = BetterCombatClient.config.weaponSwingSoundVolume / 100F;
        p.level().playLocalSound(p.getX(), p.getY(), p.getZ(), sound, SoundSource.PLAYERS, volume, m.pitch(), false);
    }
    @SuppressWarnings("unchecked")
    private static ModifierLayer<IAnimation> layer(AbstractClientPlayer p) {
        var data = PlayerAnimationAccess.getPlayerAssociatedData(p).get(CombatAnimationSetup.LAYER);
        return data instanceof ModifierLayer<?> ? (ModifierLayer<IAnimation>)data : null;
    }
    private static void playBlock(VisualState v, int tick) {
        Minecraft mc = Minecraft.getInstance();
        boolean firstPerson = v.player == mc.player && mc.options.getCameraType().isFirstPerson();
        boolean classicWeapon = firstPerson && !v.player.getMainHandItem().isEmpty();
        var l = layer(v.player);
        // Keep the normal model pose for weapon blocks. The classic first-person
        // item renderer is independent of PlayerAnimator's first-person pass.
        var animation = PlayerAnimationRegistry.getAnimation(new ResourceLocation("abyss",
                firstPerson && !classicWeapon ? BLOCK_ANIMATION + "_fp" : BLOCK_ANIMATION));
        if (l == null || animation == null) return;
        var next = new KeyframeAnimationPlayer(animation, Math.max(0, tick));
        if (firstPerson && !classicWeapon) {
            next.setFirstPersonMode(FirstPersonMode.THIRD_PERSON_MODEL);
            next.setFirstPersonConfiguration(new FirstPersonConfiguration(true, true, true, true));
        }
        if (classicWeapon) next.setFirstPersonMode(FirstPersonMode.NONE);
        l.setAnimation(next);
        v.blockPlayback = next; v.blocking = true; v.firstPerson = firstPerson;
        v.classicWeapon = classicWeapon;
    }
    public static boolean isClassicWeaponBlocking(LocalPlayer player) {
        if (player == null || player != owner || !Minecraft.getInstance().options.getCameraType().isFirstPerson()) return false;
        VisualState v = VISUALS.get(player.getUUID());
        return v != null && v.blocking && v.classicWeapon && !player.getMainHandItem().isEmpty();
    }
    private static void clearBlock(VisualState v) {
        if (v.blocking) {
            var l = layer(v.player); if (l != null) l.setAnimation(null);
        }
        v.blocking = false; v.blockPlayback = null; v.classicWeapon = false;
    }
    private static void stop(VisualState v, boolean interrupt) {
        clearBlock(v);
        if (interrupt && v.swing && v.player instanceof PlayerAttackAnimatable animator) animator.stopAttackAnimation(2F);
        v.swing = false;
    }
    private static void clearVisuals() {
        VISUALS.values().forEach(v -> stop(v, true)); VISUALS.clear();
    }
}
