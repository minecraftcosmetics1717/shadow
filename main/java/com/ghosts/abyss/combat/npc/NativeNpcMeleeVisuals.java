package com.ghosts.abyss.combat.npc;

import com.ghosts.abyss.combat.CombatProfiles;
import net.mcreator.jujutsucraft.entity.EntityAttackSlashEntity;
import net.mcreator.jujutsucraft.entity.EntityAttackStrikeEntity;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;
import java.util.UUID;

/** Cosmetic-only replacement of native generic melee FX. No changes to AI, damage or sounds. */
@Mod.EventBusSubscriber(modid = "abyss", bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class NativeNpcMeleeVisuals {
    private NativeNpcMeleeVisuals() {}

    private static boolean ordinary(double skill) {
        if (!Double.isFinite(skill)) return false;
        return (skill >= 100D && skill % 100D >= 0D && skill % 100D <= 2D)
                || skill == -100D || skill == -99D || skill == -98D;
    }

    @SubscribeEvent
    public static void replaceVisual(EntityJoinLevelEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level) || event.loadedFromDisk()) return;
        var visual = event.getEntity();
        boolean slash = visual.getClass() == EntityAttackSlashEntity.class;
        if (!slash && visual.getClass() != EntityAttackStrikeEntity.class) return;
        // SetRangedAmmoProcedure writes OWNER_UUID before the native visual is added.
        String ownerId = visual.getPersistentData().getString("OWNER_UUID");
        if (ownerId.isEmpty()) return;
        UUID id;
        try { id = UUID.fromString(ownerId); } catch (IllegalArgumentException ignored) { return; }
        if (!(level.getEntity(id) instanceof Mob mob) || !mob.isAlive()) return;
        ResourceLocation ownerType = ForgeRegistries.ENTITY_TYPES.getKey(mob.getType());
        if (ownerType == null || !ownerType.getNamespace().equals("jujutsucraft")) return;
        if (!ordinary(mob.getPersistentData().getDouble("skill"))) return;
        // Native flame visuals have an additional sound and remain special.
        if ("flame".equals(visual.getPersistentData().getString("color3"))) return;
        ItemStack held = mob.getMainHandItem();
        int type = profile(held, slash);
        int variant = (int) Math.round(mob.getPersistentData().getDouble("cnt4"));
        int index = Math.floorMod(variant - 1, 2);
        boolean offHand = type == CombatProfiles.FIST && index == 1;
        NativeNpcVisualNetwork.send(mob, new NativeNpcVisualNetwork.Swing(mob.getId(), mob.getUUID(),
                type, index, offHand, mob.getEyePosition().add(0D, -.38D, 0D),
                visual.getYRot(), visual.getXRot()));
        event.setCanceled(true);
    }

    private static int profile(ItemStack held, boolean slash) {
        if (held.isEmpty()) return CombatProfiles.FIST;
        ResourceLocation id = ForgeRegistries.ITEMS.getKey(held.getItem());
        if (id != null) {
            if (id.getPath().equals("sharpened_playful_cloud")) return CombatProfiles.SHARPENED_PLAYFUL_CLOUD;
            if (id.getPath().equals("playful_cloud")) return CombatProfiles.PLAYFUL_CLOUD;
            if (id.getPath().equals("sword_kusakabe")) return CombatProfiles.SWORD;
        }
        int type = CombatProfiles.type(held);
        return type == CombatProfiles.FIST && slash ? CombatProfiles.SWORD : type;
    }
}
