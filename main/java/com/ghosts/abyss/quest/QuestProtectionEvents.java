package com.ghosts.abyss.quest;

import net.mcreator.jujutsucraft.init.JujutsucraftModMobEffects;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.BucketItem;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityMobGriefingEvent;
import net.minecraftforge.event.entity.living.MobEffectEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.event.level.ExplosionEvent;
import net.minecraftforge.event.level.PistonEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Default quest-world protection. Future locations can supply their own rules. */
@Mod.EventBusSubscriber(modid = "abyss", bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class QuestProtectionEvents {
    private QuestProtectionEvents() {}

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onBreak(BlockEvent.BreakEvent event) {
        if (QuestDimension.isQuestWorld(event.getLevel())) event.setCanceled(true);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onPlace(BlockEvent.EntityPlaceEvent event) {
        if (QuestDimension.isQuestWorld(event.getLevel())) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onTool(BlockEvent.BlockToolModificationEvent event) {
        if (QuestDimension.isQuestWorld(event.getLevel())) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onBucket(PlayerInteractEvent.RightClickBlock event) {
        if (QuestDimension.isQuestWorld(event.getLevel())
                && event.getItemStack().getItem() instanceof BucketItem) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onBucketAir(PlayerInteractEvent.RightClickItem event) {
        if (QuestDimension.isQuestWorld(event.getLevel())
                && event.getItemStack().getItem() instanceof BucketItem) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onPiston(PistonEvent.Pre event) {
        if (QuestDimension.isQuestWorld(event.getLevel())) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onGrief(EntityMobGriefingEvent event) {
        if (QuestDimension.isQuestWorld(event.getEntity().level())) event.setResult(Event.Result.DENY);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onExplosion(ExplosionEvent.Detonate event) {
        if (QuestDimension.isQuestWorld(event.getLevel())) event.getAffectedBlocks().clear();
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onDomainEffect(MobEffectEvent.Applicable event) {
        if (QuestDimension.isQuestWorld(event.getEntity().level())
                && event.getEffectInstance().getEffect() == JujutsucraftModMobEffects.DOMAIN_EXPANSION.get()) {
            event.setResult(Event.Result.DENY);
        }
    }

    // Recover sewer visitors if they leave the structure or fall through the void.
    @SubscribeEvent
    public static void onTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)) return;
        if (!QuestDimension.isQuestWorld(player.level()) || !player.isAlive()) return;
        if (player.tickCount % 10 != 0) return;
        if ((QuestTravel.isSewerVisit(player) && SewerLocation.outsideRecoveryBounds(player))
                || player.getY() < player.level().getMinBuildHeight() + 10) {
            SewerLocation.recover(player);
        }
    }

    @SubscribeEvent
    public static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player
                && !QuestDimension.isQuestWorld(player.level())) QuestTravel.clearReturn(player);
    }
}
