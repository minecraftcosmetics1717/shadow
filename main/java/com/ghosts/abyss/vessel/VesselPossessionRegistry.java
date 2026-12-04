package com.ghosts.abyss.vessel;

import com.ghosts.abyss.entity.VesselBodyEntity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraftforge.event.entity.EntityAttributeCreationEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

@Mod.EventBusSubscriber(modid = "abyss", bus = Mod.EventBusSubscriber.Bus.MOD)
public final class VesselPossessionRegistry {
    public static final DeferredRegister<EntityType<?>> ENTITIES =
            DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, "abyss");

    public static final RegistryObject<EntityType<VesselBodyEntity>> BODY = ENTITIES.register(
            "vessel_body", () -> EntityType.Builder.<VesselBodyEntity>of(VesselBodyEntity::new, MobCategory.MISC)
                    .sized(0.6F, 1.8F).noSummon().noSave()
                    .clientTrackingRange(12).updateInterval(1).build("abyss:vessel_body"));

    @SubscribeEvent public static void onAttributes(EntityAttributeCreationEvent event) {
        event.put(BODY.get(), VesselBodyEntity.createAttributes().build());
    }
    private VesselPossessionRegistry() {}
}
