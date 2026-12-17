package com.ghosts.abyss.domain.sync;

import com.ghosts.abyss.Abyss;
import com.ghosts.abyss.domain.open.OpenDomain;
import java.util.List;
import net.minecraft.advancements.Advancement;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.registries.ForgeRegistries;

/** Open-domain witnessing remains here. PhoneUnlocks owns all HWB learning. */
public final class DomainObservationEvents {
    private static final List<String> OPEN_DOMAIN_NPC_TYPES=List.of(
            "jujutsucraft:kenjaku","jujutsucraft:sukuna","jujutsucraft:sukuna_fushiguro","jujutsucraft:sukuna_perfect");
    private DomainObservationEvents(){}
    public static void onPlayerTick(ServerPlayer player){checkWitnessedOpenDomain(player);}
    private static void checkWitnessedOpenDomain(ServerPlayer player){
        if(player.getPersistentData().getBoolean("witnessed_open_domain")||!(player.level() instanceof ServerLevel)
                ||!hasAdvancement(player,"jujutsucraft:sorcerer_grade_special"))return;
        Vec3 pos=player.position();
        List<Entity> nearby=player.level().getEntities(player,new AABB(pos,pos).inflate(100.0D),e->isOpenDomainActive(e,player));
        if(!nearby.isEmpty()){
            player.getPersistentData().putBoolean("witnessed_open_domain",true);
            player.displayClientMessage(Component.translatable("message.abyss.open_domain_witnessed"),true);
            Abyss.LOGGER.debug("{} witnessed an Open Domain.",player.getDisplayName().getString());
            OpenDomain.sync(player);
        }
    }
    private static boolean isOpenDomainActive(Entity entity,ServerPlayer observer){
        if(entity instanceof ServerPlayer other&&other!=observer)return other.getPersistentData().getBoolean("open_domain");
        ResourceLocation type=ForgeRegistries.ENTITY_TYPES.getKey(entity.getType());
        if(type==null||!OPEN_DOMAIN_NPC_TYPES.contains(type.toString()))return false;
        return entity instanceof LivingEntity living&&living.getActiveEffects().stream().anyMatch(effect->{
            ResourceLocation loc=ForgeRegistries.MOB_EFFECTS.getKey(effect.getEffect());
            return loc!=null&&loc.toString().equals("jujutsucraft:domain_expansion");
        });
    }
    private static boolean hasAdvancement(ServerPlayer player,String id){
        Advancement adv=player.server.getAdvancements().getAdvancement(new ResourceLocation(id));
        return adv!=null&&player.getAdvancements().getOrStartProgress(adv).isDone();
    }
}
