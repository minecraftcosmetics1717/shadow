package com.ghosts.abyss.phone;

import com.ghosts.abyss.AbyssGamerules;
import com.ghosts.abyss.blackflash.BlackFlashPoints;
import com.ghosts.abyss.domain.surehit.SimpleDomainMastery;
import com.ghosts.abyss.domain.surehit.HollowWickerBasketEvents;
import com.ghosts.abyss.progression.AdvTechPoints;
import com.ghosts.abyss.reinforcement.ReinforcementData;
import com.ghosts.abyss.reinforcement.ReinforcementStat;
import com.ghosts.abyss.rct.RctProgression;
import com.ghosts.abyss.rct.RctPoints;
import com.ghosts.abyss.soul.SoulAwareness;
import com.ghosts.abyss.soul.SoulAwarenessPoints;
import net.minecraft.commands.Commands;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;

@Mod.EventBusSubscriber(modid="abyss",bus=Mod.EventBusSubscriber.Bus.FORGE)
public final class PhoneUnlocks {
    public static final int BLACK_FLASH=1,RCT=2,ASCENDANT=4,SOUL=8,SIMPLE_DOMAIN=16,FALLING_BLOSSOM=32,HWB=64;
    private static final String KEY="abyss_phone_unlocks",WITNESS="abyss_hwb_observed",HWB_UNLOCK="abyss_hwb_learned";
    private PhoneUnlocks(){}
    private static CompoundTag saved(Player p){var d=p.getPersistentData();if(!d.contains(Player.PERSISTED_NBT_TAG,10))d.put(Player.PERSISTED_NBT_TAG,new CompoundTag());return d.getCompound(Player.PERSISTED_NBT_TAG);}
    public static boolean fallingBlossom(ServerPlayer p){var a=p.server.getAdvancements().getAdvancement(new ResourceLocation("jujutsucraft","mastery_falling_blossom_emotion"));return a!=null&&p.getAdvancements().getOrStartProgress(a).isDone();}
    public static void unlockApp(ServerPlayer p,int app){saved(p).putInt(KEY,saved(p).getInt(KEY)|(app&15));PhoneUnlockNetwork.sync(p,mask(p));}
    public static int mask(ServerPlayer p){
        int flags=saved(p).getInt(KEY)&15;
        if(BlackFlashPoints.getExp(p)>0||BlackFlashPoints.getFatigueTier(p)>0||BlackFlashPoints.getEnergyTier(p)>0||BlackFlashPoints.getBrainTier(p)>0||BlackFlashPoints.getFocusTier(p)>0||BlackFlashPoints.getComposureTier(p)>0)flags|=BLACK_FLASH;
        if(RctProgression.level(p)>0||RctPoints.getExp(p)>0||RctPoints.getEfficiencyTier(p)>0||RctPoints.getProficiencyTier(p)>0||RctPoints.isOutputUnlocked(p)||RctPoints.isBurnoutUnlocked(p))flags|=RCT;
        if(SoulAwareness.getEarned(p)>0||SoulAwareness.getInnateBonus(p)>0||SoulAwarenessPoints.getAvailable(p)>0)flags|=SOUL;
        saved(p).putInt(KEY,flags);
        if(SimpleDomainMastery.learned(p))flags|=SIMPLE_DOMAIN;
        if(fallingBlossom(p))flags|=FALLING_BLOSSOM;
        if(p.getPersistentData().getBoolean("unlocked_hwb")||saved(p).getBoolean(HWB_UNLOCK))flags|=HWB;
        return flags;
    }
    private static boolean castingBasket(LivingEntity e){
        if(HollowWickerBasketEvents.protects(e))return true;
        if(e instanceof Player)return false;
        // NPC baskets now use the same authoritative protects() check above.
        // Do not count an unrelated Simple Domain effect as a witnessed basket.
        var fx=ForgeRegistries.MOB_EFFECTS.getValue(new ResourceLocation("jujutsucrafts","hollow_wicker_basket"));
        return fx!=null&&e.hasEffect(fx);
    }
    private static boolean canLearnHwb(ServerPlayer p){
        return p.isAlive()&&!p.isSpectator()&&ReinforcementData.available(p,ReinforcementStat.CE_EFFICIENCY);
    }
    public static boolean hasWitnessedHwb(ServerPlayer p){
        return saved(p).getBoolean(WITNESS)||p.getPersistentData().getBoolean("witnessed_hwb");
    }
    /** The permanent record and the legacy gameplay flags must agree, even after
     * a clone, login, or a late write by an older observation/quest path. */
    private static void migrate(ServerPlayer p){
        var s=saved(p);var d=p.getPersistentData();
        boolean unlocked=s.getBoolean(HWB_UNLOCK)||d.getBoolean("unlocked_hwb");
        boolean witnessed=unlocked||hasWitnessedHwb(p);
        boolean changed=d.getBoolean("unlocked_hwb")!=unlocked||d.getBoolean("witnessed_hwb")!=witnessed;
        s.putBoolean(HWB_UNLOCK,unlocked);s.putBoolean(WITNESS,witnessed);
        d.putBoolean("unlocked_hwb",unlocked);d.putBoolean("witnessed_hwb",witnessed);
        s.putBoolean("abyss_hwb_v2",true);
        if(changed)AdvTechPoints.sync(p);
    }
    public static boolean tryUnlockHwb(ServerPlayer p){
        migrate(p);
        var d=p.getPersistentData();var s=saved(p);
        if(s.getBoolean(HWB_UNLOCK))return true;
        if(!canLearnHwb(p)||!AbyssGamerules.isEnabled(p,AbyssGamerules.HOLLOW_WICKER_BASKET)
                ||!hasWitnessedHwb(p)||ReinforcementData.level(p,ReinforcementStat.CE_EFFICIENCY)<15)return false;
        s.putBoolean(HWB_UNLOCK,true);s.putBoolean(WITNESS,true);
        d.putBoolean("unlocked_hwb",true);d.putBoolean("witnessed_hwb",true);
        AdvTechPoints.sync(p);PhoneUnlockNetwork.sync(p,mask(p));
        p.displayClientMessage(Component.translatable("message.abyss.hwb_unlocked"),false);return true;
    }
    private static void witness(ServerPlayer p){
        if(!(p.level() instanceof ServerLevel level)||!canLearnHwb(p)||hasWitnessedHwb(p)||p.getPersistentData().getBoolean("unlocked_hwb"))return;
        for(var e:level.getEntitiesOfClass(LivingEntity.class,p.getBoundingBox().inflate(16),e->e!=p&&e.isAlive()&&castingBasket(e))){
            if(p.distanceToSqr(e)>256||!p.hasLineOfSight(e))continue;
            var direction=e.getEyePosition().subtract(p.getEyePosition());if(direction.lengthSqr()>.01&&p.getViewVector(1F).dot(direction.normalize())<.65)continue;
            saved(p).putBoolean(WITNESS,true);p.getPersistentData().putBoolean("witnessed_hwb",true);AdvTechPoints.sync(p);break;
        }
    }
    @SubscribeEvent public static void tick(TickEvent.PlayerTickEvent event){if(event.phase!=TickEvent.Phase.END||!(event.player instanceof ServerPlayer p)||p.tickCount%10!=0)return;migrate(p);SimpleDomainMastery.migrate(p);SimpleDomainMastery.tryLearn(p);witness(p);tryUnlockHwb(p);int mask=mask(p);if(!p.getPersistentData().contains("abyss_phone_last_mask")||p.getPersistentData().getInt("abyss_phone_last_mask")!=mask)PhoneUnlockNetwork.sync(p,mask);}
    @SubscribeEvent public static void login(PlayerEvent.PlayerLoggedInEvent e){if(e.getEntity() instanceof ServerPlayer p){migrate(p);SimpleDomainMastery.migrate(p);tryUnlockHwb(p);AdvTechPoints.sync(p);PhoneUnlockNetwork.sync(p,mask(p));}}
    @SubscribeEvent public static void respawn(PlayerEvent.PlayerRespawnEvent e){if(e.getEntity() instanceof ServerPlayer p){migrate(p);tryUnlockHwb(p);PhoneUnlockNetwork.sync(p,mask(p));AdvTechPoints.sync(p);}}
    @SubscribeEvent public static void dimension(PlayerEvent.PlayerChangedDimensionEvent e){if(e.getEntity() instanceof ServerPlayer p){migrate(p);tryUnlockHwb(p);AdvTechPoints.sync(p);PhoneUnlockNetwork.sync(p,mask(p));}}
    @SubscribeEvent public static void clone(PlayerEvent.Clone e){var old=saved(e.getOriginal());var next=saved(e.getEntity());for(String key:new String[]{KEY,WITNESS,HWB_UNLOCK,"abyss_hwb_v2"})if(old.contains(key))next.put(key,old.get(key).copy());if(e.getOriginal().getPersistentData().getBoolean("unlocked_hwb"))next.putBoolean(HWB_UNLOCK,true);if(e.getOriginal().getPersistentData().getBoolean("witnessed_hwb"))next.putBoolean(WITNESS,true);}
    @SubscribeEvent public static void commands(RegisterCommandsEvent e){var root=Commands.literal("abyss");String[] names={"blackflash","rct","ascendant","soul"};int[] flags={BLACK_FLASH,RCT,ASCENDANT,SOUL};for(int i=0;i<names.length;i++){final String name=names[i];final int flag=flags[i];root.then(Commands.literal("unlock"+name).requires(s->s.hasPermission(2)).executes(c->{var p=c.getSource().getPlayerOrException();unlockApp(p,flag);p.sendSystemMessage(Component.literal("Phone app unlocked: "+name));return 1;}));}root.then(Commands.literal("hwbstatus").executes(c->{
        var p=c.getSource().getPlayerOrException();
        var blocker=HollowWickerBasketEvents.activationBlocker(p);
        p.sendSystemMessage(Component.literal("Hollow Wicker Basket: "+(p.getPersistentData().getBoolean("unlocked_hwb")?"learned":"not learned")
                +" | Witnessed: "+hasWitnessedHwb(p)+" | CE Efficiency: "+ReinforcementData.level(p,ReinforcementStat.CE_EFFICIENCY)+"/15"
                +" | "+(HollowWickerBasketEvents.protects(p)?"Active":blocker==null?"Ready":blocker)));
        return 1;
    }));e.getDispatcher().register(root);}
}
