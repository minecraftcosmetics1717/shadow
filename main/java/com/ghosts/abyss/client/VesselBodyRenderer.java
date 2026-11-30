package com.ghosts.abyss.client;

import com.ghosts.abyss.entity.VesselBodyEntity;
import com.ghosts.abyss.vessel.VesselPossessionRegistry;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.UUID;

/** Vanilla player skin only. No Sukuna markings, armor layers or custom textures. */
@Mod.EventBusSubscriber(modid = "abyss", bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class VesselBodyRenderer extends MobRenderer<VesselBodyEntity, PlayerModel<VesselBodyEntity>> {
    private final PlayerModel<VesselBodyEntity> wide;
    private final PlayerModel<VesselBodyEntity> slim;

    public VesselBodyRenderer(EntityRendererProvider.Context context) {
        super(context, new PlayerModel<>(context.bakeLayer(ModelLayers.PLAYER), false), 0.5F);
        wide = model;
        slim = new PlayerModel<>(context.bakeLayer(ModelLayers.PLAYER_SLIM), true);
    }

    private static PlayerInfo info(VesselBodyEntity body) {
        ClientPacketListener connection = Minecraft.getInstance().getConnection();
        return connection == null ? null : body.vesselOwner().map(connection::getPlayerInfo).orElse(null);
    }

    @Override public ResourceLocation getTextureLocation(VesselBodyEntity body) {
        PlayerInfo info = info(body);
        if (info != null) return info.getSkinLocation();
        return DefaultPlayerSkin.getDefaultSkin(body.vesselOwner().orElse(new UUID(0L, 0L)));
    }

    @Override public void render(VesselBodyEntity body, float yaw, float partialTick, PoseStack stack,
                                 MultiBufferSource buffers, int light) {
        PlayerInfo info = info(body);
        model = info != null && "slim".equals(info.getModelName()) ? slim : wide;
        super.render(body, yaw, partialTick, stack, buffers, light);
    }

    @SubscribeEvent public static void register(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(VesselPossessionRegistry.BODY.get(), VesselBodyRenderer::new);
    }
}
