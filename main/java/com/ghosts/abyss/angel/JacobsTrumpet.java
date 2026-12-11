package com.ghosts.abyss.angel;

import com.ghosts.abyss.ModItems;
import com.ghosts.abyss.yuta.CopySkillCatalog;
import com.ghosts.abyss.yuta.YutaTechniqueRegistry;
import net.mcreator.jujutsucraft.procedures.LocateRikaProcedure;
import com.ghosts.abyss.technique.TechniqueCooldownManager;
import net.mcreator.jujutsucraft.entity.EntityJacobsLadderCircleEntity;
import net.mcreator.jujutsucraft.entity.EntityJacobsLadderAngelEntity;
import net.mcreator.jujutsucraft.init.JujutsucraftModAttributes;
import net.mcreator.jujutsucraft.init.JujutsucraftModEntities;
import net.mcreator.jujutsucraft.init.JujutsucraftModMobEffects;
import net.mcreator.jujutsucraft.network.JujutsucraftModVariables;
import net.mcreator.jujutsucraft.procedures.LogicAttackProcedure;
import net.mcreator.jujutsucraft.procedures.LogicStartProcedure;
import net.mcreator.jujutsucraft.procedures.SetRangedAmmoProcedure;
import net.mcreator.jujutsucraft.procedures.TechniqueDecideProcedure;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.InteractionHand;
import net.mcreator.jujutsucraft.init.JujutsucraftModItems;
import net.mcreator.jujutsucraft.procedures.ResetCounterProcedure;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.List;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

@Mod.EventBusSubscriber(modid = "abyss", bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class JacobsTrumpet {
    public static final int SKILL = 2815;
    public static final String CHANNEL_CIRCLE = "abyss_jacob_trumpet_circle";
    public static final String CHANNEL_PILLAR = "abyss_jacob_trumpet_pillar";
    public static final double CE_PER_TICK = 15D;
    public static final int WINDUP_TICKS = 30;
    public static final int COOLDOWN_TICKS = 350;
    private static final double AIM_RANGE = 72D;
    private static final String SWORD_TOKEN = "abyss_ladder_sword_channel";
    private static final String TOKEN = "abyss_jacob_trumpet_token";
    private static final TagKey<EntityType<?>> RANGED = TagKey.create(Registries.ENTITY_TYPE, new ResourceLocation("forge", "ranged_ammo"));
    // Sessions are server-thread only. Stale items from a restart cannot be used.
    private static final Map<UUID, Session> SESSIONS = new HashMap<>();
    private static final class Session {
        final UUID token = UUID.randomUUID();
        boolean copied;
        boolean sword;
        ItemStack swordStack;
        InteractionHand swordHand;
        boolean swordCommitted;
        int chantCounter;
        int chantLine;
        long startedAt;
        Vec3 target;
        ServerLevel level;
        UUID circle;
        UUID pillar;
        final List<UUID> angels = new ArrayList<>();
        boolean active() { return circle != null; }
    }
    private JacobsTrumpet() {}

    public static boolean angelSelected(ServerPlayer p) {
        var v = p.getCapability(JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY).orElse(null);
        return v != null && (v.SecondTechnique ? v.PlayerCurseTechnique2 : v.PlayerCurseTechnique) == 28D;
    }
    public static boolean selected(ServerPlayer p) {
        return angelSelected(p) && TechniqueCooldownManager.getSelectedSkill(p) == SKILL;
    }
    private static boolean angelOwned(ServerPlayer p) {
        var v = p.getCapability(JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY).orElse(null);
        return v != null && (v.PlayerCurseTechnique == 28D || v.PlayerCurseTechnique2 == 28D);
    }
    public static boolean valid(ServerPlayer p, ItemStack stack) {
        Session s = SESSIONS.get(p.getUUID());
        return s != null && stack.is(ModItems.JACOBS_TRUMPET.get()) && stack.hasTag()
                && stack.getTag().hasUUID(TOKEN) && s.token.equals(stack.getTag().getUUID(TOKEN));
    }
    public static boolean hasTrumpet(ServerPlayer p) {
        for (int i = 0; i < p.getInventory().getContainerSize(); i++) if (valid(p, p.getInventory().getItem(i))) return true;
        return false;
    }
    public static boolean active(ServerPlayer p) {
        Session s = SESSIONS.get(p.getUUID());
        return s != null && s.active();
    }
    public static boolean ownsCircle(ServerPlayer p, Entity circle) {
        Session s = SESSIONS.get(p.getUUID());
        return s != null && s.level == circle.level() && circle.getUUID().equals(s.circle) && active(p);
    }
    public static boolean copyAvailable(ServerPlayer p) {
        return YutaTechniqueRegistry.hasYutaCT(p) && YutaTechniqueRegistry.isSkillEnabled(p, SKILL)
                && (rikaPresent(p)
                    || (p.hasEffect(JujutsucraftModMobEffects.DOMAIN_EXPANSION.get())
                        && !p.getPersistentData().getBoolean("Failed")));
    }
    public static boolean rikaPresent(ServerPlayer p) {
        if (LocateRikaProcedure.execute(p.serverLevel(), p)) return true;
        var d = p.getPersistentData();
        if (!d.hasUUID("jslop_partial_rika_uuid")) return false;
        Entity r = p.serverLevel().getEntity(d.getUUID("jslop_partial_rika_uuid"));
        return r != null && r.isAlive() && r.getPersistentData().getBoolean("abyss_partial_rika")
                && p.getStringUUID().equals(r.getPersistentData().getString("OWNER_UUID"));
    }
    private static boolean authorized(ServerPlayer p, Session s) {
        return s != null && (s.copied ? copyAvailable(p) : angelOwned(p));
    }
    public static void summon(ServerPlayer p) {
        if (selected(p)) grant(p,false);
    }
    public static boolean summonCopied(ServerPlayer p) {
        if (!copyAvailable(p)) {
            p.displayClientMessage(Component.translatable("message.abyss.yuta_rika_required"), true);
            return false;
        }
        return grant(p,true);
    }
    // A copied binding is not a native JC selection; do not evaluate the
    // unrelated skill currently displayed on the wheel.
    private static boolean canStartCopied(ServerPlayer p) {
        if (p.getPersistentData().getDouble("skill") != 0D
                || p.hasEffect(JujutsucraftModMobEffects.CURSED_TECHNIQUE.get())
                || p.hasEffect(JujutsucraftModMobEffects.COOLDOWN_TIME.get())
                || p.hasEffect(JujutsucraftModMobEffects.DOMAIN_AMPLIFICATION.get())
                || p.hasEffect(JujutsucraftModMobEffects.FALLING_BLOSSOM_EMOTION.get())) return false;
        var simple = p.getEffect(JujutsucraftModMobEffects.SIMPLE_DOMAIN.get());
        return simple == null || simple.getAmplifier() == 0;
    }
    private static boolean yutaDomain(ServerPlayer p) {
        return YutaTechniqueRegistry.hasYutaCT(p)
                && p.hasEffect(JujutsucraftModMobEffects.DOMAIN_EXPANSION.get())
                && p.getPersistentData().getDouble("skill_domain") == 5D
                && !p.getPersistentData().getBoolean("Failed");
    }
    public static boolean isLadderSword(ItemStack stack) {
        return stack.is(JujutsucraftModItems.SWORD_OKKOTSU_YUTA.get()) && stack.hasTag()
                && stack.getTag().getDouble("skill") == SKILL;
    }
    private static boolean matchesSword(Session s, ItemStack stack) {
        return isLadderSword(stack) && stack.getTag().hasUUID(SWORD_TOKEN)
                && s.token.equals(stack.getTag().getUUID(SWORD_TOKEN));
    }
    /** A one-use sword channels while held. It never creates a trumpet. */
    public static boolean beginDomainSword(ServerPlayer p, ItemStack stack, InteractionHand hand) {
        if (!isLadderSword(stack) || stack.getTag().getBoolean("Used") || stack.getTag().hasUUID(SWORD_TOKEN)
                || !YutaTechniqueRegistry.isSkillEnabled(p, SKILL)
                || (stack.getTag().hasUUID("abyss_copy_sword_owner") && !p.getUUID().equals(stack.getTag().getUUID("abyss_copy_sword_owner")))
                || !p.isAlive() || p.isSpectator() || !yutaDomain(p) || hasTrumpet(p) || active(p)
                || TechniqueExtinguishment.blocked(p) || !canStartCopied(p)
                || p.hasEffect(JujutsucraftModMobEffects.STUN.get())
                || p.hasEffect(JujutsucraftModMobEffects.UNSTABLE.get())
                || TechniqueCooldownManager.getPostDomainRemainingTicks(p) > 0) return false;
        Session s = new Session();
        s.copied = true;
        s.sword = true;
        s.swordStack = stack;
        s.swordHand = hand;
        SESSIONS.put(p.getUUID(), s);
        EntityJacobsLadderCircleEntity circle = openCircle(p, s);
        if (circle == null || !startPillar(p, s, circle)) {
            finish(p);
            return false;
        }
        stack.getOrCreateTag().putUUID(SWORD_TOKEN, s.token);
        s.swordCommitted = true;
        p.startUsingItem(hand);
        p.getInventory().setChanged();
        return true;
    }
    /** Last-resort guard for an unpatched external Copy activation path. */
    public static void rejectNativeCopied(ServerPlayer p) {
        var d = p.getPersistentData();
        d.putDouble("skill", 0D);
        d.putBoolean("PRESS_Z", false);
        d.putBoolean("jslop_yuta_keybind_active", false);
        p.removeEffect(JujutsucraftModMobEffects.CURSED_TECHNIQUE.get());
        ResetCounterProcedure.execute(p);
        // Do not bypass a real cooldown if another handler charged it already.
        if (!summonCopied(p) && !hasTrumpet(p)) {
            p.displayClientMessage(Component.literal("Copied Ladder cast blocked. Check the Copy activation hooks and cooldown."), true);
        }
    }
    private static boolean grant(ServerPlayer p, boolean copied) {
        if (!p.isAlive() || p.isSpectator() || hasTrumpet(p) || active(p)
                || TechniqueExtinguishment.blocked(p)
                || p.hasEffect(JujutsucraftModMobEffects.UNSTABLE.get())
                || p.hasEffect(JujutsucraftModMobEffects.STUN.get())
                || !(copied ? canStartCopied(p) : LogicStartProcedure.execute(p)) || TechniqueCooldownManager.isOnCooldown(p, SKILL)
                || TechniqueCooldownManager.getPostDomainRemainingTicks(p) > 0) return false;
        Session s = new Session();
        s.copied = copied;
        SESSIONS.put(p.getUUID(), s);
        ItemStack item = new ItemStack(ModItems.JACOBS_TRUMPET.get());
        item.getOrCreateTag().putUUID(TOKEN, s.token);
        if (!p.getInventory().add(item)) {
            SESSIONS.remove(p.getUUID());
            p.displayClientMessage(Component.literal("Make room in your inventory for Jacob's Trumpet."), true);
            return false;
        }
        p.getInventory().setChanged();
        var v = p.getCapability(JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY).orElse(null);
        double ct = v == null ? (copied ? 5D : 28D) : (v.SecondTechnique ? v.PlayerCurseTechnique2 : v.PlayerCurseTechnique);
        TechniqueDecideProcedure.execute(p, false, true, 0D, ct, 0D,
                Component.translatable("jujutsu.technique.attack1").getString());
        return true;
    }
    private static void chantTick(ServerPlayer p, Session s) {
        if (s.chantLine >= 4) return;
        // JC-S AngelChantProcedure uses cnt2 = 13, 26, 39, 52,
        // advancing it one additional tick after each line. Use its existing
        // localized text without altering JC's live technique counters.
        if (++s.chantCounter != (s.chantLine + 1) * 13) return;
        s.chantLine++;
        s.chantCounter++;
        p.sendSystemMessage(Component.literal("\"")
                .append(Component.translatable("jujutsu.chant.angel" + s.chantLine))
                .append("\"").withStyle(ChatFormatting.BOLD));
    }
    private static boolean canChannel(ServerPlayer p) {
        if (!p.isAlive() || p.isSpectator() || !authorized(p, SESSIONS.get(p.getUUID()))
                || TechniqueExtinguishment.blocked(p)
                || TechniqueCooldownManager.getPostDomainRemainingTicks(p) > 0
                || p.hasEffect(JujutsucraftModMobEffects.UNSTABLE.get())
                || p.hasEffect(JujutsucraftModMobEffects.CURSED_TECHNIQUE.get())
                || p.hasEffect(JujutsucraftModMobEffects.COOLDOWN_TIME.get())
                || p.hasEffect(JujutsucraftModMobEffects.DOMAIN_AMPLIFICATION.get())
                || p.hasEffect(JujutsucraftModMobEffects.FALLING_BLOSSOM_EMOTION.get())) return false;
        var simple = p.getEffect(JujutsucraftModMobEffects.SIMPLE_DOMAIN.get());
        if (simple != null && simple.getAmplifier() > 0) return false;
        var v = p.getCapability(JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY).orElse(null);
        return v != null && (p.isCreative() || v.PlayerCursePower + v.PlayerCursePowerChange >= CE_PER_TICK);
    }
    public static boolean begin(ServerPlayer p, ItemStack stack) {
        Session s = SESSIONS.get(p.getUUID());
        if (s == null || !valid(p, stack) || s.active() || !canChannel(p) || TechniqueCooldownManager.isOnCooldown(p, SKILL)) return false;
        EntityJacobsLadderCircleEntity circle = openCircle(p, s);
        if (circle == null) return false;
        s.level.playSound(null,p.getX(),p.getY(),p.getZ(),SoundEvents.GOAT_HORN_SOUND_VARIANTS.get(1).value(),SoundSource.RECORDS,16F,1F);
        return true;
    }

    private static EntityJacobsLadderCircleEntity openCircle(ServerPlayer p, Session s) {
        ServerLevel level = p.serverLevel();
        Vec3 target = target(p);
        double top = target.y + 24D;
        if (!level.hasChunkAt(BlockPos.containing(target.x, target.y, target.z))) return null;
        EntityJacobsLadderCircleEntity circle = JujutsucraftModEntities.ENTITY_JACOBS_LADDER_CIRCLE.get().create(level);
        if (circle == null) return null;
        circle.moveTo(target.x, top, target.z, p.getYRot(), 0F);
        circle.setNoAi(true);
        circle.setPersistenceRequired();
        circle.setNoGravity(true);
        circle.setInvulnerable(true);
        SetRangedAmmoProcedure.execute(p, circle);
        var data = circle.getPersistentData();
        data.putBoolean(CHANNEL_CIRCLE, true);
        data.putDouble("skill", SKILL);
        data.putDouble("cnt6", 5D);
        data.putDouble("cnt3", 1D);
        data.putDouble("abyss_jacob_target_y", target.y);
        var size = circle.getAttribute(JujutsucraftModAttributes.SIZE.get());
        if (size != null) size.setBaseValue(6D);
        if (!level.addFreshEntity(circle)) return null;
        s.level = level;
        s.circle = circle.getUUID();
        s.target = target;
        s.startedAt = level.getGameTime();
        return circle;
    }

    private static boolean startPillar(ServerPlayer p, Session s, EntityJacobsLadderCircleEntity circle) {
        JacobsLadderPillarEntity pillar = new JacobsLadderPillarEntity(s.level, circle, p, true);
        if (!s.level.addFreshEntity(pillar)) return false;
        s.pillar = pillar.getUUID();
        // The native full-charge cue is a zero-power explosion; reproduce only its sound.
        s.level.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.GENERIC_EXPLODE,
                SoundSource.PLAYERS, 4F, .8F);
        circle.getPersistentData().putUUID(CHANNEL_PILLAR, s.pillar);
        spawnAngels(s.level, circle, s.target, s);
        return true;
    }
    private static void spawnAngels(ServerLevel level, EntityJacobsLadderCircleEntity circle, Vec3 target, Session s) {
        // Preserve a small set of JC's decorative angels, once per channel (no repeated spawning).
        for (int i = 0; i < 7; i++) {
            double angle = i * Math.PI * 2D / 7D + level.random.nextDouble() * .3D;
            double radius = 7D + level.random.nextDouble() * 3D;
            double x = target.x + Math.cos(angle) * radius, z = target.z + Math.sin(angle) * radius;
            double y = target.y + 4D + level.random.nextDouble() * 16D;
            BlockPos pos = BlockPos.containing(x, y, z);
            if (!level.hasChunkAt(pos) || !level.getBlockState(pos).getCollisionShape(level, pos).isEmpty()) continue;
            EntityJacobsLadderAngelEntity angel = JujutsucraftModEntities.ENTITY_JACOBS_LADDER_ANGEL.get().create(level);
            if (angel == null) continue;
            angel.moveTo(x, y, z, (float)Math.toDegrees(angle), 0F);
            angel.setNoAi(true);
            angel.setNoGravity(true);
            angel.setInvulnerable(true);
            SetRangedAmmoProcedure.execute(circle, angel);
            angel.getPersistentData().putDouble("Damage", 1D);
            if (level.addFreshEntity(angel)) s.angels.add(angel.getUUID());
        }
    }
    private static Vec3 target(ServerPlayer p) {
        Vec3 eye = p.getEyePosition();
        Vec3 end = eye.add(p.getViewVector(1F).scale(AIM_RANGE));
        var block = p.level().clip(new ClipContext(eye, end, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, p));
        Vec3 limit = block.getLocation();
        double nearest = eye.distanceToSqr(limit);
        LivingEntity found = null;
        for (LivingEntity e : p.level().getEntitiesOfClass(LivingEntity.class, new AABB(eye, limit).inflate(1D),
                e -> e != p && e.isAlive() && !e.isSpectator() && !e.getType().is(RANGED))) {
            AABB box = e.getBoundingBox().inflate(.35D);
            var hit = box.clip(eye, limit);
            if (hit.isEmpty() && !box.contains(eye)) continue;
            double d = box.contains(eye) ? 0D : eye.distanceToSqr(hit.get());
            if (d >= nearest || !LogicAttackProcedure.execute(p.level(), p, e)) continue;
            nearest = d;
            found = e;
        }
        if (found != null) return found.position();
        if (block.getType() == HitResult.Type.BLOCK) return limit;
        // Aiming into open space locks the actual ray endpoint, not another nearby mob.
        return end;
    }
    public static void release(ServerPlayer p, ItemStack stack) {
        if (valid(p, stack) && active(p)) finish(p);
    }
    private static void finish(ServerPlayer p) {
        Session s = SESSIONS.remove(p.getUUID());
        if (s == null) return;
        if (s.active()) {
            Entity pillar = s.pillar == null ? null : s.level.getEntity(s.pillar);
            if (pillar != null) pillar.discard();
            Entity circle = s.level.getEntity(s.circle);
            if (circle != null) circle.discard();
            for (UUID id : s.angels) {
                Entity angel = s.level.getEntity(id);
                if (angel != null) angel.discard();
            }
            if (!s.sword) TechniqueCooldownManager.startCooldown(p, SKILL, COOLDOWN_TICKS);
        }
        for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
            ItemStack item = p.getInventory().getItem(i);
            if (item.is(ModItems.JACOBS_TRUMPET.get()) && item.hasTag() && item.getTag().hasUUID(TOKEN)
                    && s.token.equals(item.getTag().getUUID(TOKEN))) p.getInventory().setItem(i, ItemStack.EMPTY);
        }
        p.getInventory().setChanged();
        if (s.sword && s.swordCommitted) {
            if (p.isUsingItem() && matchesSword(s, p.getUseItem())) p.stopUsingItem();
            for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
                if (matchesSword(s, p.getInventory().getItem(i))) p.getInventory().setItem(i, ItemStack.EMPTY);
            }
            if (s.swordStack != null && matchesSword(s, s.swordStack)) s.swordStack.setCount(0);
            p.getCooldowns().addCooldown(JujutsucraftModItems.SWORD_OKKOTSU_YUTA.get(), 5);
            p.getInventory().setChanged();
        } else if (p.isUsingItem() && p.getUseItem().is(ModItems.JACOBS_TRUMPET.get())) p.stopUsingItem();
    }
    @SubscribeEvent public static void onTick(TickEvent.PlayerTickEvent e) {
        if (e.phase != TickEvent.Phase.END || !(e.player instanceof ServerPlayer p)) return;
        Session s = SESSIONS.get(p.getUUID());
        if (s == null) return;
        if (s.sword) {
            if (!p.isAlive() || p.isSpectator() || s.level != p.level() || !yutaDomain(p)
                    || !p.isUsingItem() || p.getUsedItemHand() != s.swordHand
                    || !matchesSword(s, p.getUseItem()) || !matchesSword(s, p.getItemInHand(s.swordHand))
                    || TechniqueExtinguishment.blocked(p) || !canStartCopied(p)
                    || p.hasEffect(JujutsucraftModMobEffects.STUN.get())
                    || p.hasEffect(JujutsucraftModMobEffects.UNSTABLE.get())
                    || s.circle == null || !(s.level.getEntity(s.circle) instanceof EntityJacobsLadderCircleEntity circle) || !circle.isAlive()
                    || s.pillar == null || !(s.level.getEntity(s.pillar) instanceof JacobsLadderPillarEntity pillar) || !pillar.isAlive()) finish(p);
            return;
        }
        if (!p.isAlive() || p.isSpectator() || !authorized(p, SESSIONS.get(p.getUUID())) || !hasTrumpet(p)) { finish(p); return; }
        if (valid(p, p.getMainHandItem()) || valid(p, p.getOffhandItem())) chantTick(p, s);
        if (!s.active()) return;
        if (s.level != p.level() || !p.isUsingItem() || !valid(p, p.getUseItem()) || !canChannel(p)
                || !(s.level.getEntity(s.circle) instanceof EntityJacobsLadderCircleEntity circle)
                || !circle.isAlive()) { finish(p); return; }
        if (s.pillar == null) {
            if (s.level.getGameTime() - s.startedAt < WINDUP_TICKS) return;
            if (!startPillar(p, s, circle)) { finish(p); return; }
        } else if (!(s.level.getEntity(s.pillar) instanceof JacobsLadderPillarEntity pillar)
                || !pillar.isAlive()) { finish(p); return; }
        // Only pay while the light is present, not during the ring-only windup.
        if (!p.isCreative()) p.getCapability(JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY).ifPresent(v -> {
            v.PlayerCursePowerChange -= CE_PER_TICK;
            v.syncPlayerVariables(p);
        });
    }
    @SubscribeEvent public static void swordToss(net.minecraftforge.event.entity.item.ItemTossEvent e) {
        ItemStack stack = e.getEntity().getItem();
        if (isLadderSword(stack) && stack.getTag().hasUUID(SWORD_TOKEN)) {
            e.getEntity().discard();
            if (e.getPlayer() instanceof ServerPlayer p) finish(p);
        }
    }
    @SubscribeEvent public static void logout(PlayerEvent.PlayerLoggedOutEvent e) { if (e.getEntity() instanceof ServerPlayer p) finish(p); }
    @SubscribeEvent public static void death(LivingDeathEvent e) { if (e.getEntity() instanceof ServerPlayer p) finish(p); }
    @SubscribeEvent public static void dimension(PlayerEvent.PlayerChangedDimensionEvent e) { if (e.getEntity() instanceof ServerPlayer p) finish(p); }
}
