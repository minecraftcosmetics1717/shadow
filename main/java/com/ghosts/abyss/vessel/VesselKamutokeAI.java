package com.ghosts.abyss.vessel;

import com.ghosts.abyss.entity.VesselBodyEntity;
import net.mcreator.jujutsucraft.init.JujutsucraftModItems;
import net.mcreator.jujutsucraft.init.JujutsucraftModMobEffects;
import net.mcreator.jujutsucraft.procedures.SupremeMartialSolutionRightClickedInAirProcedure;
import net.minecraft.network.protocol.game.ClientboundSetCarriedItemPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

/** Native Kamutoke use with the possessed player's real inventory and cooldown. */
final class VesselKamutokeAI {
    private static final String NEXT_USE = "abyss_vessel_kamutoke_next_use";
    private static final int COOLDOWN = 200;

    private VesselKamutokeAI() {}

    static boolean tryUse(VesselBodyEntity body, ServerPlayer owner, LivingEntity target, double distance) {
        if (distance >= 40.0D || !target.isAlive() || body.getTarget() != target
                || body.getPersistentData().getDouble("skill") != 0.0D
                || body.hasEffect(JujutsucraftModMobEffects.CURSED_TECHNIQUE.get())
                || body.hasEffect(JujutsucraftModMobEffects.REVERSE_CURSED_TECHNIQUE.get())
                || body.hasEffect(JujutsucraftModMobEffects.STUN.get())
                || VesselDefenseAI.isBasketActive(body)) return false;
        var item = JujutsucraftModItems.SUPREME_MARTIAL_SOLUTION.get();
        long now = body.level().getGameTime();
        var data = body.getPersistentData();
        if (now < data.getLong(NEXT_USE) || owner.getCooldowns().isOnCooldown(item)) return false;

        var inventory = owner.getInventory();
        int slot = -1;
        if (owner.getMainHandItem().is(item)) slot = inventory.selected;
        else for (int i = 0; i < 9; i++) {
            if (inventory.getItem(i).is(item)) { slot = i; break; }
        }
        InteractionHand hand;
        ItemStack source;
        if (slot >= 0) {
            hand = InteractionHand.MAIN_HAND;
            source = inventory.getItem(slot);
        } else if (owner.getOffhandItem().is(item)) {
            hand = InteractionHand.OFF_HAND;
            source = owner.getOffhandItem();
        } else return false;

        // Sync the real hotbar selection; do not move, consume or duplicate inventory items.
        if (slot >= 0 && inventory.selected != slot) {
            inventory.selected = slot;
            owner.connection.send(new ClientboundSetCarriedItemPacket(slot));
        }
        // Native NPC procedure reads the vessel's own hands. Borrow a transient copy only
        // for the synchronous call; restore equipment even if the procedure throws.
        ItemStack previous = body.getItemInHand(hand);
        body.setItemInHand(hand, source.copy());
        try {
            SupremeMartialSolutionRightClickedInAirProcedure.execute(body.level(), body);
        } finally {
            body.setItemInHand(hand, previous);
        }
        data.putLong(NEXT_USE, now + COOLDOWN);
        owner.getCooldowns().addCooldown(item, COOLDOWN);
        return true;
    }
}
