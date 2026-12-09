package com.ghosts.abyss.tenshadows;

import net.mcreator.jujutsucraft.entity.EightHandledSwordDivergentSilaDivineGeneralMahoragaEntity;
import net.mcreator.jujutsucraft.entity.SukunaFushiguroEntity;
import net.mcreator.jujutsucraft.init.JujutsucraftModItems;
import net.mcreator.jujutsucraft.init.JujutsucraftModMobEffects;
import net.mcreator.jujutsucraft.entity.CursedSpiritGrade010Entity;
import net.minecraft.world.effect.MobEffectInstance;
import net.mcreator.jujutsucraft.network.JujutsucraftModVariables;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.TagKey;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EntityType;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/** Bridge to JC's actual helmet NBT. JC remains responsible for progression and healing. */
@Mod.EventBusSubscriber(modid = "abyss", bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class MahoragaAdaptation {
    public static final String TURN_COUNT = "abyss_wheel_turn_count";
    public static final String TURN_TIME = "abyss_wheel_turn_time";
    private static final String SEEN = "abyss_wheel_seen";
    private static final ResourceLocation SOUND = new ResourceLocation("jujutsucraft", "gacon");
    private static final int MAX_ENTRIES = 800;
    private static final ResourceKey<DamageType> CURSE = ResourceKey.create(Registries.DAMAGE_TYPE, new ResourceLocation("jujutsucraft", "damage_curse"));
    private static final TagKey<EntityType<?>> NO_TECHNIQUE = TagKey.create(Registries.ENTITY_TYPE, new ResourceLocation("forge", "no_cursed_technique"));
    private MahoragaAdaptation() {}

    public static ItemStack wheel(LivingEntity living) {
        ItemStack stack = living.getItemBySlot(EquipmentSlot.HEAD);
        return stack.is(JujutsucraftModItems.MAHORAGA_WHEEL_HELMET.get())
                || stack.is(JujutsucraftModItems.MAHORAGA_BODY_HELMET.get()) ? stack : ItemStack.EMPTY;
    }

    public static boolean hasShrine(Player player) {
        return player.getCapability(JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY)
                .map(v -> v.PlayerCurseTechnique == 1D || v.PlayerCurseTechnique2 == 1D).orElse(false);
    }

    public static LivingEntity owner(ServerLevel level, Entity summon) {
        try {
            Entity entity = level.getEntity(UUID.fromString(summon.getPersistentData().getString("OWNER_UUID")));
            return entity instanceof LivingEntity living && living.isAlive() && !living.isSpectator() ? living : null;
        } catch (IllegalArgumentException ex) { return null; }
    }

    public static boolean ownedBy(LivingEntity summon, LivingEntity owner) {
        return summon.getPersistentData().getBoolean("Ambush")
                && owner.getStringUUID().equals(summon.getPersistentData().getString("OWNER_UUID"));
    }

    public static boolean canUseWorldSlash(Entity entity) {
        if (!(entity instanceof LivingEntity living) || !(entity.level() instanceof ServerLevel level)) return false;
        ItemStack stack = wheel(living);
        if (stack.isEmpty() || stack.getTag() == null || stack.getTag().getDouble("skill205") < 1000D) return false;
        if (living instanceof Player player) return hasShrine(player);
        if (!(living instanceof EightHandledSwordDivergentSilaDivineGeneralMahoragaEntity)) return false;
        LivingEntity owner = owner(level, living);
        if (owner == null || !ownedBy(living, owner)) return false;
        // Preserve the native Sukuna-in-Megumi boss interaction; ownerless and ritual Mahoraga are excluded.
        return owner instanceof Player player ? hasShrine(player) : owner instanceof SukunaFushiguroEntity;
    }

    /** List of actual JC technique/domain entries, plus vanilla DamageSource adaptations. */
    public static Map<String, Double> entries(ItemStack stack) {
        Map<String, Double> entries = new LinkedHashMap<>();
        CompoundTag tag = stack.getTag();
        if (stack.isEmpty() || tag == null) return entries;
        for (int i = 1; i <= MAX_ENTRIES; i++) {
            String key = tag.getString("DATA" + i);
            if (key.isEmpty()) break;
            double value = tag.getDouble(key);
            if (value > 0D && Double.isFinite(value)) entries.put(key, Math.min(1000D, value));
        }
        for (String key : tag.getAllKeys()) {
            if (key.startsWith("DamageSource") && tag.contains(key, Tag.TAG_ANY_NUMERIC)) {
                double value = tag.getDouble(key);
                if (value > 0D && Double.isFinite(value)) entries.put(key, Math.min(10D, value));
            }
        }
        return entries;
    }

    public static boolean vanilla(String key) { return key.startsWith("DamageSource"); }

    public static boolean domainAdapted(LivingEntity living, int domain) {
        ItemStack stack = wheel(living);
        if (stack.isEmpty() || stack.getTag() == null || stack.getTag().getDouble("domain"+domain) < 100D) return false;
        if (living instanceof Player player) return player.getCapability(JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY)
                .map(v -> v.PlayerCurseTechnique == 16D || v.PlayerCurseTechnique2 == 16D).orElse(false);
        return living instanceof EightHandledSwordDivergentSilaDivineGeneralMahoragaEntity;
    }

    /** Keep JC's Ten Shadows and wheel cooldown restrictions. */
    private static boolean environmentalEligible(Player player, ItemStack stack) {
        return player.level() instanceof ServerLevel && player.isAlive() && !player.isSpectator()
                && !stack.isEmpty() && !player.getCooldowns().isOnCooldown(stack.getItem())
                && player.getCapability(JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY)
                .map(v -> v.PlayerCurseTechnique == 16D || v.PlayerCurseTechnique2 == 16D).orElse(false);
    }

    private static boolean environmental(DamageSource source) {
        return source.is(DamageTypes.DROWN) || source.is(DamageTypes.FALL);
    }

    /** Use the exact native key (DamageSource.toString), not a second adaptation system. */
    private static void completeEnvironmental(Player player, ItemStack stack, DamageSource source) {
        if (!(player.level() instanceof ServerLevel level)) return;
        String key = source.toString();
        CompoundTag tag = stack.getOrCreateTag();
        double old = tag.getDouble(key);
        if (old >= 10D) return;
        boolean initialized = tag.contains(SEEN, Tag.TAG_COMPOUND);
        CompoundTag seen = tag.getCompound(SEEN);
        boolean started = !seen.contains(key);
        int oldStep = seen.getInt(key);
        // Preserve the observer's migration behavior for old, unrelated adaptations.
        if (!initialized) entries(stack).forEach((other, value) -> {
            if (!other.equals(key)) seen.putInt(other, step(other, value));
        });
        tag.putDouble(key, 10D);
        int newStep = step(key, 10D);
        seen.putInt(key, newStep);
        tag.put(SEEN, seen);
        if (started || newStep > oldStep) {
            tag.putInt(TURN_COUNT, (tag.getInt(TURN_COUNT) + 1) & 7);
            tag.putLong(TURN_TIME, level.getGameTime());
        }
        if (started) {
            var sound = ForgeRegistries.SOUND_EVENTS.getValue(SOUND);
            if (sound != null) level.playSound(null, player.blockPosition(), sound, SoundSource.NEUTRAL, .5F, 1F);
        }
        if (old <= 0D || !Double.isFinite(old)) {
            player.displayClientMessage(Component.translatable("jujutsu.message.adaptation_start")
                    .append(" - ").append(environmentalName(source)), false);
        }
        player.displayClientMessage(Component.translatable("jujutsu.message.adaptation_complete")
                .append(" - ").append(environmentalName(source)), false);
        if (source.is(DamageTypes.DROWN)) player.setAirSupply(player.getMaxAirSupply());
    }

    private static String environmentalName(DamageSource source) {
        return source.is(DamageTypes.DROWN) ? "Drowning" : "Fall Damage";
    }

    /** Cancel only subsequent hits. Also recognize already-recorded native exposure. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onEnvironmentalAttack(LivingAttackEvent event) {
        if (!(event.getEntity() instanceof Player player) || event.getAmount() <= 0F
                || !environmental(event.getSource())) return;
        ItemStack stack = wheel(player);
        if (!environmentalEligible(player, stack) || stack.getTag() == null) return;
        double value = stack.getTag().getDouble(event.getSource().toString());
        if (!Double.isFinite(value) || value <= 0D) return;
        // Native progress means this wheel has already experienced this source.
        if (value < 10D) completeEnvironmental(player, stack, event.getSource());
        if (event.getSource().is(DamageTypes.DROWN)) player.setAirSupply(player.getMaxAirSupply());
        event.setCanceled(true);
    }

    /** Upgrade an existing native exposure and keep adapted wearers' air full.
     * No permanent potion effects, and no protection after the wheel is unequipped. */
    private static void refreshEnvironmental(Player player, ItemStack stack) {
        if (!environmentalEligible(player, stack) || stack.getTag() == null) return;
        CompoundTag tag = stack.getTag();
        DamageSource drown = player.damageSources().drown();
        DamageSource fall = player.damageSources().fall();
        double drowning = tag.getDouble(drown.toString());
        double falling = tag.getDouble(fall.toString());
        if (Double.isFinite(drowning) && drowning > 0D && drowning < 10D)
            completeEnvironmental(player, stack, drown);
        if (Double.isFinite(falling) && falling > 0D && falling < 10D)
            completeEnvironmental(player, stack, fall);
        if (tag.getDouble(drown.toString()) >= 10D) player.setAirSupply(player.getMaxAirSupply());
    }

    /** Also register attributed cursed hits from custom code that bypasses JC's EffectCharactor. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onDamage(LivingDamageEvent event) {
        LivingEntity target = event.getEntity();
        if (!(target.level() instanceof ServerLevel) || event.getAmount() <= 0F || wheel(target).isEmpty()) return;
        if (target instanceof Player player && environmental(event.getSource())) {
            ItemStack stack = wheel(player);
            if (environmentalEligible(player, stack)) completeEnvironmental(player, stack, event.getSource());
            return;
        }
        Entity source = event.getSource().getEntity();
        Entity direct = event.getSource().getDirectEntity();
        if (source != null && source.getPersistentData().getBoolean("abyss_dagon_domain_fish")
                || direct != null && direct.getPersistentData().getBoolean("abyss_dagon_domain_fish")) {
            expose(target, "domain8");
            return;
        }
        if (source == null || source == target || !event.getSource().is(CURSE) || source.getType().is(NO_TECHNIQUE)) return;
        var data = source.getPersistentData();
        long skill = Math.round(data.getDouble("skill"));
        if (skill > 100 && skill != 705 && !data.getBoolean("attack")) expose(target, "skill" + skill);
    }

    /** Register exactly the DATA entry JC's own ticking procedure expects. */
    public static void expose(LivingEntity target, String key) {
        if (!(target.level() instanceof ServerLevel) || !target.isAlive() || key.isEmpty()) return;
        ItemStack stack = wheel(target);
        if (stack.isEmpty() || target instanceof Player player && player.getCooldowns().isOnCooldown(stack.getItem())) return;
        CompoundTag tag = stack.getOrCreateTag();
        if (tag.getDouble(key) > 0D) return;
        for (int i = 1; i <= MAX_ENTRIES; i++) {
            String index = "DATA" + i;
            if (tag.getString(index).isEmpty() || key.equals(tag.getString(index))) {
                tag.putString(index, key);
                tag.putDouble(key, 1D);
                if (target instanceof Player player) player.displayClientMessage(
                        net.minecraft.network.chat.Component.translatable("jujutsu.message.adaptation_start"), false);
                return;
            }
        }
    }

    /** Mirror JC's technique-adaptation guard for custom beams that skip RangeAttack. */
    public static void prepareTechniqueGuard(LivingEntity target, String key) {
        ItemStack stack = wheel(target);
        if (stack.isEmpty() || stack.getTag() == null || stack.getTag().getDouble(key) < 100D) return;
        if (target instanceof Player player) {
            if (player.getCooldowns().isOnCooldown(stack.getItem()) || !player.getCapability(JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY)
                    .map(v -> v.PlayerCurseTechnique == 16D || v.PlayerCurseTechnique2 == 16D).orElse(false)) return;
        } else if (!(target instanceof EightHandledSwordDivergentSilaDivineGeneralMahoragaEntity)
                && !(target instanceof CursedSpiritGrade010Entity)) return;
        var data = target.getPersistentData();
        double skill = data.getDouble("skill"), damage = data.getDouble("Damage");
        data.putDouble("skill", 0D);
        try {
            target.addEffect(new MobEffectInstance(JujutsucraftModMobEffects.GUARD.get(), 1,
                    Math.min(10, (int)Math.floor(stack.getTag().getDouble(key)/100D)), false, false));
        } finally {
            data.putDouble("skill", skill);
            data.putDouble("Damage", Math.max(damage, data.getDouble("Damage")));
        }
    }

    public static void inheritWheel(LivingEntity owner, Entity copy) {
        if (!(copy instanceof LivingEntity living)) return;
        ItemStack source = wheel(owner), dest = wheel(living);
        if (source.isEmpty() || dest.isEmpty() || source.getTag() == null) return;
        CompoundTag tag = dest.getOrCreateTag();
        CompoundTag from = source.getTag();
        for (int i = 1; i <= MAX_ENTRIES; i++) {
            String index = "DATA" + i, key = from.getString(index);
            if (key.isEmpty()) break;
            tag.putString(index, key);
            tag.putDouble(key, from.getDouble(key));
        }
        for (var entry : entries(source).entrySet()) if (vanilla(entry.getKey())) tag.putDouble(entry.getKey(), entry.getValue());
        tag.putDouble("cnt_adaptation", from.getDouble("cnt_adaptation"));
        // Inheritance is not a new exposure; do not replay start sounds or turns.
        CompoundTag seen = new CompoundTag();
        entries(dest).forEach((key, value) -> seen.putInt(key, step(key, value)));
        tag.put(SEEN, seen);
    }

    private static int step(String key, double value) {
        if (vanilla(key)) return (int)Math.ceil(value / 2D);
        if (key.startsWith("skill")) {
            try {
                int id = Integer.parseInt(key.substring(5));
                if (id >= 205 && id <= 220 && value < 100D) return (int)Math.floor((value - 1D) / 20D);
                if (id >= 205 && id <= 220) return 5 + (int)Math.floor((value - 100D) / 100D);
            } catch (NumberFormatException ignored) {}
        }
        return (int)Math.floor(value / 100D);
    }

    /** Sample at 4 Hz only for wearers; never change native adaptation points. */
    @SubscribeEvent
    public static void tick(LivingEvent.LivingTickEvent event) {
        LivingEntity living = event.getEntity();
        if (!(living.level() instanceof ServerLevel level) || !living.isAlive() || living.tickCount % 5 != 0) return;
        ItemStack stack = wheel(living);
        if (stack.isEmpty()) return;
        if (living instanceof Player player) refreshEnvironmental(player, stack);
        CompoundTag tag = stack.getOrCreateTag();
        boolean initialized = tag.contains(SEEN, Tag.TAG_COMPOUND);
        CompoundTag seen = tag.getCompound(SEEN);
        Map<String, Double> entries = entries(stack);
        boolean started = false, turn = false;
        for (var entry : entries.entrySet()) {
            String key = entry.getKey(); double value = entry.getValue(); int step = step(key, value);
            if (!seen.contains(key)) {
                // Existing progress on first installing the patch is not a new exposure.
                if (initialized || value <= (vanilla(key) ? 2D : 1D)) { started = true; turn = true; }
                seen.putInt(key, step);
            } else if (step > seen.getInt(key)) {
                seen.putInt(key, step);
                turn = true;
            }
        }
        if (!initialized) tag.put(SEEN, seen);
        if (turn) {
            tag.putInt(TURN_COUNT, (tag.getInt(TURN_COUNT) + 1) & 7);
            tag.putLong(TURN_TIME, level.getGameTime());
        }
        if (started) {
            var sound = ForgeRegistries.SOUND_EVENTS.getValue(SOUND);
            if (sound != null) level.playSound(null, living.blockPosition(), sound, SoundSource.NEUTRAL, .5F, 1F);
        }
    }
}
