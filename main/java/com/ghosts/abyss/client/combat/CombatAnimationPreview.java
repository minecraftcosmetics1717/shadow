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

/** Default combat input and server-authorized visuals. Legacy class name retained for callers. */
@Mod.EventBusSubscriber(modid = "abyss", bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class CombatAnimationPreview {
    private static final String BLOCK_ANIMATION = "combat_block_preview";
    private static boolean captured, queued, bcCaptured, savedBcEnabled;
    private static boolean sent, lastActive, lastHeld, lastBlock;
    private static int heartbeat;
    private static LocalPlayer owner;
    private static ClientLevel level;
    private static final Map<UUID, VisualState> VISUALS = new HashMap<>();
    private CombatAnimationPreview() {}
    private static final class VisualState {
        final AbstractClientPlayer player;
        boolean blocking, swing, firstPerson, classicWeapon;
        KeyframeAnimationPlayer blockPlayback;
        GeoWeaponPlayback geoPlayback;
        VisualState(AbstractClientPlayer player) { this.player = player; }
    }
    private static boolean gameplay(Minecraft mc) {
        return mc.screen == null && mc.level != null && mc.player != null && mc.getConnection() != null;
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
    /** The existing Start Technique key now owns Attack automatically. */
    public static boolean handleTechniqueKey(boolean down, boolean nativeWasDown) {
        if (captured) {
            if (!down) captured = false;
            return true;
        }
        Minecraft mc = Minecraft.getInstance();
        if (!down || nativeWasDown || !gameplay(mc) || CombatProfiles.nativeItemCast(mc.player)) return false;
        if (!CombatProfiles.attackSelected(mc.player)) return false;
        captured = true;
        if (CombatProfiles.eligible(mc.player) && !CombatAnimationSetup.BLOCK.isDown()) queued = true;
        return true;
    }
    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        if (owner != mc.player || level != mc.level) {
            clearVisuals(); restoreNativeBetterCombat();
            owner = mc.player; level = mc.level;
            captured = queued = sent = lastActive = lastHeld = lastBlock = false;
            heartbeat = 0;
        }
        if (owner == null || level == null || mc.getConnection() == null) return;
        suspendNativeBetterCombat();
        boolean valid = gameplay(mc);
        boolean block = valid && CombatProfiles.canGuard(owner) && CombatAnimationSetup.BLOCK.isDown();
        boolean attack = valid && CombatProfiles.eligible(owner);
        boolean held = attack && captured && !block;
        boolean tap = attack && queued && !block;
        // Existing packet layout retained; active is gameplay availability, not a toggle.
        if (!sent || valid != lastActive || held != lastHeld || block != lastBlock || tap || ++heartbeat >= 10) {
            CombatNetwork.CHANNEL.sendToServer(new CombatNetwork.Input(valid, held, block, tap));
            sent = true; lastActive = valid; lastHeld = held; lastBlock = block; heartbeat = 0;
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
        if (v != null && v.blocking) owner.setSprinting(false);
    }
    @SubscribeEvent
    public static void logout(ClientPlayerNetworkEvent.LoggingOut event) {
        clearVisuals(); restoreNativeBetterCombat();
        owner = null; level = null;
        captured = queued = sent = lastActive = lastHeld = lastBlock = false;
        heartbeat = 0;
    }
    public static void receive(CombatNetwork.Visual m) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        if (!(mc.level.getEntity(m.entityId()) instanceof AbstractClientPlayer p)
                || !p.getUUID().equals(m.uuid())) return;
        if (m.kind() == com.ghosts.abyss.combat.CombatTrailStyle.HINT_VISUAL) {
            if (p == mc.player) CombatSwingEffects.hint(p, m);
            return;
        }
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
                clearGeo(v);
                v.geoPlayback = GeoWeaponPlayback.prepare(p, m);
                String name = CombatProfiles.animation(m.type(), m.index());
                AnimatedHand hand = m.offHand() ? AnimatedHand.OFF_HAND : AnimatedHand.MAIN_HAND;
                // JC Divergent Fist dispatches punch_right or punch_left (animation -7, variant 0).
                // Load the actual dependency asset, not a copied animation or native skill cast.
                // BC already mirrors for the player's dominant arm. A left-authored clip must
                // not also be mirrored as an off-hand clip, hence MAIN_HAND for these poses.
                if (m.type() == CombatProfiles.FIST && (p != mc.player || !mc.options.getCameraType().isFirstPerson())) {
                    String nativeName = m.offHand() ? "punch_left" : "punch_right";
                    ResourceLocation asset = new ResourceLocation("jujutsucraft", nativeName);
                    var nativeAnimation = PlayerAnimationRegistry.getAnimation(asset);
                    if (nativeAnimation != null) {
                        name = asset.toString();
                        AnimationRegistry.animations.put(name, nativeAnimation);
                        hand = AnimatedHand.MAIN_HAND;
                    }
                }
                if (p instanceof PlayerAttackAnimatable animator && AnimationRegistry.animations.containsKey(name)) {
                    animator.playAttackAnimation(name, hand, m.length(), m.upswing());
                    v.swing = true;
                }
            }
            case BLOCK -> {
                clearGeo(v);
                if (v.swing && p instanceof PlayerAttackAnimatable animator) animator.stopAttackAnimation(2F);
                v.swing = false;
                if (!v.blocking) playBlock(v, 0);
            }
            case IDLE -> { clearBlock(v); clearGeo(v); }
            case CANCEL -> stop(v, true);
            default -> { }
        }
    }
    private static void playSound(AbstractClientPlayer p, CombatNetwork.Visual m) {
        var sound = ForgeRegistries.SOUND_EVENTS.getValue(new ResourceLocation("bettercombat", CombatProfiles.sound(m.type(), m.index())));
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
    private static void clearGeo(VisualState v) {
        if (v.geoPlayback != null) v.geoPlayback.finish();
        v.geoPlayback = null;
    }
    private static void stop(VisualState v, boolean interrupt) {
        clearBlock(v);
        clearGeo(v);
        if (interrupt && v.swing && v.player instanceof PlayerAttackAnimatable animator) animator.stopAttackAnimation(2F);
        v.swing = false;
    }
    private static void clearVisuals() {
        VISUALS.values().forEach(v -> stop(v, true)); VISUALS.clear();
    }
}
