package com.ghosts.abyss.block;

import com.ghosts.abyss.Abyss;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

import java.util.function.Supplier;

public class ModBlocks {
    public static final DeferredRegister<Block> BLOCKS =
            DeferredRegister.create(ForgeRegistries.BLOCKS, Abyss.MOD_ID);
    public static final DeferredRegister<Item> ITEMS =
            DeferredRegister.create(ForgeRegistries.ITEMS, Abyss.MOD_ID);

    public static final RegistryObject<Block> DOMAIN_BARRIER =
            register("domain_barrier", () -> new DomainBlock(MapColor.COLOR_BLACK, SoundType.GLASS,false));
    public static final RegistryObject<Block> DOMAIN_INT =
            register("domain_int", DomainIntBlock::new);
    public static final RegistryObject<Block> DOMAIN_SAND =
            register("domain_sand", () -> new DomainBlock(MapColor.SAND, SoundType.SAND,true));
    public static final RegistryObject<Block> DEEP_BLUE =
            register("deep_blue", () -> new DomainBlock(MapColor.COLOR_BLUE,SoundType.SAND,true));
    public static final RegistryObject<Block> DOMAIN_SAND_BLACK =
            register("domain_sand_black", () -> new DomainBlock(MapColor.COLOR_BLACK, SoundType.SAND, false));
    public static final RegistryObject<Block> DOMAIN_GRAVEL =
            register("domain_gravel", () -> new DomainBlock(MapColor.STONE, SoundType.STONE,false));
    public static final RegistryObject<Block> DOMAIN_SANDSTONE =
            register("domain_sandstone", () -> new DomainBlock(MapColor.SAND, SoundType.STONE,true));
    public static final RegistryObject<Block> DOMAIN_FLOWER =
            register("domain_flower", () -> new DomainBlock(MapColor.COLOR_PINK, SoundType.GRASS,true));
    public static final RegistryObject<Block> DOMAIN_GRASS =
            register("domain_grass", DomainGrassBlock::new);
    public static final RegistryObject<Block> DOMAIN_SHORT_GRASS =
            register("domain_short_grass", DomainShortGrassBlock::new);
    public static final RegistryObject<Block> DOMAIN_PODZOL =
            register("domain_podzol", () -> new DomainBlock(MapColor.PODZOL, SoundType.GRASS,false));
    public static final RegistryObject<Block> DOMAIN_BLOOD =
            register("domain_blood", () -> new DomainBlock(MapColor.COLOR_RED, SoundType.NYLIUM,false));
    public static final RegistryObject<Block> DOMAIN_SNOW =
            register("domain_snow", () -> new DomainBlock(MapColor.SNOW, SoundType.SNOW,true));
    public static final RegistryObject<Block> DOMAIN_BONE =
            register("domain_bone", () -> new DomainBlock(MapColor.WOOL, SoundType.BONE_BLOCK,false));
    public static final RegistryObject<Block> DOMAIN_BIRCH =
            register("domain_birch", () -> new DomainBlock(MapColor.WOOD, SoundType.WOOD,false));
    public static final RegistryObject<Block> DOMAIN_WHITE =
            register("domain_white", () -> new DomainBlock(MapColor.SNOW, SoundType.STONE,true));
    public static final RegistryObject<Block> DOMAIN_BLACK =
            register("domain_black", () -> new DomainBlock(MapColor.COLOR_BLACK, SoundType.STONE,true));
    public static final RegistryObject<Block> DOMAIN_ROCK =
            register("domain_rock", () -> new DomainBlock(MapColor.STONE, SoundType.STONE,false));
    public static final RegistryObject<Block> DOMAIN_MOUNTAIN =
            register("domain_mountain", () -> new DomainBlock(MapColor.STONE, SoundType.STONE, true));
    public static final RegistryObject<Block> DOMAIN_MOUNTAIN_MAGMA =
            register("domain_mountain_magma", () -> new DomainBlock(MapColor.STONE, SoundType.STONE, true));
    public static final RegistryObject<Block> DOMAIN_MOUNTAIN_DEEPSLATE =
            register("domain_mountain_deepslate", () -> new DomainBlock(MapColor.STONE, SoundType.STONE, true));
    public static final RegistryObject<Block> DOMAIN_BLUE_SKY =
            register("domain_blue_sky", () -> new DomainBlock(MapColor.COLOR_LIGHT_BLUE, SoundType.GLASS,true));
    public static final RegistryObject<Block> DOMAIN_SKY_DAY =
            register("domain_sky_day", () -> new DomainSkyBlock(DomainSkyBlock.SkyType.DAY));
    public static final RegistryObject<Block> DOMAIN_SKY_NIGHT =
            register("domain_sky_night", () -> new DomainSkyBlock(DomainSkyBlock.SkyType.NIGHT));
    public static final RegistryObject<Block> DOMAIN_SKY_MAHITO =
            register("domain_sky_mahito", () -> new DomainSkyBlock(DomainSkyBlock.SkyType.MAHITO));
    public static final RegistryObject<Block> DOMAIN_SKY_BLACK =
            register("domain_sky_black", () -> new DomainSkyBlock(DomainSkyBlock.SkyType.BLACK));
    public static final RegistryObject<Block> DOMAIN_SKY_WHITE =
            register("domain_sky_white", () -> new DomainSkyBlock(DomainSkyBlock.SkyType.WHITE));
    public static final RegistryObject<Block> DOMAIN_SKY_INFINITE_VOID =
            register("domain_sky_infinite_void", () -> new DomainSkyBlock(DomainSkyBlock.SkyType.INFINITE_VOID));
    public static final RegistryObject<Block> DOMAIN_SKY_WOMB =
            register("domain_sky_womb", () -> new DomainSkyBlock(DomainSkyBlock.SkyType.WOMB));
    public static final RegistryObject<Block> DOMAIN_SKY_MOUNTAIN =
            register("domain_sky_mountain", () -> new DomainSkyBlock(DomainSkyBlock.SkyType.MOUNTAIN));
    public static final RegistryObject<Block> DOMAIN_SKY_GAMBLE =
            register("domain_sky_gamble", () -> new DomainSkyBlock(DomainSkyBlock.SkyType.GAMBLE));
    public static final RegistryObject<Block> DOMAIN_SKY_BLOODWATER =
            register("domain_sky_bloodwater", () -> new DomainSkyBlock(DomainSkyBlock.SkyType.BLOODWATER));
    public static final RegistryObject<Block> DOMAIN_SKY_SUKUNA =
            register("domain_sky_sukuna", () -> new DomainSkyBlock(DomainSkyBlock.SkyType.SUKUNA));
    public static final RegistryObject<Block> DOMAIN_SKY_ANGEL =
            register("domain_sky_angel", () -> new DomainSkyBlock(DomainSkyBlock.SkyType.ANGEL));
    public static final RegistryObject<Block> DOMAIN_SKY_PLUM =
            register("domain_sky_plum", () -> new DomainSkyBlock(DomainSkyBlock.SkyType.PLUM));
    public static final RegistryObject<Block> SEWER_GRATE =
            register("sewer_grate", SewerGrateBlock::new);

    private static RegistryObject<Block> register(String name, Supplier<Block> block) {
        RegistryObject<Block> reg = BLOCKS.register(name, block);
        ITEMS.register(name, () -> new BlockItem(reg.get(), new Item.Properties()));
        return reg;
    }

    public static void register(IEventBus bus) {
        BLOCKS.register(bus);
        ITEMS.register(bus);
    }
}