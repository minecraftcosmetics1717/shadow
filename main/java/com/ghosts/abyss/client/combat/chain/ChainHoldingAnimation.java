package com.ghosts.abyss.client.combat.chain;

import com.ghosts.abyss.combat.chain.ChainController;
import dev.kosmx.playerAnim.api.firstPerson.FirstPersonConfiguration;
import dev.kosmx.playerAnim.api.firstPerson.FirstPersonMode;
import dev.kosmx.playerAnim.api.layered.IAnimation;
import dev.kosmx.playerAnim.api.layered.KeyframeAnimationPlayer;
import dev.kosmx.playerAnim.api.layered.ModifierLayer;
import dev.kosmx.playerAnim.api.layered.modifier.AbstractFadeModifier;
import dev.kosmx.playerAnim.api.layered.modifier.AdjustmentModifier;
import dev.kosmx.playerAnim.core.util.Ease;
import dev.kosmx.playerAnim.core.util.Vec3f;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationAccess;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationFactory;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/** A sustained upper-body pose, owned only by a live server-authorized chain view.
 * The existing block layer has higher priority; the chain never modifies it. */
@Mod.EventBusSubscriber(modid = "abyss", bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class ChainHoldingAnimation {
    public static final ResourceLocation LAYER = new ResourceLocation("abyss", "chain_hold");
    private static final ResourceLocation RIGHT = new ResourceLocation("abyss", "chain_hold_right");
    private static final ResourceLocation LEFT = new ResourceLocation("abyss", "chain_hold_left");
    private static final Map<UUID, Playback> PLAYING = new HashMap<>();
    private record Playback(AbstractClientPlayer player, ModifierLayer<IAnimation> layer,
                            KeyframeAnimationPlayer animation, HumanoidArm arm) {}
    private ChainHoldingAnimation() {}

    @SubscribeEvent
    public static void setup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> PlayerAnimationFactory.ANIMATION_DATA_FACTORY.registerFactory(
                LAYER, 2050, player -> {
                    ModifierLayer<IAnimation> layer = new ModifierLayer<>();
                    layer.addModifier(new AdjustmentModifier(part -> {
                        // In first person the camera already supplies its own pitch.
                        if (FirstPersonMode.isFirstPersonPass()) return Optional.empty();
                        boolean mainArm = player.getMainArm() == HumanoidArm.RIGHT
                                ? "rightArm".equals(part) : "leftArm".equals(part);
                        if (!mainArm) return Optional.empty();
                        float pitch = (float)Math.toRadians(player.getXRot());
                        return Optional.of(new AdjustmentModifier.PartModifier(
                                new Vec3f(pitch, 0F, 0F), new Vec3f(0F, 0F, 0F)));
                    }), 0);
                    return layer;
                }));
    }

    @SuppressWarnings("unchecked")
    private static ModifierLayer<IAnimation> layer(AbstractClientPlayer player) {
        var data = PlayerAnimationAccess.getPlayerAssociatedData(player).get(LAYER);
        return data instanceof ModifierLayer<?> ? (ModifierLayer<IAnimation>)data : null;
    }

    static void update(Player owner) {
        if (!(owner instanceof AbstractClientPlayer player) || !owner.isAlive()
                || !ChainController.isChain(owner.getMainHandItem())) {
            stop(owner.getUUID());
            return;
        }
        Playback current = PLAYING.get(player.getUUID());
        HumanoidArm arm = player.getMainArm();
        if (current != null && current.player == player && current.arm == arm
                && current.layer == layer(player) && current.layer.isActive()) {
            updatePerspective(player, current.animation);
            return;
        }
        stop(player.getUUID());
        var layer = layer(player);
        var asset = PlayerAnimationRegistry.getAnimation(arm == HumanoidArm.RIGHT ? RIGHT : LEFT);
        if (layer == null || asset == null) return;
        KeyframeAnimationPlayer animation = new KeyframeAnimationPlayer(asset);
        updatePerspective(player, animation);
        layer.replaceAnimationWithFade(AbstractFadeModifier.standardFadeIn(3, Ease.INOUTSINE), animation);
        PLAYING.put(player.getUUID(), new Playback(player, layer, animation, arm));
    }

    private static void updatePerspective(AbstractClientPlayer player, KeyframeAnimationPlayer animation) {
        Minecraft mc = Minecraft.getInstance();
        boolean firstPerson = player == mc.player && mc.options.getCameraType().isFirstPerson();
        animation.setFirstPersonMode(firstPerson ? FirstPersonMode.THIRD_PERSON_MODEL : FirstPersonMode.NONE);
        if (firstPerson) animation.setFirstPersonConfiguration(new FirstPersonConfiguration(true, true, true, true));
    }

    static void stop(UUID id) {
        Playback current = PLAYING.remove(id);
        if (current != null) current.layer.setAnimation(null);
    }
    static void retain(Set<UUID> active) {
        for (UUID id : Set.copyOf(PLAYING.keySet())) if (!active.contains(id)) stop(id);
    }
    static void clear() { retain(Set.of()); }
}
