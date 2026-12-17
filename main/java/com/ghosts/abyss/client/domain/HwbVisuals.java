package com.ghosts.abyss.client.domain;

import com.ghosts.abyss.domain.surehit.HwbVisualNetwork;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import dev.kosmx.playerAnim.api.layered.IAnimation;
import dev.kosmx.playerAnim.api.layered.KeyframeAnimationPlayer;
import dev.kosmx.playerAnim.api.layered.ModifierLayer;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationAccess;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationFactory;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;
import org.joml.Matrix4f;

import java.util.*;

/** Persistent player-local Hollow Wicker Basket visuals with independent arm-only pose. */
@Mod.EventBusSubscriber(modid = "abyss", value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class HwbVisuals {
    private static final ResourceLocation LAYER = new ResourceLocation("abyss", "hwb_sign");
    private static final ResourceLocation ANIMATION = new ResourceLocation("abyss", "hwb_sign_hold");
    // Private batch: no flushing unrelated world or entity render buffers.
    private static final MultiBufferSource.BufferSource BASKET_BUFFERS =
            MultiBufferSource.immediate(new BufferBuilder(65536));
    private static final RenderType BASKET_RENDER_TYPE = BasketRenderTypes.ENERGY;

    // Same sorted, textureless, translucent render state as Ryu's DischargeBeamRenderer.
    private static final class BasketRenderTypes extends RenderType {
        private BasketRenderTypes() {
            super("abyss_hwb_energy_helper", DefaultVertexFormat.POSITION_COLOR,
                    VertexFormat.Mode.QUADS, 256, false, true, () -> {}, () -> {});
        }
        private static final RenderType ENERGY = RenderType.create(
                "abyss_hwb_energy", DefaultVertexFormat.POSITION_COLOR,
                VertexFormat.Mode.QUADS, 65536, false, true,
                RenderType.CompositeState.builder()
                        .setShaderState(POSITION_COLOR_SHADER)
                        .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                        .setCullState(NO_CULL)
                        .setDepthTestState(LEQUAL_DEPTH_TEST)
                        .setWriteMaskState(COLOR_WRITE)
                        .createCompositeState(false));
    }
    private static final Map<UUID, View> VIEWS = new HashMap<>();
    private static final Map<UUID, AbstractClientPlayer> POSED = new HashMap<>();
    private static ClientLevel level;
    private static int clock;

    private record View(HwbVisualNetwork.State state, int refreshed) {}

    private HwbVisuals() {}

    @Mod.EventBusSubscriber(modid = "abyss", value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class Setup {
        @SubscribeEvent
        public static void setup(FMLClientSetupEvent e) {
            e.enqueueWork(() -> PlayerAnimationFactory.ANIMATION_DATA_FACTORY.registerFactory(LAYER, 2200, p -> new ModifierLayer<>()));
        }
    }

    @SuppressWarnings("unchecked")
    private static ModifierLayer<IAnimation> layer(AbstractClientPlayer p) {
        var a = PlayerAnimationAccess.getPlayerAssociatedData(p).get(LAYER);
        return a instanceof ModifierLayer<?> l ? (ModifierLayer<IAnimation>) l : null;
    }

    private static void clearPose(UUID id) {
        var p = POSED.remove(id);
        if (p != null) {
            var l = layer(p);
            if (l != null) l.setAnimation(null);
        }
    }

    private static void syncLevel(ClientLevel next) {
        if (level == next) return;
        for (UUID id : new ArrayList<>(POSED.keySet())) clearPose(id);
        VIEWS.clear();
        level = next;
        clock = 0;
    }

    public static void receive(HwbVisualNetwork.State s) {
        var mc = Minecraft.getInstance();
        syncLevel(mc.level);
        if (level == null || !level.dimension().location().equals(s.dimension())) return;
        if (!s.active()) {
            VIEWS.remove(s.uuid());
            clearPose(s.uuid());
            return;
        }
        VIEWS.put(s.uuid(), new View(s, clock));
    }

    private static boolean matches(LivingEntity p, View v) {
        return v != null && p.isAlive() && p.getId() == v.state.id() && p.level() == level;
    }

    /** Used by native NPC animation predicates; the synchronized session is the sole owner. */
    public static boolean active(LivingEntity e) {
        return matches(e, VIEWS.get(e.getUUID()));
    }

    /** Perfect Body keeps its actual combat arms free. Its rendered extra arms maintain the sign. */
    public static boolean extraArmSign(AbstractClientPlayer p) {
        var v = VIEWS.get(p.getUUID());
        return matches(p, v) && v.state.perfect();
    }

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        var mc = Minecraft.getInstance();
        syncLevel(mc.level);
        if (level == null || mc.isPaused()) return;
        clock++;
        VIEWS.entrySet().removeIf(x -> clock - x.getValue().refreshed > 60);
        for (var p : level.players()) {
            View v = VIEWS.get(p.getUUID());
            if (!matches(p, v) || v.state.perfect()) {
                clearPose(p.getUUID());
                continue;
            }
            if (POSED.get(p.getUUID()) == p) continue;
            clearPose(p.getUUID());
            var l = layer(p);
            var anim = PlayerAnimationRegistry.getAnimation(ANIMATION);
            if (l != null && anim != null) {
                l.setAnimation(new KeyframeAnimationPlayer(anim, 0));
                POSED.put(p.getUUID(), p);
            }
        }
        for (UUID id : new ArrayList<>(POSED.keySet())) {
            var p = POSED.get(id);
            if (!matches(p, VIEWS.get(id)) || level.getEntity(p.getId()) != p) clearPose(id);
        }
    }

    @SubscribeEvent
    public static void logout(ClientPlayerNetworkEvent.LoggingOut e) {
        syncLevel(null);
    }

    @SubscribeEvent
    public static void render(RenderLevelStageEvent e) {
        if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES
                || VIEWS.isEmpty() || level == null || level != Minecraft.getInstance().level) return;
        Vec3 cam = e.getCamera().getPosition();
        Matrix4f m = e.getPoseStack().last().pose();
        float pt = e.getPartialTick();
        RenderSystem.setShaderColor(1F, 1F, 1F, 1F);
        VertexConsumer out = BASKET_BUFFERS.getBuffer(BASKET_RENDER_TYPE);
        try {
            for (View v : VIEWS.values()) {
                if (!(level.getEntity(v.state.id()) instanceof LivingEntity p)
                        || !p.getUUID().equals(v.state.uuid()) || !matches(p, v)) continue;
                Vec3 base = new Vec3(Mth.lerp(pt, p.xOld, p.getX()),
                        Mth.lerp(pt, p.yOld, p.getY()), Mth.lerp(pt, p.zOld, p.getZ())).subtract(cam);
                double radius = Math.max(1.18D, p.getBbHeight() * .68D);
                if(!(p instanceof AbstractClientPlayer))radius=Math.max(radius,p.getBbWidth()*.85D);
                Vec3 center = base.add(0D, radius - .05D, 0D);
                // Minecraft yaw increases from +Z towards -X. Keep the lattice upright
                // and turn it with the interpolated look yaw, never with a time phase.
                double yaw = Math.toRadians(p.getViewYRot(pt)) + Math.PI / 2D;
                drawBasket(out, m, center, radius, yaw);
            }
        } finally {
            // Flush this private batch with Ryu-style sorted alpha blending and world depth testing.
            BASKET_BUFFERS.endBatch(BASKET_RENDER_TYPE);
        }
    }

    private static final int MERIDIAN_CIRCLES = 6; // 12 vertical arcs
    private static final int CIRCLE_STEPS = 48, TUBE_SIDES = 12;
    private static final double[] LATITUDES = {-60D, -30D, 0D, 30D, 60D};
    // Width is measured in blocks, not longitude degrees: uniform at every latitude.
    private static final double STRAND_RADIUS = .050D;
    private static final double CORE_SCALE = .50D;
    private static final double TAU = Math.PI * 2D;
    private static final Vec3 UP = new Vec3(0D, 1D, 0D);
    private static final double[] PATH_COS = new double[CIRCLE_STEPS + 1];
    private static final double[] PATH_SIN = new double[CIRCLE_STEPS + 1];
    private static final double[] SIDE_COS = new double[TUBE_SIDES + 1];
    private static final double[] SIDE_SIN = new double[TUBE_SIDES + 1];
    static {
        for (int i = 0; i <= CIRCLE_STEPS; i++) {
            double a = TAU * (i % CIRCLE_STEPS) / CIRCLE_STEPS;
            PATH_COS[i] = Math.cos(a); PATH_SIN[i] = Math.sin(a);
        }
        for (int i = 0; i <= TUBE_SIDES; i++) {
            double a = TAU * (i % TUBE_SIDES) / TUBE_SIDES;
            SIDE_COS[i] = Math.cos(a); SIDE_SIN[i] = Math.sin(a);
        }
    }

    private static void drawBasket(VertexConsumer out, Matrix4f m, Vec3 center,
                                   double radius, double yaw) {
        // Closed great circles: each is two vertical meridians on the same true sphere.
        for (int k = 0; k < MERIDIAN_CIRCLES; k++) {
            double a = yaw + Math.PI * k / MERIDIAN_CIRCLES;
            Vec3 axis = new Vec3(Math.cos(a), 0D, Math.sin(a));
            energyRing(out, m, center, radius, axis, UP);
        }
        // Five latitude rings, with exactly one at the equator and no extra rims.
        Vec3 xAxis = new Vec3(Math.cos(yaw), 0D, Math.sin(yaw));
        Vec3 zAxis = new Vec3(-Math.sin(yaw), 0D, Math.cos(yaw));
        for (double degrees : LATITUDES) {
            double lat = Math.toRadians(degrees);
            Vec3 ringCenter = center.add(0D, radius * Math.sin(lat), 0D);
            energyRing(out, m, ringCenter, radius * Math.cos(lat), xAxis, zAxis);
        }
    }

    private static void energyRing(VertexConsumer out, Matrix4f m, Vec3 center,
                                   double radius, Vec3 a, Vec3 b) {
        Vec3 normal = a.cross(b).normalize();
        // Same two-layer construction and alpha values as Ryu's beam, recolored pink.
        tube(out, m, center, radius, a, b, normal, STRAND_RADIUS, 243, 89, 150, 190);
        tube(out, m, center, radius, a, b, normal, STRAND_RADIUS * CORE_SCALE, 255, 225, 238, 225);
    }

    // A closed curved tube with a circular cross-section, not a flat surface ribbon.
    // At each path angle the radial and normal vectors form its cross-section frame.
    private static void tube(VertexConsumer out, Matrix4f m, Vec3 center, double radius,
                             Vec3 a, Vec3 b, Vec3 normal, double thickness,
                             int red, int green, int blue, int alpha) {
        for (int j = 0; j < CIRCLE_STEPS; j++) {
            double ax = a.x * PATH_COS[j] + b.x * PATH_SIN[j];
            double ay = a.y * PATH_COS[j] + b.y * PATH_SIN[j];
            double az = a.z * PATH_COS[j] + b.z * PATH_SIN[j];
            double bx = a.x * PATH_COS[j + 1] + b.x * PATH_SIN[j + 1];
            double by = a.y * PATH_COS[j + 1] + b.y * PATH_SIN[j + 1];
            double bz = a.z * PATH_COS[j + 1] + b.z * PATH_SIN[j + 1];
            for (int k = 0; k < TUBE_SIDES; k++) {
                vertex(out, m, center, radius, ax, ay, az, normal, thickness, k, red, green, blue, alpha);
                vertex(out, m, center, radius, ax, ay, az, normal, thickness, k + 1, red, green, blue, alpha);
                vertex(out, m, center, radius, bx, by, bz, normal, thickness, k + 1, red, green, blue, alpha);
                vertex(out, m, center, radius, bx, by, bz, normal, thickness, k, red, green, blue, alpha);
            }
        }
    }

    private static void vertex(VertexConsumer out, Matrix4f m, Vec3 center, double radius,
                               double dx, double dy, double dz, Vec3 normal,
                               double thickness, int side, int red, int green, int blue, int alpha) {
        double radial = radius + thickness * SIDE_COS[side];
        double perpendicular = thickness * SIDE_SIN[side];
        out.vertex(m, (float)(center.x + dx * radial + normal.x * perpendicular),
                (float)(center.y + dy * radial + normal.y * perpendicular),
                (float)(center.z + dz * radial + normal.z * perpendicular))
                .color(red, green, blue, alpha).endVertex();
    }
}
