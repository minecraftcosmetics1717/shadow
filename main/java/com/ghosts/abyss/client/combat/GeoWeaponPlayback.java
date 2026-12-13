package com.ghosts.abyss.client.combat;

import com.ghosts.abyss.combat.CombatGeoWeapons;
import com.ghosts.abyss.combat.CombatNetwork;
import com.ghosts.abyss.combat.CombatProfiles;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.world.item.ItemStack;
import software.bernie.geckolib.animatable.GeoItem;
import software.bernie.geckolib.core.animation.AnimationController;

/** Scale only the specific item instance, never every copy of an item singleton. */
final class GeoWeaponPlayback {
    private final AnimationController<?> controller;
    private final ItemStack sharpenedStack;
    private final long swingEnd;

    private GeoWeaponPlayback(AnimationController<?> controller, ItemStack sharpenedStack, long swingEnd) {
        this.controller = controller;
        this.sharpenedStack = sharpenedStack;
        this.swingEnd = swingEnd;
    }

    static GeoWeaponPlayback prepare(AbstractClientPlayer player, CombatNetwork.Visual message) {
        if (!CombatProfiles.geoSpecial(message.type()) || message.offHand()) return null;
        ItemStack stack = player.getMainHandItem();
        if (CombatProfiles.type(stack) != message.type() || !(stack.getItem() instanceof GeoItem item)) return null;
        long id = GeoItem.getId(stack);
        if (id == Long.MAX_VALUE) return null; // native synced trigger still plays if equipment is late
        var manager = item.getAnimatableInstanceCache().getManagerForId(id);
        if (manager == null) return null;
        var controller = manager.getAnimationControllers().get(CombatGeoWeapons.CONTROLLER);
        if (controller == null) return null;
        controller.setAnimationSpeed(CombatGeoWeapons.NATIVE_SWING_TICKS / Math.max(1, message.length()));
        controller.forceAnimationReset();
        boolean sharpened = message.type() == CombatProfiles.SHARPENED_PLAYFUL_CLOUD;
        long swingEnd = player.level().getGameTime() + Math.max(1, message.length());
        // A remote equipment update can arrive a tick after the visual packet.
        // Stop JV's base controller on this client immediately as well.
        if (sharpened) stack.getOrCreateTag().putLong("geckoSwingEnd", swingEnd);
        // Actual trigger arrives through the dependency's GeckoLib synchronization.
        return new GeoWeaponPlayback(controller, sharpened ? stack : null, swingEnd);
    }

    void finish() {
        controller.setAnimationSpeed(1D);
        if (sharpenedStack != null) {
            // JV has no popup idle trigger; its separate mainController resumes idle/sprint.
            controller.stop();
            var tag = sharpenedStack.getTag();
            if (tag != null && tag.getLong("geckoSwingEnd") <= swingEnd)
                tag.remove("geckoSwingEnd");
        } else {
            controller.forceAnimationReset();
            controller.tryTriggerAnimation("idle");
        }
    }
}
