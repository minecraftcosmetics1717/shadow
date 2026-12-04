package com.ghosts.abyss.network;

import com.ghosts.abyss.AbyssGamerules;
import com.ghosts.abyss.domain.open.OpenDomain;
import java.util.function.Supplier;

import com.ghosts.abyss.domain.core.DomainInstanceManager;
import com.ghosts.abyss.domain.open.OpenDomainLifecycle;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.registries.ForgeRegistries;

public class PacketToggleOpenDomain {
   public PacketToggleOpenDomain() {
   }

   public PacketToggleOpenDomain(FriendlyByteBuf buf) {
   }

   public void encode(FriendlyByteBuf buf) {
   }

   public void handle(Supplier<NetworkEvent.Context> contextSupplier) {
      NetworkEvent.Context ctx = contextSupplier.get();
      ctx.enqueueWork(() -> {
         ServerPlayer player = ctx.getSender();
         if (player != null) {
            if (AbyssGamerules.isEnabled(player, AbyssGamerules.OPEN_DOMAIN)) {
               if (!this.hasDomainExpansionEffect(player)
                       && !OpenDomainLifecycle
                       .isActive(player.getUUID())
                       && DomainInstanceManager
                       .getByOwner(player.getUUID()) == null) {

                  OpenDomain.toggle(player);
               }
            }
         }
      });
      ctx.setPacketHandled(true);
   }

   private boolean hasDomainExpansionEffect(ServerPlayer player) {
      return player.getActiveEffects().stream().anyMatch((effect) -> {
         ResourceLocation loc = ForgeRegistries.MOB_EFFECTS.getKey(effect.getEffect());
         return loc != null && loc.toString().equals("jujutsucraft:domain_expansion");
      });
   }
}