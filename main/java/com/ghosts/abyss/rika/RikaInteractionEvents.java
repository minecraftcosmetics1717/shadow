package com.ghosts.abyss.rika;

import com.ghosts.abyss.yuta.CopyLoot;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.Entity;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.network.NetworkHooks;
import net.minecraftforge.registries.ForgeRegistries;

public final class RikaInteractionEvents {
    private static final ResourceLocation RIKA_RL=new ResourceLocation("jujutsucraft","rika");
    private static final ResourceLocation RIKA_2_RL=new ResourceLocation("jujutsucraft","rika_2");
    private RikaInteractionEvents() {}
    public static void onRikaInteract(PlayerInteractEvent.EntityInteract event) {
        Entity target=event.getTarget();
        if (target==null) return;
        var type=ForgeRegistries.ENTITY_TYPES.getKey(target.getType());
        if (!(RIKA_RL.equals(type)||RIKA_2_RL.equals(type))) return;
        if (!(event.getEntity() instanceof ServerPlayer p)||!p.getStringUUID().equals(target.getPersistentData().getString("OWNER_UUID"))) return;
        event.setCanceled(true);
        if (CopyLoot.feed(p,p.getItemInHand(event.getHand()))) return;
        RikaInventory inv=RikaInventory.load(p);
        NetworkHooks.openScreen(p,new SimpleMenuProvider((id,playerInv,player)->new RikaInventoryMenu(id,playerInv,inv),Component.translatable("container.abyss.rika_inventory")));
    }
}
