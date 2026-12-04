package com.ghosts.abyss.domain.decorations;

import com.ghosts.abyss.domain.clash.DomainClashParticipants;
import com.ghosts.abyss.domain.core.DomainInstance;
import net.minecraft.server.level.ServerLevel;
import net.mcreator.jujutsucraft.init.JujutsucraftModEntities;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.registries.ForgeRegistries;
import virtuoel.pehkui.api.ScaleTypes;
import java.lang.reflect.Field;
import java.util.UUID;

final class YutaDecorations {
    private YutaDecorations() {}

    private static final int YUTA_SWORDS = 120;
    private static final int YUTA_GRAVESTONES = 42;
    private static final int YUTA_AWAJI_KNOTS = 19;
    private static final double YUTA_FLOOR_RADIUS = 54.0;
    private static final double YUTA_KNOT_RADIUS = 59.0;

    static void spawnYutaDecorations(ServerLevel level, DomainInstance inst,
                                      DomainClashParticipants.Participant participant) {
        UUID casterId = participant.entityId;
        // Mark before spawning so repeated sync calls cannot create duplicates.
        if (inst.yutaDecorationsSpawned.contains(casterId)) return;
        inst.yutaDecorationsSpawned.add(casterId);
        RandomSource random = level.random;
        double centerX = inst.arenaCenter.getX() + 0.5;
        double centerY = inst.arenaCenter.getY() + 1.0;
        double centerZ = inst.arenaCenter.getZ() + 0.5;

        // Swords, including JC's decoration data accessor and equipment slot.
        EntityType<?> swordType = JujutsucraftModEntities.ENTITY_ITEM.get();
        Item swordItem = ForgeRegistries.ITEMS.getValue(new ResourceLocation("jujutsucraft", "sword_okkotsu_yuta"));
        EntityDataAccessor<Boolean> swordDecorationAccessor = getYutaSwordDecorationAccessor();
        if (swordItem != null && swordDecorationAccessor != null) {
            for (int i = 0; i < YUTA_SWORDS; i++) {
                double angle = random.nextDouble() * Math.PI * 2.0;
                double radius = Math.sqrt(random.nextDouble()) * YUTA_FLOOR_RADIUS;
                double x = centerX + Math.cos(angle) * radius;
                double z = centerZ + Math.sin(angle) * radius;
                float yaw = random.nextFloat() * 360.0F;
                float pitch = (random.nextFloat() - 0.5F) * 30.0F;
                double y = centerY - Math.sin(Math.toRadians(Math.abs(pitch * 3.0F))) - 0.5;
                Entity sword = swordType.create(level);
                if (sword == null) continue;
                sword.moveTo(x, y, z, yaw, pitch);
                sword.setNoGravity(true);
                sword.setInvulnerable(true);
                if (sword instanceof Mob mob) mob.setNoAi(true);
                if (sword instanceof LivingEntity living) {
                    living.setYHeadRot(yaw);
                    living.setItemSlot(EquipmentSlot.HEAD, new ItemStack(swordItem));
                }
                try {
                    sword.getEntityData().set(swordDecorationAccessor, true);
                } catch (Exception ignored) {
                    continue;
                }
                markYutaDecoration(sword, casterId);
                level.addFreshEntity(sword);
            }
        }

        // Crosses / gravestones.
        EntityType<?> gravestoneType = JujutsucraftModEntities.GRAVESTONE_4.get();
        for (int i = 0; i < YUTA_GRAVESTONES; i++) {
            double angle = random.nextDouble() * Math.PI * 2.0;
            double radius = 12.0 + Math.sqrt(random.nextDouble()) * 40.0;
            double x = centerX + Math.cos(angle) * radius;
            double z = centerZ + Math.sin(angle) * radius;
            double y = centerY - 1.0 - random.nextDouble();
            float yaw = random.nextFloat() * 360.0F;
            float pitch = (random.nextFloat() - 0.5F) * 70.0F;
            Entity gravestone = gravestoneType.create(level);
            if (gravestone == null) continue;
            gravestone.moveTo(x, y, z, yaw, pitch);
            gravestone.setNoGravity(true);
            gravestone.setInvulnerable(true);
            if (gravestone instanceof Mob mob) mob.setNoAi(true);
            if (gravestone instanceof LivingEntity living) living.setYHeadRot(yaw);
            markYutaDecoration(gravestone, casterId);
            level.addFreshEntity(gravestone);
        }

        // Awaji knots, tangentially rotated and scaled 2x.
        EntityType<?> knotType = JujutsucraftModEntities.ENTITY_AWAJI_KNOT.get();
        for (int i = 0; i < YUTA_AWAJI_KNOTS; i++) {
            double angle = (Math.PI * 2.0 * i) / YUTA_AWAJI_KNOTS;
            double x = centerX + Math.cos(angle) * YUTA_KNOT_RADIUS;
            double z = centerZ + Math.sin(angle) * YUTA_KNOT_RADIUS;
            float yaw = (float) Math.toDegrees(angle) + 90.0F;
            Entity knot = knotType.create(level);
            if (knot == null) continue;
            knot.moveTo(x, centerY, z, yaw, 0.0F);
            knot.setNoGravity(true);
            knot.setInvulnerable(true);
            ScaleTypes.BASE.getScaleData(knot).setScale(2.0F);
            if (knot instanceof Mob mob) mob.setNoAi(true);
            if (knot instanceof LivingEntity living) living.setYHeadRot(yaw);
            markYutaDecoration(knot, casterId);
            level.addFreshEntity(knot);
        }
    }

    private static void markYutaDecoration(Entity entity, UUID casterId) {
        entity.getPersistentData().putBoolean("abyss_domain_decoration", true);
        entity.getPersistentData().putUUID("abyss_decoration_owner", casterId);
        // Preserve Jujutsucraft's original ownership conventions.
        entity.getPersistentData().putString("OWNER_UUID", casterId.toString());
    }

    private static EntityDataAccessor<Boolean> getYutaSwordDecorationAccessor() {
        try {
            Class<?> cls = Class.forName("net.mcreator.jujutsucraft.entity.EntityItemEntity");
            Field field = cls.getDeclaredField("DATA_domain_decoration");
            field.setAccessible(true);
            @SuppressWarnings("unchecked")
            EntityDataAccessor<Boolean> accessor = (EntityDataAccessor<Boolean>) field.get(null);
            return accessor;
        } catch (Exception e) {
            return null;
        }
    }
}
