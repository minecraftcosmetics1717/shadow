package com.ghosts.abyss.domain.surehit;

import com.ghosts.abyss.domain.core.DomainDimension;
import com.ghosts.abyss.domain.core.DomainInstance;
import net.mcreator.jujutsucraft.procedures.ChimeraShadowGardenSetProcedure;
import com.ghosts.abyss.tenshadows.MahoragaAdaptation;
import net.mcreator.jujutsucraft.init.JujutsucraftModMobEffects;
import net.mcreator.jujutsucraft.procedures.LogicAttackDomainProcedure;
import net.minecraft.advancements.Advancement;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.registries.ForgeRegistries;
import virtuoel.pehkui.api.ScaleTypes;

import java.util.ArrayList;
import java.util.List;

public final class ChimeraShadowGardenSureHit {
    private static final int MAX_SUMMONS = 15;
    private static final int SPAWN_INTERVAL = 40;
    private static final int SHADOW_PACK_SIZE = 8;
    private static final String SHADOW_DOG_ID = "jujutsucrafts:divine_dog_shadow";
    public static final String SHADOW_PACK_FLAG = "abyss_chimera_shadow_pack";
    private static final int SPAWN_RADIUS = 48;
    private static final int DEER_SPAWN_RADIUS = 5;

    private record Summon(String entityId, int nbtNumber, String advancement, int perTypeLimit) {}
    private static final List<Summon> POOL = List.of(
            new Summon("divine_dog_white", 1, "skill_divine_dogs", 3),
            new Summon("divine_dog_black", 2, "skill_divine_dogs", 3),
            new Summon("divine_dog_totality", 3, "skill_divine_dog_totality", 2),
            new Summon(SHADOW_DOG_ID, 3, "skill_divine_dog_totality", 1),
            new Summon("nue", 4, "skill_nue", 3),
            new Summon("great_serpent", 5, "skill_great_serpent", 2),
            new Summon("toad_2", 6, "skill_toad", 5),
            new Summon("max_elephant", 7, "skill_max_elephant", 2),
            new Summon("round_deer", 9, "skill_round_deer", 1),
            new Summon("piercing_ox", 10, "skill_piercing_ox", 2),
            new Summon("tiger_funeral", 11, "skill_tiger_funeral", 2),
            new Summon("eight_handled_sword_divergent_sila_divine_general_mahoraga", 14, "skill_mahoraga", 3)
    );

    private ChimeraShadowGardenSureHit() {}

    public static void tick(ServerLevel level, DomainInstance inst, LivingEntity owner) {
        if (level == null || inst == null || owner == null) return;
        AABB arena = new AABB(inst.arenaCenter).inflate(DomainDimension.INNER_RADIUS);
        List<LivingEntity> living = level.getEntitiesOfClass(LivingEntity.class, arena, LivingEntity::isAlive);
        // Preserve the existing sure-hit's movement suppression.
        for (LivingEntity target : living) {
            if (!LogicAttackDomainProcedure.execute(level, owner, target)) continue;
            target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 10, 5, false, false));
            target.removeEffect(MobEffects.MOVEMENT_SPEED);
            target.removeEffect(MobEffects.JUMP);
        }
        // Reuse the existing list rather than adding one large query per shikigami.
        ChimeraShikigamiBehavior.tick(level, owner, living);

        long now = level.getGameTime();
        if (now < inst.nextChimeraSpawnTick) return;
        inst.nextChimeraSpawnTick = now + SPAWN_INTERVAL;

        List<LivingEntity> active = new ArrayList<>();
        for (LivingEntity e : living) {
            if (e.getPersistentData().getBoolean("domain_entity")
                    && owner.getStringUUID().equals(e.getPersistentData().getString("OWNER_UUID"))) active.add(e);
        }
        int regularSummonCount = 0;
        EntityType<?> toadType = getEntityType("toad_2");
        EntityType<?> shadowType = getEntityType(SHADOW_DOG_ID);
        boolean hasPack = false;
        for (LivingEntity summoned : active) {
            if (summoned.getType() == toadType) continue;
            if (shadowType != null && summoned.getType() == shadowType
                    && summoned.getPersistentData().getBoolean(SHADOW_PACK_FLAG)) {
                hasPack = true;
                continue;
            }
            regularSummonCount++;
        }
        if (hasPack) regularSummonCount++;

        List<Summon> eligible = new ArrayList<>();
        for (Summon summon : POOL) {
            if (!isUnlocked(owner, summon)) continue;
            if (summon.entityId().equals(SHADOW_DOG_ID) && !canUseShadowDogs(owner)) continue;
            EntityType<?> type = getEntityType(summon.entityId());
            if (type == null) continue;
            int existing = 0;
            for (LivingEntity entity : active) if (entity.getType() == type) existing++;
            if (summon.entityId().equals(SHADOW_DOG_ID)) existing = hasPack ? 1 : existing;
            boolean isToad = summon.entityId().equals("toad_2");
            if (existing < summon.perTypeLimit() && (isToad || regularSummonCount < MAX_SUMMONS)) eligible.add(summon);
        }
        if (eligible.isEmpty()) return;
        // Uniform random selection, including Round Deer; no guaranteed or weighted spawn.
        spawn(level, inst, owner, eligible.get(level.random.nextInt(eligible.size())));
    }

    private static boolean isUnlocked(LivingEntity owner, Summon summon) {
        double state = owner.getPersistentData().getDouble("TenShadowsTechnique" + summon.nbtNumber());
        if (state <= -2D) return false; // destroyed
        if (summon.nbtNumber() == 1 || summon.nbtNumber() == 2 || state == 1D) return true;
        // -1 alone does not prove taming. An earned advancement does, including
        // when the player's tamed ordinary summon is already out.
        if (owner instanceof ServerPlayer player) {
            Advancement adv = player.getServer().getAdvancements().getAdvancement(
                    new ResourceLocation("jujutsucraft", summon.advancement()));
            return adv != null && player.getAdvancements().getOrStartProgress(adv).isDone();
        }
        return false;
    }

    private static boolean canUseShadowDogs(LivingEntity owner) {
        // Match JC-S's ordinary special-grade/Sukuna unlock; the domain
        // does not require crouching or a separate manual cast.
        if (owner.hasEffect(JujutsucraftModMobEffects.SUKUNA_EFFECT.get())) return true;
        if (!(owner instanceof ServerPlayer player)) return false;
        Advancement adv = player.getServer().getAdvancements().getAdvancement(
                new ResourceLocation("jujutsucraft", "sorcerer_grade_special"));
        return adv != null && player.getAdvancements().getOrStartProgress(adv).isDone();
    }

    private static EntityType<?> getEntityType(String name) {
        ResourceLocation id = name.contains(":") ? new ResourceLocation(name)
                : new ResourceLocation("jujutsucraft", name);
        // In a base-JC-only installation the optional JC-S entry is skipped.
        return ForgeRegistries.ENTITY_TYPES.containsKey(id) ? ForgeRegistries.ENTITY_TYPES.getValue(id) : null;
    }

    private static boolean inside(BlockPos pos, BlockPos center, int radius) {
        long dx = (long)pos.getX() - center.getX();
        long dz = (long)pos.getZ() - center.getZ();
        return dx * dx + dz * dz <= (long)radius * radius;
    }

    private static void spawn(ServerLevel level, DomainInstance inst, LivingEntity owner, Summon summon) {
        EntityType<?> type = getEntityType(summon.entityId());
        if (type == null) return;
        if (summon.entityId().equals(SHADOW_DOG_ID)) {
            spawnShadowPack(level, inst, owner, type);
            return;
        }
        boolean deer = summon.entityId().equals("round_deer");
        for (int attempt = 0; attempt < 20; attempt++) {
            BlockPos pos;
            if (deer && attempt < 14) {
                // Spawn near the caster on the arena floor when possible.
                int dx = level.random.nextInt(DEER_SPAWN_RADIUS * 2 + 1) - DEER_SPAWN_RADIUS;
                int dz = level.random.nextInt(DEER_SPAWN_RADIUS * 2 + 1) - DEER_SPAWN_RADIUS;
                int distance = dx * dx + dz * dz;
                if (distance < 4 || distance > DEER_SPAWN_RADIUS * DEER_SPAWN_RADIUS) continue;
                pos = new BlockPos(owner.blockPosition().getX() + dx, inst.arenaCenter.getY() + 1,
                        owner.blockPosition().getZ() + dz);
                if (!inside(pos, inst.arenaCenter, DomainDimension.INNER_RADIUS - 3)) continue;
            } else {
                int dx = level.random.nextInt(SPAWN_RADIUS * 2 + 1) - SPAWN_RADIUS;
                int dz = level.random.nextInt(SPAWN_RADIUS * 2 + 1) - SPAWN_RADIUS;
                if (dx * dx + dz * dz > SPAWN_RADIUS * SPAWN_RADIUS) continue;
                pos = inst.arenaCenter.offset(dx, 1, dz);
            }
            if (!level.getBlockState(pos).isAir() || !level.getBlockState(pos.above()).isAir()) continue;
            Entity summoned = type.create(level);
            if (summoned == null) return;
            summoned.moveTo(pos.getX() + .5D, pos.getY(), pos.getZ() + .5D,
                    level.random.nextFloat() * 360F, 0F);
            if (deer && !level.noCollision(summoned)) continue;
            prepareSummon(level, owner, summoned, summon.entityId());
            if (level.addFreshEntity(summoned)) return;
        }
    }

    private static void spawnShadowPack(ServerLevel level, DomainInstance inst, LivingEntity owner, EntityType<?> type) {
        // One randomly placed group; each member finds a separate free position.
        BlockPos center = null;
        for (int attempt = 0; attempt < 20; attempt++) {
            int dx = level.random.nextInt(2 * SPAWN_RADIUS + 1) - SPAWN_RADIUS;
            int dz = level.random.nextInt(2 * SPAWN_RADIUS + 1) - SPAWN_RADIUS;
            if (dx * dx + dz * dz > SPAWN_RADIUS * SPAWN_RADIUS) continue;
            BlockPos pos = inst.arenaCenter.offset(dx, 1, dz);
            if (level.getBlockState(pos).isAir() && level.getBlockState(pos.above()).isAir()) {
                center = pos;
                break;
            }
        }
        if (center == null) return;
        for (int dog = 0; dog < SHADOW_PACK_SIZE; dog++) {
            for (int attempt = 0; attempt < 16; attempt++) {
                BlockPos pos = center.offset(level.random.nextInt(7) - 3, 0, level.random.nextInt(7) - 3);
                if (!inside(pos, inst.arenaCenter, DomainDimension.INNER_RADIUS - 3)
                        || !level.getBlockState(pos).isAir() || !level.getBlockState(pos.above()).isAir()) continue;
                Entity summoned = type.create(level);
                if (!(summoned instanceof Mob mob)) return;
                mob.moveTo(pos.getX() + .5D, pos.getY(), pos.getZ() + .5D,
                        level.random.nextFloat() * 360F, 0F);
                if (!level.noCollision(mob)) continue;
                prepareSummon(level, owner, mob, SHADOW_DOG_ID);
                var data = mob.getPersistentData();
                data.putBoolean(SHADOW_PACK_FLAG, true);
                data.putDouble("BaseCursePower", 0D);
                data.putDouble("cntlife", 0D);
                if (level.addFreshEntity(mob)) break;
            }
        }
    }

    private static void prepareSummon(ServerLevel level, LivingEntity owner, Entity summoned, String entityId) {
        if (owner.getPersistentData().getDouble("friend_num") == 0D) {
            owner.getPersistentData().putDouble("friend_num", level.random.nextDouble());
        }
        // Retain the previous spawn pipeline and native ownership/scaling.
        ChimeraShadowGardenSetProcedure.execute(owner, summoned);
        if (entityId.equals("eight_handled_sword_divergent_sila_divine_general_mahoraga")) {
            ScaleTypes.BASE.getScaleData(summoned).setScale(2F);
            MahoragaAdaptation.inheritWheel(owner, summoned);
        }
        var data = summoned.getPersistentData();
        data.putBoolean("abyss_chimera_summon", true);
        // EntityType#create(Level) does not invoke JC's finalizeSpawn/SetTag.
        // Restore its basic combat flags without rerunning its unrelated spawn
        // commands or changing our existing Mahoraga/Pehkui scale.
        data.putBoolean("jjkChara", true);
        data.putBoolean("UseCursedTechnique", true);
        data.putDouble("cnt_target", 1D);
        if (summoned instanceof Mob mob) {
            mob.setNoAi(false);
            ChimeraShikigamiBehavior.configure(mob);
        }
    }

    public static void unsummonForClash(ServerLevel level, DomainInstance inst) {
        if (level == null || inst == null) return;
        AABB arena = new AABB(inst.arenaCenter).inflate(DomainDimension.OUTER_RADIUS + 4);
        for (Entity entity : level.getEntities((Entity)null, arena,
                e -> e.getPersistentData().getBoolean("abyss_chimera_summon"))) entity.discard();
    }
}
