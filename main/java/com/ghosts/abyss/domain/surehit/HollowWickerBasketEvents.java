package com.ghosts.abyss.domain.surehit;

import com.ghosts.abyss.AbyssGamerules;
import com.ghosts.abyss.phone.PhoneUnlocks;
import com.ghosts.abyss.combat.chain.ChainController;
import com.ghosts.abyss.reinforcement.CeEfficiency;
import com.ghosts.abyss.rct.RctBurnout;
import com.ghosts.abyss.rct.RctEventHandler;
import com.ghosts.abyss.vessel.VesselAwakening;
import com.ghosts.abyss.vessel.VesselPossession;
import net.mcreator.jujutsucraft.init.JujutsucraftModAttributes;
import net.mcreator.jujutsucraft.init.JujutsucraftModMobEffects;
import net.mcreator.jujutsucraft.network.JujutsucraftModVariables;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.living.LivingEntityUseItemEvent;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Existing dispatcher owns tick, hurt, item use and death. Additional listeners are separate. */
public final class HollowWickerBasketEvents {
    private static final String ACTIVE="hwb_active", COOLDOWN="jslop_hwb_cooldown_until";
    private static final double CE_PER_INTERVAL=10D;
    private static final int CHARGE_INTERVAL=5;
    private static final Map<UUID,Session> SESSIONS=new HashMap<>();
    private static final class Session {
        final ServerPlayer owner; final ServerLevel level;
        final boolean perfect; long paid;
        Session(ServerPlayer p){owner=p;level=p.serverLevel();perfect=perfect(p);paid=level.getGameTime();}
    }
    private HollowWickerBasketEvents(){}
    private static boolean perfect(Player p){return p.getPersistentData().getBoolean("perfect_body");}
    public static boolean protects(Entity e){
        if(!(e instanceof ServerPlayer p))return NpcHollowWickerBasket.protects(e);
        Session s=SESSIONS.get(p.getUUID());
        return s!=null&&s.owner==p&&p.level()==s.level&&p.isAlive()&&!p.isSpectator()&&p.getPersistentData().getBoolean(ACTIVE);
    }
    public static boolean locksActions(Entity e){return e instanceof ServerPlayer p?protects(p)&&!perfect(p):NpcHollowWickerBasket.locksActions(e);}
    public static boolean explicitSureHit(Entity source){
        if(source==null)return false;
        var d=source.getPersistentData();
        return d.getBoolean("DomainAttack")||d.getBoolean("abyss_dagon_domain_fish");
    }
    private static boolean eligible(ServerPlayer p){
        return p.isAlive()&&!p.isSpectator()&&!VesselAwakening.isAwakening(p)&&!VesselPossession.isActive(p)
            &&p.getPersistentData().getBoolean("unlocked_hwb")
            &&AbyssGamerules.isEnabled(p,AbyssGamerules.HOLLOW_WICKER_BASKET)
            &&!p.hasEffect(JujutsucraftModMobEffects.BRAIN_DAMAGE.get());
    }
    private static boolean pay(ServerPlayer p){
        if(p.isCreative())return true;
        var v=p.getCapability(JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY).orElse(null);
        if(v==null||v.PlayerCursePowerFormer<=0D)return false;
        double cost=CeEfficiency.cost(p,CE_PER_INTERVAL);
        double available=Math.min(v.PlayerCursePower,v.PlayerCursePower+v.PlayerCursePowerChange);
        if(!Double.isFinite(available)||available<cost)return false;
        v.PlayerCursePower-=cost;v.syncPlayerVariables(p);return true;
    }
    /** Read-only diagnostics; no CE is deducted here. */
    public static String activationBlocker(ServerPlayer p){
        if(!p.getPersistentData().getBoolean("unlocked_hwb"))return "Not learned";
        if(!AbyssGamerules.isEnabled(p,AbyssGamerules.HOLLOW_WICKER_BASKET))return "Disabled by server";
        if(!p.isAlive()||p.isSpectator())return "Invalid player state";
        if(VesselAwakening.isAwakening(p)||VesselPossession.isActive(p))return "Vessel control unavailable";
        if(p.hasEffect(JujutsucraftModMobEffects.BRAIN_DAMAGE.get()))return "Brain damage";
        if(p.level().getGameTime()<p.getPersistentData().getLong(COOLDOWN))return "Hand sign recovering";
        if(p.hasEffect(JujutsucraftModMobEffects.CURSED_TECHNIQUE.get())||p.getPersistentData().getDouble("skill")!=0D)return "Another technique is active (skill="+p.getPersistentData().getDouble("skill")+")";
        if(p.isUsingItem())return "Using an item";
        if(!p.isCreative()){
            var v=p.getCapability(JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY).orElse(null);
            if(v==null||v.PlayerCursePowerFormer<=0D)return "No cursed energy";
            double balance=Math.min(v.PlayerCursePower,v.PlayerCursePower+v.PlayerCursePowerChange);
            if(!Double.isFinite(balance)||balance<CeEfficiency.cost(p,CE_PER_INTERVAL))return "Not enough cursed energy";
        }
        return null;
    }
    /** Existing client sends hold state for ordinary users, an edge for Perfect Body. */
    public static void request(ServerPlayer p,boolean requested){
        boolean isPerfect=perfect(p);
        if(isPerfect){
            long now=p.level().getGameTime();var data=p.getPersistentData();
            if(data.contains("jslop_hwb_last_toggle")&&now-data.getLong("jslop_hwb_last_toggle")<5L)return;
            data.putLong("jslop_hwb_last_toggle",now);
            requested=!protects(p);
        }
        if(!requested){clearPlayer(p);return;}
        if(protects(p))return;
        PhoneUnlocks.tryUnlockHwb(p);
        String blocker=activationBlocker(p);
        if(blocker!=null){p.displayClientMessage(Component.literal("Hollow Wicker Basket: "+blocker),true);return;}
        // Never interrupt a cast merely to start the hand sign. Perfect Body may cast after it is established.
        if(!pay(p)){p.displayClientMessage(Component.literal("Not enough cursed energy for Hollow Wicker Basket."),true);return;}
        p.removeEffect(JujutsucraftModMobEffects.FALLING_BLOSSOM_EMOTION.get());
        if(SimpleDomainController.nativeCast(p))p.removeEffect(JujutsucraftModMobEffects.SIMPLE_DOMAIN.get());
        if(!isPerfect){
            ChainController.cancel(p);p.stopUsingItem();p.removeEffect(JujutsucraftModMobEffects.GUARD.get());
            RctBurnout.setHolding(p,false);RctEventHandler.setHoldingRctOutput(p,false);
            p.removeEffect(JujutsucraftModMobEffects.REVERSE_CURSED_TECHNIQUE.get());
        }
        SESSIONS.put(p.getUUID(),new Session(p));p.getPersistentData().putBoolean(ACTIVE,true);
        HwbVisualNetwork.broadcast(p,true,isPerfect);
    }
    private static void clearLegacyPose(ServerPlayer p){
        var a=p.getAttribute(JujutsucraftModAttributes.ANIMATION_1.get());
        var b=p.getAttribute(JujutsucraftModAttributes.ANIMATION_2.get());
        if(a!=null&&a.getBaseValue()==-16D&&b!=null&&b.getBaseValue()==1D){a.setBaseValue(0D);b.setBaseValue(0D);}
    }
    public static void clearPlayer(ServerPlayer p){
        Session old=SESSIONS.remove(p.getUUID());boolean was=p.getPersistentData().getBoolean(ACTIVE);
        p.getPersistentData().putBoolean(ACTIVE,false);if(old!=null||was){clearLegacyPose(p);HwbVisualNetwork.broadcast(p,false,false);}
    }
    public static void clearPlayer(UUID id){Session s=SESSIONS.remove(id);if(s!=null)clearPlayer(s.owner);}
    public static void onPlayerTick(ServerPlayer p){
        Session s=SESSIONS.get(p.getUUID());
        if(s==null){if(p.getPersistentData().getBoolean(ACTIVE))clearPlayer(p);return;}
        if(!protects(p)||!eligible(p)||s.perfect!=perfect(p)){clearPlayer(p);return;}
        if(p.level().getGameTime()-s.paid>=CHARGE_INTERVAL){
            if(!pay(p)){clearPlayer(p);p.displayClientMessage(Component.literal("Hollow Wicker Basket ended: cursed energy exhausted."),true);return;}
            s.paid=p.level().getGameTime();
        }
        if(locksActions(p)){
            p.stopUsingItem();p.removeEffect(JujutsucraftModMobEffects.GUARD.get());
            // No artificial cooldown effects: gate the actual action entry points instead.
        }
        // Periodic state refresh also repairs tracking changes without restarting any animation.
        if(p.tickCount%20==0)HwbVisualNetwork.broadcast(p,true,s.perfect);
    }
    public static void onPlayerHurtCancelHwb(LivingHurtEvent event){
        if(!(event.getEntity() instanceof ServerPlayer p)||!protects(p)||event.getAmount()<=0F)return;
        var damageKey=event.getSource().typeHolder().unwrapKey().orElse(null);
        if(damageKey!=null&&damageKey.location().getNamespace().equals("jujutsucraft")&&damageKey.location().getPath().equals("start_animation"))return;
        // Preserve Abyss's previous thresholds for both ordinary and Perfect Body users.
        float max=p.getMaxHealth();if(max<=0F)return;
        if(event.getAmount()/max>=.30F||(p.getHealth()-event.getAmount())/max<.35F){
            clearPlayer(p);p.getPersistentData().putLong(COOLDOWN,p.level().getGameTime()+200L);
            p.displayClientMessage(Component.literal("Hollow Wicker Basket: hand sign broken!"),true);
        }
    }
    public static void onItemUseStart(LivingEntityUseItemEvent.Start event){if(locksActions(event.getEntity()))event.setCanceled(true);}
    @Mod.EventBusSubscriber(modid="abyss",bus=Mod.EventBusSubscriber.Bus.FORGE)
    public static final class Gates {
        @SubscribeEvent(priority=EventPriority.HIGHEST) public static void incoming(LivingAttackEvent e){
            if(protects(e.getEntity())&&(explicitSureHit(e.getSource().getDirectEntity())||explicitSureHit(e.getSource().getEntity())))e.setCanceled(true);
        }
        @SubscribeEvent(priority=EventPriority.HIGHEST) public static void melee(AttackEntityEvent e){if(locksActions(e.getEntity()))e.setCanceled(true);}
        @SubscribeEvent(priority=EventPriority.HIGHEST) public static void item(PlayerInteractEvent.RightClickItem e){if(locksActions(e.getEntity()))e.setCanceled(true);}
        @SubscribeEvent(priority=EventPriority.HIGHEST) public static void block(PlayerInteractEvent.RightClickBlock e){if(locksActions(e.getEntity()))e.setCanceled(true);}
        @SubscribeEvent(priority=EventPriority.HIGHEST) public static void entity(PlayerInteractEvent.EntityInteract e){if(locksActions(e.getEntity()))e.setCanceled(true);}
        @SubscribeEvent(priority=EventPriority.HIGHEST) public static void entitySpecific(PlayerInteractEvent.EntityInteractSpecific e){if(locksActions(e.getEntity()))e.setCanceled(true);}
        @SubscribeEvent public static void login(PlayerEvent.PlayerLoggedInEvent e){if(e.getEntity() instanceof ServerPlayer p)clearPlayer(p);}
        @SubscribeEvent public static void dimension(PlayerEvent.PlayerChangedDimensionEvent e){if(e.getEntity() instanceof ServerPlayer p)clearPlayer(p);}
        @SubscribeEvent public static void logout(PlayerEvent.PlayerLoggedOutEvent e){if(e.getEntity() instanceof ServerPlayer p)clearPlayer(p);}
        @SubscribeEvent public static void stopped(net.minecraftforge.event.server.ServerStoppedEvent e){SESSIONS.clear();}
    }
}
