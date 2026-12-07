package com.ghosts.abyss.network;

import com.ghosts.abyss.client.phone.PhoneAdaptationScreen;
import com.ghosts.abyss.tenshadows.MahoragaAdaptation;
import com.ghosts.abyss.util.TenShadowsHelper;
import net.mcreator.jujutsucraft.entity.EightHandledSwordDivergentSilaDivineGeneralMahoragaEntity;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.PacketDistributor;

import java.util.function.Supplier;

/** Read-only server-authoritative phone data; no client-provided entity UUIDs or NBT. */
public final class MahoragaAdaptationPackets {
    private MahoragaAdaptationPackets() {}
    public static final class Request {
        public Request() {}
        public Request(FriendlyByteBuf buf) {}
        public void encode(FriendlyByteBuf buf) {}
        public void handle(Supplier<NetworkEvent.Context> supplier) {
            var ctx = supplier.get();
            if (!ctx.getDirection().getReceptionSide().isServer()) { ctx.setPacketHandled(true); return; }
            ctx.enqueueWork(() -> {
                ServerPlayer player = ctx.getSender();
                if (player == null || !TenShadowsHelper.isTenShadows(player)) return;
                long now = player.serverLevel().getGameTime();
                var data = player.getPersistentData();
                long last = data.getLong("abyss_adaptation_request_time");
                if (now >= last && now - last < 10 && data.contains("abyss_adaptation_request_time")) return;
                data.putLong("abyss_adaptation_request_time", now);
                CompoundTag result = new CompoundTag();
                ItemStack wheel = MahoragaAdaptation.wheel(player);
                result.put("wheel", snapshot(wheel));
                result.putBoolean("hasShrine", MahoragaAdaptation.hasShrine(player));
                EightHandledSwordDivergentSilaDivineGeneralMahoragaEntity best = null;
                for (var summon : player.serverLevel().getEntitiesOfClass(EightHandledSwordDivergentSilaDivineGeneralMahoragaEntity.class,
                        player.getBoundingBox().inflate(160), e -> e.isAlive() && MahoragaAdaptation.ownedBy(e, player))) {
                    boolean domain = summon.getPersistentData().getBoolean("abyss_chimera_summon");
                    if (best == null || (best.getPersistentData().getBoolean("abyss_chimera_summon") && !domain)
                            || (best.getPersistentData().getBoolean("abyss_chimera_summon") == domain
                            && summon.distanceToSqr(player) < best.distanceToSqr(player))) best = summon;
                }
                result.putBoolean("summoned", best != null);
                if (best != null) {
                    result.put("mahoraga", snapshot(MahoragaAdaptation.wheel(best)));
                    result.putBoolean("domainCopy", best.getPersistentData().getBoolean("abyss_chimera_summon"));
                    result.putBoolean("worldSlash", MahoragaAdaptation.canUseWorldSlash(best));
                }
                ModNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new Sync(result));
            });
            ctx.setPacketHandled(true);
        }
    }
    private static CompoundTag snapshot(ItemStack stack) {
        CompoundTag result = new CompoundTag();
        result.putBoolean("equipped", !stack.isEmpty());
        ListTag list = new ListTag();
        for (var entry : MahoragaAdaptation.entries(stack).entrySet()) {
            if (list.size() >= 800) break;
            if (entry.getKey().length() > 128) continue;
            CompoundTag row = new CompoundTag();
            row.putString("key", entry.getKey()); row.putDouble("value", entry.getValue());
            list.add(row);
        }
        result.put("entries", list);
        return result;
    }
    public static final class Sync {
        private final CompoundTag data;
        public Sync(CompoundTag data) { this.data = data; }
        public Sync(FriendlyByteBuf buf) { CompoundTag tag = buf.readNbt(); data = tag == null ? new CompoundTag() : tag; }
        public void encode(FriendlyByteBuf buf) { buf.writeNbt(data); }
        public void handle(Supplier<NetworkEvent.Context> supplier) {
            var ctx = supplier.get();
            if (ctx.getDirection().getReceptionSide().isClient()) ctx.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> PhoneAdaptationScreen.accept(data)));
            ctx.setPacketHandled(true);
        }
    }
}
