package com.ghosts.abyss.ability;

import com.ghosts.abyss.Abyss;
import com.ghosts.abyss.combat.CombatManager;
import com.ghosts.abyss.csm.CsmRoster;
import com.ghosts.abyss.csm.CsmSpiritData;
import com.ghosts.abyss.heavenlyrestriction.HeavenlySkillSet;
import com.ghosts.abyss.network.PacketToggleAbsorbedTechnique;
import com.ghosts.abyss.technique.TechniqueCooldownManager;
import com.ghosts.abyss.tenshadows.TenShadowsSlotBindings;
import com.ghosts.abyss.vessel.VesselAwakening;
import com.ghosts.abyss.vessel.VesselPossession;
import net.mcreator.jujutsucraft.init.JujutsucraftModMobEffects;
import net.mcreator.jujutsucraft.network.JujutsucraftModVariables;
import net.mcreator.jujutsucraft.procedures.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Server-authoritative dedicated slot activation. Ordinary JC Z/scroll input is not redirected. */
@Mod.EventBusSubscriber(modid = "abyss", bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class ExactAbilitySlots {
    private ExactAbilitySlots() {}
    private static final String CSM_ID = "abyss_exact_slot_csm_identity";
    private static final String MISSING = "-----";
    private static final Map<UUID, Held> HELD = new HashMap<>();
    private static final ThreadLocal<Request> REQUEST = new ThreadLocal<>();
    private record Held(int ct, int binding, boolean tenShadows, boolean copied, boolean forward) {}
    private static final class Request {
        final ServerPlayer player;
        final int ct, slot;
        final String name;
        final String spiritIdentity;
        boolean rejected;
        Request(ServerPlayer player, int ct, int slot, String name, String spiritIdentity) {
            this.player = player; this.ct = ct; this.slot = slot; this.name = name;
            this.spiritIdentity = spiritIdentity;
        }
    }
    private record Selection(double slot, String name, double cost, double originalCost,
                             boolean physical, boolean passive, boolean noChange) {
        static Selection read(JujutsucraftModVariables.PlayerVariables v) {
            return new Selection(v.PlayerSelectCurseTechnique, v.PlayerSelectCurseTechniqueName,
                    v.PlayerSelectCurseTechniqueCost, v.PlayerSelectCurseTechniqueCostOrgin,
                    v.PhysicalAttack, v.PassiveTechnique, v.noChangeTechnique);
        }
        void restore(ServerPlayer p, JujutsucraftModVariables.PlayerVariables v) {
            v.PlayerSelectCurseTechnique = slot;
            v.PlayerSelectCurseTechniqueName = name;
            v.PlayerSelectCurseTechniqueCost = cost;
            v.PlayerSelectCurseTechniqueCostOrgin = originalCost;
            v.PhysicalAttack = physical;
            v.PassiveTechnique = passive;
            v.noChangeTechnique = noChange;
            v.syncPlayerVariables(p);
        }
    }
    private static JujutsucraftModVariables.PlayerVariables vars(ServerPlayer p) {
        return p.getCapability(JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY).orElse(null);
    }
    private static double active(JujutsucraftModVariables.PlayerVariables v) {
        return v.SecondTechnique ? v.PlayerCurseTechnique2 : v.PlayerCurseTechnique;
    }
    private static boolean matches(ServerPlayer p, int ct, int slot) {
        var v = vars(p);
        return v != null && active(v) == ct && v.PlayerSelectCurseTechnique == slot && !v.noChangeTechnique
                && v.PlayerSelectCurseTechniqueName != null && !v.PlayerSelectCurseTechniqueName.isBlank()
                && !MISSING.equals(v.PlayerSelectCurseTechniqueName);
    }
    private static boolean switchTo(ServerPlayer p, int ct) {
        var v = vars(p);
        if (v == null) return false;
        if (active(v) == ct) return true;
        var d = p.getPersistentData();
        double inactive = v.SecondTechnique ? v.PlayerCurseTechnique : v.PlayerCurseTechnique2;
        if (inactive == ct) {
            KeySwitchCursedTechniqueOnKeyPressedProcedure.execute(p.level(), p.getX(), p.getY(), p.getZ(), p);
        } else if (!d.getBoolean("jujutsuslop_absorbed_active") && d.contains("jujutsuslop_secondary_ct")
                && d.getDouble("jujutsuslop_secondary_ct") == ct) {
            PacketToggleAbsorbedTechnique.toggle(p);
        } else if (d.getBoolean("jujutsuslop_absorbed_active") && d.contains("jujutsuslop_original_ct")
                && d.getDouble("jujutsuslop_original_ct") == ct) {
            if (v.SecondTechnique) KeySwitchCursedTechniqueOnKeyPressedProcedure.execute(p.level(), p.getX(), p.getY(), p.getZ(), p);
            PacketToggleAbsorbedTechnique.toggle(p);
        } else return false;
        v = vars(p);
        return v != null && active(v) == ct;
    }
    /** Native StartCursedTechnique reselects before charging CE. A substituted ID/name is rejected there. */
    public static boolean rejectReselection(ServerPlayer p) {
        Request r = REQUEST.get();
        if (r == null || r.player != p) return false;
        var v = vars(p);
        if (r.rejected || !matches(p, r.ct, r.slot) || !r.name.equals(v.PlayerSelectCurseTechniqueName)) {
            r.rejected = true;
            return true;
        }
        return false;
    }
    /** Dedicated slots must not trigger JC's unrelated held cursed-item cast path. */
    public static boolean rejectItemCast(ServerPlayer p) {
        Request r = REQUEST.get();
        if (r == null || r.player != p) return false;
        var item = p.getMainHandItem();
        if (item.hasTag() && item.getTag().getBoolean("used_item")) {
            r.rejected = true;
            return true;
        }
        return false;
    }
    private static boolean canPress(ServerPlayer p) {
        return p.isAlive() && !p.isSpectator() && !VesselAwakening.isAwakening(p)
                && !VesselPossession.isActive(p) && p.getPersistentData().getDouble("skill") == 0D
                && !p.hasEffect(JujutsucraftModMobEffects.CURSED_TECHNIQUE.get());
    }
    public static void activate(ServerPlayer p, int ct, int binding, boolean press) {
        if (p == null || binding < 0 || ct < -1
                || binding == 1 || binding == 2) return;
        var d = p.getPersistentData();
        if (!press) {
            Held h = HELD.get(p.getUUID());
            if (h == null || h.ct != ct || h.binding != binding) return;
            HELD.remove(p.getUUID());
            if (h.binding == 0) {
                CombatManager.setBoundAttack(p, false);
                return;
            }
            if (h.tenShadows) {
                TenShadowsSlotBindings.activate(p, binding, false);
                return;
            }
            if (h.copied) d.putBoolean("jslop_yuta_keybind_active", false);
            d.putBoolean("PRESS_W", false);
            d.putBoolean("PRESS_SPACE", false);
            if (h.forward) d.putBoolean("jslop_fwd_inject", true);
            KeyStartTechniqueOnKeyReleasedProcedure.execute(p);
            // The old packet shortened a native cooldown on slot 9 release for
            // every character. Keep that behavior only for actual Gojo Teleport.
            if (h.ct == 2 && h.binding == 9 && p.hasEffect(JujutsucraftModMobEffects.COOLDOWN_TIME.get())) {
                p.removeEffect(JujutsucraftModMobEffects.COOLDOWN_TIME.get());
                p.addEffect(new MobEffectInstance(JujutsucraftModMobEffects.COOLDOWN_TIME.get(), 5, 0, false, false));
            }
            return;
        }
        if (!canPress(p)) return;
        // Full HR has exactly two abilities. Never redirect stale old bindings.
        if (HeavenlySkillSet.active(p) && (ct != HeavenlySkillSet.TECHNIQUE || !HeavenlySkillSet.validSlot(binding))) return;
        // A GUI can swallow a physical key release. Once its cast is finished,
        // let a new key take ownership rather than leaving all slots locked.
        Held previous = HELD.get(p.getUUID());
        if (previous != null) {
            if (previous.binding == 21 && d.getBoolean("abyss_cancel_domain_auth") && d.getBoolean("PRESS_Z")) return;
            activate(p, previous.ct, previous.binding, false);
        }
        if (d.getBoolean("PRESS_Z")) return;
        if (p.getMainHandItem().hasTag() && p.getMainHandItem().getTag().getBoolean("used_item")) return;
        boolean ten = TenShadowsSlotBindings.handles(ct, binding);
        boolean copied = ct == 5 && binding >= 100;
        boolean spirit = ct == 18 && binding >= 1000;
        if (!ten && !copied && !spirit && binding >= 100) return;
        var v = vars(p);
        if (v == null) return;
        int originalCT = (int)active(v);
        Selection before = Selection.read(v);
        boolean accepted = false;
        boolean committed = false;
        boolean forward = false;
        boolean oldForward = d.getBoolean("PRESS_W"), oldSpace = d.getBoolean("PRESS_SPACE");
        boolean oldInject = d.getBoolean("jslop_fwd_inject");
        try {
            if (ten) {
                // Existing specialized variant handler retains legacy Piercing Blood IDs and crouch behavior.
                TenShadowsSlotBindings.activate(p, binding, true);
                accepted = d.getDouble("skill") != 0D || d.getBoolean("PRESS_Z");
                committed = accepted;
                if (accepted) HELD.put(p.getUUID(), new Held(ct, binding, true, false, false));
                return;
            }
            int slot = spirit ? 12 : binding;
            int roster = -1;
            String identity = null;
            if (copied || spirit) {
                identity = dynamicIdentity(p, ct, binding);
                if (identity == null) return;
                roster = locate(p, ct, identity);
                if (roster < 0) return;
            }
            if (!switchTo(p, ct)) return;
            v = vars(p);
            if (v == null) return;
            if (copied) {
                accepted = startCopied(p, v, roster);
                committed = accepted;
                if (accepted) HELD.put(p.getUUID(), new Held(ct, binding, false, true, false));
                return;
            }
            if (ct == 5 && slot == 20) {
                var a = p.server.getAdvancements().getAdvancement(new ResourceLocation("jujutsucraft", "skill_curseis_lifted"));
                if (a == null || !p.getAdvancements().getOrStartProgress(a).isDone()) return;
            }
            // Resolve via the real, non-permissive selector so all character-specific
            // availability checks, names, CE modifiers and forms remain authoritative.
            boolean heavenly = HeavenlySkillSet.active(p);
            if (heavenly) {
                if (ct != HeavenlySkillSet.TECHNIQUE || !HeavenlySkillSet.validSlot(slot)) return;
                // Exact HR selection uses the same TechniqueDecide call as the wheel,
                // not the native/addon wheel's search for the next skill.
                HeavenlySkillSet.describe(p, slot);
            } else if (spirit) {
                if (!selectSpirit(p, identity)) return;
            } else {
                v.PlayerSelectCurseTechnique = slot;
                v.PlayerSelectCurseTechniqueName = MISSING;
                v.noChangeTechnique = true;
                KeyChangeTechniqueOnKeyPressedProcedure.execute(p.level(), p.getX(), p.getY(), p.getZ(), p);
            }
            if (!matches(p, ct, slot)) return;
            v = vars(p);
            if (v == null) return;
            if (heavenly && !HeavenlySkillSet.canonical(v)) return;
            int skill = ct * 100 + slot;
            if ((!v.PhysicalAttack && TechniqueCooldownManager.getPostDomainRemainingTicks(p) > 0)
                    || TechniqueCooldownManager.isOnCooldown(p, skill)
                    || (!p.isCreative() && v.PlayerCursePower < v.PlayerSelectCurseTechniqueCost)) return;
            if (slot == 0) {
                accepted = CombatManager.setBoundAttack(p, true);
                committed = accepted;

                if (accepted) {
                    HELD.put(p.getUUID(),
                            new Held(ct, binding, false, false, false));
                }
                return;
            }
            // Preserve the existing synthetic movement flags for dash and physical abilities.
            forward = ct == -1 ? slot == 5 || slot == 7 : slot == 5 || slot == 6 || slot == 7;
            boolean space = ct == -1 ? slot == 6 : slot == 3 || slot == 4;
            d.putBoolean("PRESS_W", forward);
            d.putBoolean("PRESS_SPACE", space);
            if (forward) d.putBoolean("jslop_fwd_inject", true);
            if (ct == 2 && slot == 9) d.putBoolean("jslop_teleport_auth", true);
            if (spirit) {
                // The summon executes later; re-resolve its identity immediately before spawning.
                d.putString(CSM_ID, identity);
                d.putInt("jslop_csm_target_idx", roster);
            }
            Request r = new Request(p, ct, slot, v.PlayerSelectCurseTechniqueName, spirit ? identity : null);
            REQUEST.set(r);
            try {
                KeyStartTechniqueOnKeyPressedProcedure.execute(p.level(), p.getX(), p.getY(), p.getZ(), p);
            } finally { REQUEST.remove(); }
            if (r.rejected) return;
            // Cancel Domain is a long press owned by a KeyStart HEAD hook,
            // so it intentionally has PRESS_Z but no native skill number yet.
            accepted = d.getDouble("skill") != 0D || (slot == 21 && d.getBoolean("abyss_cancel_domain_auth") && d.getBoolean("PRESS_Z"));
            // Mahito's instantaneous toggles and a successful Flash Step finish with skill=0.
            // Flash Step only starts its cooldown after actual movement; no held cast is needed.
            committed = accepted || (ct == 15 && (slot == 12 || slot == 13 || slot == 15))
                    || (heavenly && slot == HeavenlySkillSet.FLASH
                        && TechniqueCooldownManager.isOnCooldown(p, HeavenlySkillSet.FLASH_ID));
            if (accepted) HELD.put(p.getUUID(), new Held(ct, binding, false, false, forward));
        } catch (RuntimeException ex) {
            Abyss.LOGGER.warn("Exact ability slot ct={} selection={} failed", ct, binding, ex);
        } finally {
            if (!accepted && d.getDouble("skill") == 0D) {
                d.putBoolean("PRESS_Z", false);
                d.putBoolean("PRESS_W", oldForward);
                d.putBoolean("PRESS_SPACE", oldSpace);
                d.putBoolean("jslop_fwd_inject", oldInject);
                d.remove("jslop_csm_target_idx");
                d.remove(CSM_ID);
                if (binding == 9) d.remove("jslop_teleport_auth");
                if (!committed) {
                    // Failed keybinds should not move the wheel to a replacement skill.
                    try {
                        if (switchTo(p, originalCT)) {
                            var restored = vars(p);
                            if (restored != null) before.restore(p, restored);
                        }
                    } catch (RuntimeException ex) {
                        Abyss.LOGGER.warn("Could not restore selection after rejected ability binding", ex);
                    }
                }
            }
        }
    }
    /** CSM uses Abyss's own roster rather than JC's native name-indexed list. */
    private static boolean selectSpirit(ServerPlayer p, String identity) {
        var v = vars(p);
        if (v == null || active(v) != 18D || p.level().dimension().location().equals(
                new ResourceLocation("jujutsucraft", "cursed_spirit_manipulation_dimension"))) return false;
        int index = locate(p, 18, identity);
        if (index < 0 || ChangeTechniqueTestProcedure.execute(p.level(), p.getX(), p.getY(), p.getZ(), p, 18D, 12D)) return false;
        var e = CsmRoster.getSpirits(p).get(index);
        TechniqueDecideProcedure.execute(p, true, false, 0D, 18D, 12D, e.displayName + " ×" + e.count);
        return true;
    }
    /** During the synchronous cast transaction only, retain the exact CSM selection. */
    public static boolean forceSpiritSelection(ServerPlayer p) {
        Request r = REQUEST.get();
        if (r == null || r.player != p || r.spiritIdentity == null) return false;
        if (!selectSpirit(p, r.spiritIdentity)) r.rejected = true;
        return true;
    }
    private static boolean startCopied(ServerPlayer p, JujutsucraftModVariables.PlayerVariables v, int index) {
        if (TechniqueCooldownManager.getPostDomainRemainingTicks(p) > 0
                || p.hasEffect(JujutsucraftModMobEffects.UNSTABLE.get())) return false;
        var list = p.getPersistentData().getList("jslop_yuta_registered", Tag.TAG_COMPOUND);
        if (index < 0 || index >= list.size()) return false;
        var entry = list.getCompound(index);
        if (!com.ghosts.abyss.yuta.YutaTechniqueRegistry.enabled(entry)) {
            return false;
        }
        int skill = (int)Math.round(entry.getDouble("skill"));
        if (skill == 2815) {
            return com.ghosts.abyss.angel.JacobsTrumpet.summonCopied(p);
        }
        if (skill <= 0 || (!p.isCreative() && TechniqueCooldownManager.isOnCooldown(p, skill))) return false;
        if (!LocateRikaProcedure.execute(p.level(), p) && !p.hasEffect(JujutsucraftModMobEffects.DOMAIN_EXPANSION.get())) {
            p.displayClientMessage(Component.translatable("message.abyss.yuta_rika_required"), true);
            return false;
        }
        TechniqueDecideProcedure.execute(p, false, false, entry.getDouble("ce_cost"), 5D, 100D + index, entry.getString("name"));
        if (!p.isCreative() && v.PlayerCursePower < v.PlayerSelectCurseTechniqueCost) return false;
        if (!p.isCreative()) v.PlayerCursePower -= v.PlayerSelectCurseTechniqueCost;
        v.syncPlayerVariables(p);
        ResetCounterProcedure.execute(p);
        var d = p.getPersistentData();
        d.putDouble("skill", skill);
        d.putDouble("COOLDOWN_TICKS", entry.getDouble("cooldown_ticks"));
        d.putBoolean("PRESS_Z", true);
        d.putBoolean("jslop_yuta_keybind_active", true);
        p.addEffect(new MobEffectInstance(JujutsucraftModMobEffects.CURSED_TECHNIQUE.get(), Integer.MAX_VALUE, 0, false, false));
        if (!p.isCreative()) TechniqueCooldownManager.startCooldown(p, skill, (int)entry.getDouble("cooldown_ticks"));
        return true;
    }
    // Special registry entries use the saved display name only for a one-time legacy
    // migration. Ambiguous names are rejected, never silently assigned by row number.
    public static String identityForName(ServerPlayer p, int ct, String name) {
        String id = null;
        if (ct == 5) {
            var list = p.getPersistentData().getList("jslop_yuta_registered", Tag.TAG_COMPOUND);
            for (int i = 0; i < list.size(); i++) {
                var e = list.getCompound(i);
                if (!name.equals(e.getString("name"))) continue;
                if (id != null) return null;
                id = copyIdentity(e);
            }
        } else if (ct == 18) {
            String label = name.replaceFirst(" ×[0-9]+$", "");
            for (var e : CsmRoster.getSpirits(p)) {
                if (!label.equals(e.displayName)) continue;
                if (id != null) return null;
                id = spiritIdentity(e);
            }
        }
        return id;
    }
    private static String copyIdentity(CompoundTag e) {
        return "copy:" + e.getDouble("skill") + ":" + e.getString("name") + ":" + e.getString("shikigami_name") + ":" + e.getDouble("shikigami_hp");
    }
    private static String spiritIdentity(CsmSpiritData e) {
        return e.isUnique && !e.uuid.isEmpty() ? "unique:" + e.uuid : "type:" + e.entityType;
    }
    private static String dynamicIdentity(ServerPlayer p, int ct, int binding) {
        var list = p.getPersistentData().getList("jujutsuslop_keybinds", Tag.TAG_COMPOUND);
        String found = null;
        boolean dirty = false;
        for (int i = 0; i < Math.min(8, list.size()); i++) {
            var e = list.getCompound(i);
            if (e.getInt("ct") != ct || e.getInt("select") != binding) continue;
            String id = e.getString("abyss_binding_identity");
            if (id.isEmpty()) {
                id = identityForName(p, ct, e.getString("name"));
                if (id == null) return null;
                e.putString("abyss_binding_identity", id);
                dirty = true;
            }
            if (found != null && !found.equals(id)) return null;
            found = id;
        }
        if (dirty) p.getPersistentData().put("jujutsuslop_keybinds", list);
        return found;
    }
    private static int locate(ServerPlayer p, int ct, String id) {
        int found = -1;
        if (ct == 5) {
            var list = p.getPersistentData().getList("jslop_yuta_registered", Tag.TAG_COMPOUND);
            for (int i = 0; i < list.size(); i++) if (id.equals(copyIdentity(list.getCompound(i)))) {
                if (found >= 0) return -1;
                found = i;
            }
        } else if (ct == 18) {
            var list = CsmRoster.getSpirits(p);
            for (int i = 0; i < list.size(); i++) if (id.equals(spiritIdentity(list.get(i))) && list.get(i).count > 0) {
                if (found >= 0) return -1;
                found = i;
            }
        }
        return found;
    }
    /** Runs just before CsmSummonMixin. Never let an exhausted/moved roster entry fall back to another spirit. */
    public static boolean rejectCsmSummon(ServerPlayer p) {
        var d = p.getPersistentData();
        if (!d.contains(CSM_ID)) return false;
        String identity = d.getString(CSM_ID);
        d.remove(CSM_ID);
        int index = locate(p, 18, identity);
        if (index < 0 || d.getDouble("skill") != 1812D) {
            d.remove("jslop_csm_target_idx");
            d.putDouble("skill", 0D);
            return true;
        }
        d.putInt("jslop_csm_target_idx", index);
        return false;
    }
    @SubscribeEvent public static void tick(TickEvent.PlayerTickEvent e) {
        if (e.phase != TickEvent.Phase.END || !(e.player instanceof ServerPlayer p)) return;
        var d = p.getPersistentData();
        if (d.contains(CSM_ID) && d.getDouble("skill") != 1812D) {
            d.remove(CSM_ID);
            d.remove("jslop_csm_target_idx");
        }
    }
    @SubscribeEvent public static void logout(PlayerEvent.PlayerLoggedOutEvent e) {
        HELD.remove(e.getEntity().getUUID());
        var d = e.getEntity().getPersistentData();
        d.remove(CSM_ID);
        d.remove("jslop_csm_target_idx");
        d.remove("jslop_yuta_keybind_active");
        d.putBoolean("PRESS_Z", false);
    }
    @SubscribeEvent public static void clone(PlayerEvent.Clone e) {
        HELD.remove(e.getEntity().getUUID());
        var d = e.getEntity().getPersistentData();
        d.remove(CSM_ID);
        d.remove("jslop_csm_target_idx");
        d.remove("jslop_yuta_keybind_active");
        d.putBoolean("PRESS_Z", false);
    }
}
