package com.ghosts.abyss.combat.npc;

import net.mcreator.jujutsucraft.entity.FushiguroTojiEntity;
import net.mcreator.jujutsucraft.entity.GojoSatoruEntity;
import net.mcreator.jujutsucraft.entity.GojoSatoruSchoolDaysEntity;
import net.mcreator.jujutsucraft.init.JujutsucraftModItems;
import net.mcreator.jujutsucraft.init.JujutsucraftModMobEffects;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import java.util.Map;
import java.util.WeakHashMap;

/** Give a native weapon choice two further attacks before letting JC choose again. */
public final class TojiWeaponRetention {
    private TojiWeaponRetention(){}
    private static final String HOLD="abyss_toji_weapon_hold_remaining";
    private static final int FOLLOW_UPS=2;
    private static final Map<FushiguroTojiEntity,Snapshot> BEFORE=new WeakHashMap<>();
    private record Snapshot(ItemStack stack,boolean weapon1,boolean weapon2,boolean weapon3,int remaining){}
    private static boolean nativeTool(ItemStack stack){
        return stack.is(JujutsucraftModItems.PLAYFUL_CLOUD.get())||stack.is(JujutsucraftModItems.INVERTED_SPEAR_OF_HEAVEN.get())||stack.is(JujutsucraftModItems.SPLIT_SOUL_KATANA.get());
    }
    public static void before(Entity entity){
        if(!(entity instanceof FushiguroTojiEntity toji)||!(toji.level() instanceof ServerLevel))return;
        BEFORE.remove(toji);
        var data=toji.getPersistentData();
        if(data.getDouble("skill")!=0D||TojiChainCombat.active(toji))return;
        BEFORE.put(toji,new Snapshot(toji.getMainHandItem(),data.getBoolean("HasWeapon1"),data.getBoolean("HasWeapon2"),data.getBoolean("HasWeapon3"),data.getInt(HOLD)));
    }
    public static void after(Entity entity){
        if(!(entity instanceof FushiguroTojiEntity toji)||!(toji.level() instanceof ServerLevel))return;
        Snapshot s=BEFORE.remove(toji);if(s==null||TojiChainCombat.active(toji))return;
        var data=toji.getPersistentData();
        if(data.getDouble("skill")==0D||!toji.getItemBySlot(EquipmentSlot.CHEST).is(JujutsucraftModItems.CURSED_SPIRIT_ARMOURY_CHESTPLATE.get()))return;
        ItemStack selected=toji.getMainHandItem();
        if(!nativeTool(selected))return;
        var target=toji.getTarget();
        boolean infinity=target instanceof GojoSatoruEntity||target instanceof GojoSatoruSchoolDaysEntity
                ||target!=null&&target.hasEffect(JujutsucraftModMobEffects.INFINITY_EFFECT.get());
        if(infinity){data.putInt(HOLD,0);return;} // keep JC's immediate spear priority
        if(nativeTool(s.stack)&&s.remaining>0){
            // Undo only the native choice this time, not any other AI or skill data.
            if(selected!=s.stack){
                toji.setItemInHand(InteractionHand.MAIN_HAND,s.stack);
                data.putBoolean("HasWeapon1",s.weapon1);data.putBoolean("HasWeapon2",s.weapon2);data.putBoolean("HasWeapon3",s.weapon3);
            }
            data.putInt(HOLD,s.remaining-1);
        }else data.putInt(HOLD,FOLLOW_UPS);
    }
}
