package com.ghosts.abyss.yuta;

import com.ghosts.abyss.ModItems;
import com.ghosts.abyss.ability.AbilityScanHandler;
import com.ghosts.abyss.item.CopyRemnantItem;
import com.ghosts.abyss.network.PacketSyncYutaTechniques;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.entity.item.ItemTossEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingDropsEvent;
import net.minecraftforge.event.entity.player.EntityItemPickupEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import java.util.*;

@Mod.EventBusSubscriber(modid="abyss",bus=Mod.EventBusSubscriber.Bus.FORGE)
public final class CopyLoot {
    public static final double DROP_CHANCE=.10D;
    public static final String SOURCE="abyss_copy_source", OWNER="abyss_copy_owner", CT="abyss_copy_ct", NATURAL_DROP="abyss_copy_death_drop";
    private CopyLoot() {}
    public static boolean isRemnant(ItemStack s) { return s.getItem() instanceof CopyRemnantItem; }
    public static boolean owned(ServerPlayer p, ItemStack s) {
        return isRemnant(s) && s.hasTag() && s.getTag().hasUUID(OWNER) && p.getUUID().equals(s.getTag().getUUID(OWNER))
                && YutaTechniqueRegistry.hasYutaCT(p) && !CopySkillCatalog.skills(s.getTag().getInt(CT)).isEmpty();
    }
    private static ServerPlayer owner(ServerLevel level, Entity source) {
        if (source instanceof ServerPlayer p) return p;
        if (source==null) return null;
        try { return level.getServer().getPlayerList().getPlayer(UUID.fromString(source.getPersistentData().getString("OWNER_UUID"))); }
        catch (IllegalArgumentException e) { return null; }
    }
    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void onDrops(LivingDropsEvent event) {
        LivingEntity victim=event.getEntity();
        if (!(victim.level() instanceof ServerLevel level)) return;
        // Death never produces a transferable copy token or temporary trumpet.
        event.getDrops().removeIf(e -> isRemnant(e.getItem()) || e.getItem().is(ModItems.JACOBS_TRUMPET.get()));
        if (victim.getPersistentData().getBoolean("abyss_domain_decoration") || victim.getPersistentData().getBoolean("Ambush") || victim.getPersistentData().getBoolean("domain_entity")) return;
        ServerPlayer p=owner(level,event.getSource().getEntity());
        if (p==null) p=owner(level,event.getSource().getDirectEntity());
        if (p==null || p==victim || !p.isAlive() || !YutaTechniqueRegistry.hasYutaCT(p) || p.getPersistentData().getBoolean("jslop_disable_copy")) return;
        List<Integer> eligible=new ArrayList<>();
        for (int ct:CopySkillCatalog.techniques(victim)) if (!eligible.contains(ct) && !CopySkillCatalog.missing(p,ct).isEmpty()) eligible.add(ct);
        if (eligible.isEmpty() || level.random.nextDouble()>=DROP_CHANCE) return;
        int ct=eligible.get(level.random.nextInt(eligible.size()));
        ItemStack stack=new ItemStack(level.random.nextBoolean()?ModItems.COPY_ARM.get():ModItems.COPY_LEG.get());
        var tag=stack.getOrCreateTag(); tag.putUUID(OWNER,p.getUUID()); tag.putInt(CT,ct); tag.putString(SOURCE,victim.getName().getString());
        CopyAppearance.capture(victim, tag);
        ItemEntity loot=new ItemEntity(level,victim.getX(),victim.getY()+.25D,victim.getZ(),stack);
        loot.setDefaultPickUpDelay(); loot.getPersistentData().putBoolean(NATURAL_DROP,true);
        event.getDrops().add(loot);
    }
    @SubscribeEvent(priority=EventPriority.HIGHEST)
    public static void onPickup(EntityItemPickupEvent event) {
        ItemStack stack=event.getItem().getItem();
        if (isRemnant(stack) && (!(event.getEntity() instanceof ServerPlayer p) || !owned(p,stack))) event.setCanceled(true);
    }
    @SubscribeEvent(priority=EventPriority.HIGHEST)
    public static void onToss(ItemTossEvent event) {
        if (isRemnant(event.getEntity().getItem()) || event.getEntity().getItem().is(ModItems.JACOBS_TRUMPET.get())) {
            event.getEntity().discard(); event.setCanceled(true);
        }
    }
    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void onDeath(LivingDeathEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer p)) return;
        for (int i=0;i<p.getInventory().getContainerSize();i++) if (isRemnant(p.getInventory().getItem(i)) || p.getInventory().getItem(i).is(ModItems.JACOBS_TRUMPET.get())) p.getInventory().setItem(i,ItemStack.EMPTY);
        p.getInventory().setChanged();
    }
    /** Called only by the existing owner-checked Rika interaction handler. */
    public static boolean feed(ServerPlayer p, ItemStack stack) {
        if (!isRemnant(stack)) return false;
        if (!owned(p,stack)) { p.displayClientMessage(Component.literal("This technique token is not yours."),true); return true; }
        if (YutaTechniqueRegistry.locked(p)) { p.displayClientMessage(Component.literal("Wait until Authentic Mutual Love ends."),true); return true; }
        var missing=CopySkillCatalog.missing(p,stack.getTag().getInt(CT));
        if (missing.isEmpty()) { stack.shrink(1); p.displayClientMessage(Component.literal("Rika already knows this technique."),true); return true; }
        if (YutaTechniqueRegistry.getCount(p)+missing.size()>YutaTechniqueRegistry.MAX_COUNT) {
            p.displayClientMessage(Component.literal("Copy library safety limit reached."),true); return true;
        }
        for (var s:missing) YutaTechniqueRegistry.register(p,s.id(),s.cooldown(),s.displayName(),"",0D,s.cost());
        stack.shrink(1); p.getInventory().setChanged();
        PacketSyncYutaTechniques.sync(p); AbilityScanHandler.scanAndSync(p);
        p.displayClientMessage(Component.literal("Rika copied " + missing.size() + " abilities."),true);
        return true;
    }
}
