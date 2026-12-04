package com.ghosts.abyss.blood;

import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid="abyss",bus=Mod.EventBusSubscriber.Bus.FORGE)
public final class BloodManipulationEvents {
    private static final String PAID = "abyss_blood_paid_skill";
    private BloodManipulationEvents() {}
    @SubscribeEvent public static void track(TickEvent.PlayerTickEvent e) {
        if(e.phase==TickEvent.Phase.END && e.player instanceof ServerPlayer p && p.getPersistentData().getInt(PAID)!=(int)p.getPersistentData().getDouble("skill")) p.getPersistentData().remove(PAID);
    }
    public static boolean canPay(ServerPlayer p,int skill) {
        float hp=BloodGradeScaling.selfCost(p,skill);
        return hp<=0||BloodConsumption.immune(p)||p.getHealth()>hp
            ||(skill!=1006&&(BloodReserveManager.ball(p)!=null||BloodReserveManager.hasInventoryBag(p)));
    }
    public static boolean payCast(ServerPlayer p,int skill){
        float hp=BloodGradeScaling.selfCost(p,skill);
        if(hp<=0)return true;
        var d=p.getPersistentData();
        if(d.getInt(PAID)==skill)return true;
        boolean paid=BloodConsumption.immune(p)||(skill!=1006&&BloodReserveManager.consumeForOtherSkill(p))||BloodConsumption.pay(p,hp);
        if(paid)d.putInt(PAID,skill);
        return paid;
    }
    @SubscribeEvent public static void clone(PlayerEvent.Clone e){
        if(DeathWombPainting.is(e.getOriginal()))DeathWombPainting.set(e.getEntity(),true);
        e.getEntity().getPersistentData().remove("abyss_blood_last_skill");
        e.getEntity().getPersistentData().remove("abyss_blood_last_count");
        e.getEntity().getPersistentData().remove(PAID);
    }
}
