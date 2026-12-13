package com.ghosts.abyss;

import com.ghosts.abyss.item.*;
import com.ghosts.abyss.technique.TechniqueImprintCatalog;
import net.minecraft.world.item.Item;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;
import java.util.ArrayList;
import java.util.List;

public class ModItems {
    public static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, Abyss.MOD_ID);
    public static final RegistryObject<Item> BLOOD_BAG = ITEMS.register("blood_bag", BloodBagItem::new);
    public static final RegistryObject<Item> BINDING_VOW = ITEMS.register("binding_vow", BindingVowItem::new);
    public static final RegistryObject<Item> CURSED_FINGER = ITEMS.register("cursed_finger", CursedFingerItem::new);
    public static final RegistryObject<Item> COPY_ARM = ITEMS.register("copy_arm", () -> new CopyRemnantItem("Arm"));
    public static final RegistryObject<Item> COPY_LEG = ITEMS.register("copy_leg", () -> new CopyRemnantItem("Leg"));
    public static final RegistryObject<Item> JACOBS_TRUMPET = ITEMS.register("jacobs_trumpet", JacobsTrumpetItem::new);
    public static final RegistryObject<Item> BLINDFOLD = ITEMS.register("blindfold", HeadwearItem::new);
    public static final RegistryObject<Item> BLINDFOLD_BANDAGES = ITEMS.register("blindfold_bandages", HeadwearItem::new);
    public static final RegistryObject<Item> SUNGLASSES = ITEMS.register("sunglasses", HeadwearItem::new);
    public static final RegistryObject<Item> CHAIN_OF_A_THOUSAND_MILES = ITEMS.register("chain_of_a_thousand_miles", () -> new ChainVisualItem(false));
    public static final RegistryObject<Item> COMBINED_CHAIN = ITEMS.register("combined_chain_of_a_thousand_miles_and_inverted_spear_of_heaven", () -> new ChainVisualItem(true));
    public static final RegistryObject<Item> IMPRINT_INFINITY = ITEMS.register("imprint_infinity", () -> new TechniqueImprintItem(2));
    public static final RegistryObject<Item> IMPRINT_SHRINE = ITEMS.register("imprint_shrine", () -> new TechniqueImprintItem(1));
    public static final RegistryObject<Item> IMPRINT_SHADOWS = ITEMS.register("imprint_shadows", () -> new TechniqueImprintItem(6));
    public static final RegistryObject<Item> IMPRINT_SOUL = ITEMS.register("imprint_soul", () -> new TechniqueImprintItem(15));
    public static final RegistryObject<Item> IMPRINT_COPY = ITEMS.register("imprint_copy", () -> new TechniqueImprintItem(5));
    public static final List<RegistryObject<Item>> NEW_IMPRINTS = registerNewImprints();
    private static List<RegistryObject<Item>> registerNewImprints() {
        List<RegistryObject<Item>> items = new ArrayList<>();
        for (var entry : TechniqueImprintCatalog.ENTRIES) {
            if (TechniqueImprintCatalog.isOriginal(entry.id())) continue;
            items.add(ITEMS.register(entry.itemId(), () -> new TechniqueImprintItem(entry.id())));
        }
        return List.copyOf(items);
    }
}
