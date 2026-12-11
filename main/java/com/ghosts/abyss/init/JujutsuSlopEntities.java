package com.ghosts.abyss.init;

import com.ghosts.abyss.entity.HakariScenarioActor;
import com.ghosts.abyss.angel.JacobsLadderPillarEntity;
import com.ghosts.abyss.entity.PiercingBloodEntity;
import com.ghosts.abyss.entity.RockEntity;
import com.ghosts.abyss.entity.ThrownBloodBagEntity;
import com.ghosts.abyss.ishigori.beam.DischargeBeamEntity;
import com.ghosts.abyss.ishigori.beam.MultipleDischargeEntity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public class JujutsuSlopEntities {
    public static final DeferredRegister<EntityType<?>> ENTITY_TYPES = DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, "abyss");
    public static final RegistryObject<EntityType<RockEntity>> ROCK = ENTITY_TYPES.register("rock", () -> EntityType.Builder.<RockEntity>of(RockEntity::new, MobCategory.MISC).sized(.4F,.4F).clientTrackingRange(8).updateInterval(1).build("rock"));
    public static final RegistryObject<EntityType<PiercingBloodEntity>> PIERCING_BLOOD = ENTITY_TYPES.register("piercing_blood", () -> EntityType.Builder.<PiercingBloodEntity>of(PiercingBloodEntity::new, MobCategory.MISC).sized(.1F,.1F).noSummon().clientTrackingRange(8).updateInterval(1).build("piercing_blood"));
    public static final RegistryObject<EntityType<HakariScenarioActor>> HAKARI_SCENARIO_ACTOR = ENTITY_TYPES.register("hakari_scenario_actor", () -> EntityType.Builder.<HakariScenarioActor>of(HakariScenarioActor::new, MobCategory.MISC).sized(.6F,1.8F).noSummon().noSave().fireImmune().clientTrackingRange(10).updateInterval(1).build("hakari_scenario_actor"));
    public static final RegistryObject<EntityType<ThrownBloodBagEntity>> THROWN_BLOOD_BAG = ENTITY_TYPES.register("thrown_blood_bag", () -> EntityType.Builder.<ThrownBloodBagEntity>of(ThrownBloodBagEntity::new, MobCategory.MISC).sized(.25F,.3F).noSummon().clientTrackingRange(8).updateInterval(1).build("thrown_blood_bag"));
    public static final RegistryObject<EntityType<DischargeBeamEntity>> DISCHARGE_BEAM = ENTITY_TYPES.register("discharge_beam", () -> EntityType.Builder.<DischargeBeamEntity>of(DischargeBeamEntity::new, MobCategory.MISC).sized(.1F,.1F).noSummon().noSave().fireImmune().clientTrackingRange(12).updateInterval(1).build("discharge_beam"));
    public static final RegistryObject<EntityType<MultipleDischargeEntity>> MULTIPLE_DISCHARGE = ENTITY_TYPES.register("multiple_discharge", () -> EntityType.Builder.<MultipleDischargeEntity>of(MultipleDischargeEntity::new, MobCategory.MISC).sized(.1F,.1F).noSummon().noSave().fireImmune().clientTrackingRange(12).updateInterval(1).build("multiple_discharge"));
    public static final RegistryObject<EntityType<JacobsLadderPillarEntity>> JACOBS_LADDER_PILLAR = ENTITY_TYPES.register("jacobs_ladder_pillar", () -> EntityType.Builder.<JacobsLadderPillarEntity>of(JacobsLadderPillarEntity::new, MobCategory.MISC).sized(.1F,.1F).noSummon().noSave().fireImmune().clientTrackingRange(12).updateInterval(1).build("jacobs_ladder_pillar"));
}
