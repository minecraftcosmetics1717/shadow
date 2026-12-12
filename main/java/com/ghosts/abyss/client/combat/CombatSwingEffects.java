package com.ghosts.abyss.client.combat;

import com.ghosts.abyss.combat.CombatHitboxes;
import com.ghosts.abyss.combat.CombatNetwork;
import com.ghosts.abyss.combat.CombatProfiles;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.logging.LogUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.loading.FMLPaths;
import net.minecraftforge.registries.ForgeRegistries;
import org.joml.Matrix4f;
import org.slf4j.Logger;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;

/** Original, client-only procedural swing ribbons. No texture assets or damage logic. */
@Mod.EventBusSubscriber(modid = "abyss", bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class CombatSwingEffects {
    private static final Logger LOG = LogUtils.getLogger();
    private static final int LIFETIME = 6;
    private static final int SEGMENTS = 32;
    private static final int DEFAULT_COLOR = 0xF0F5FF;
    private static final List<Effect> EFFECTS = new ArrayList<>();
    private static final BufferBuilder BUFFER = new BufferBuilder(32768);
    private static ClientLevel currentLevel;
    private static int clock;
    private static boolean configured;
    private static boolean enabled = true, showOwn = true;
    private static float opacity = 0.85F;
    private static final Properties CONFIG = new Properties();
    private CombatSwingEffects() {}

    private record Effect(Vec3 center, float yaw, float pitch, double reach, float arc,
                          boolean reverse, boolean thrust, boolean vertical, int color, int start) {}

    // Called once by the existing server-authorized SOUND packet, even on a miss.
    public static void spawn(AbstractClientPlayer p, CombatNetwork.Visual message) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || p.level() != mc.level) return;
        if (!CombatProfiles.bladeEffect(message.type(), message.index())) return;
        syncLevel(mc.level);
        configure();
        if (!enabled || (!showOwn && p == mc.player)) return;
        boolean thrust = CombatProfiles.thrustEffect(message.type(), message.index());
        double reach = CombatHitboxes.reach(message.type());
        float arc = CombatHitboxes.arc(message.type(), message.index());
        boolean vertical = CombatProfiles.verticalSweep(message.type(), message.index());
        boolean leftHand = (p.getMainArm() == HumanoidArm.LEFT) ^ message.offHand();
        boolean reverse = CombatProfiles.reverseSweep(message.type(), message.index()) ^ leftHand;
        var stack = message.offHand() ? p.getOffhandItem() : p.getMainHandItem();
        ResourceLocation item = ForgeRegistries.ITEMS.getKey(stack.getItem());
        int color = colorFor(item);
        // A world-space effect remains at the place the swing happened, rather than following the camera.
        Vec3 center = p.getEyePosition().add(0.0D, -0.38D, 0.0D);
        EFFECTS.add(new Effect(center, p.getYRot(), p.getXRot(), reach, arc, reverse, thrust, vertical, color, clock));
    }

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        syncLevel(mc.level);
        if (mc.level == null || mc.isPaused()) return;
        clock++;
        EFFECTS.removeIf(e -> clock - e.start >= LIFETIME);
    }

    @SubscribeEvent
    public static void logout(ClientPlayerNetworkEvent.LoggingOut event) {
        syncLevel(null);
    }

    private static void syncLevel(ClientLevel level) {
        if (level != currentLevel) {
            EFFECTS.clear();
            clock = 0;
            currentLevel = level;
        }
    }

    private static void configure() {
        if (configured) return;
        configured = true;
        Path path = FMLPaths.CONFIGDIR.get().resolve("abyss-combat-effects.properties");
        try {
            if (Files.exists(path)) {
                try (var reader = Files.newBufferedReader(path)) { CONFIG.load(reader); }
            } else {
                CONFIG.setProperty("enabled", "true");
                CONFIG.setProperty("show_own_effects", "true");
                CONFIG.setProperty("opacity", "0.85");
                CONFIG.setProperty("color.default", "F0F5FF");
                CONFIG.setProperty("color.jujutsucraft.split_soul_katana", "F0F5FF");
                CONFIG.setProperty("color.jujutsucraft.inverted_spear_of_heaven", "F0F5FF");
                Files.createDirectories(path.getParent());
                try (var writer = Files.newBufferedWriter(path)) {
                    CONFIG.store(writer, "Abyss combat effects. Colors: 6-digit RGB hex. Restart client after edits.");
                }
            }
        } catch (IOException | IllegalArgumentException ex) {
            LOG.warn("Could not read Abyss combat effects configuration; using available defaults", ex);
        }
        enabled = Boolean.parseBoolean(CONFIG.getProperty("enabled", "true"));
        showOwn = Boolean.parseBoolean(CONFIG.getProperty("show_own_effects", "true"));
        try {
            float value = Float.parseFloat(CONFIG.getProperty("opacity", "0.85"));
            if (Float.isFinite(value)) opacity = Math.max(0F, Math.min(1F, value));
        } catch (NumberFormatException ignored) { }
    }

    private static int colorFor(ResourceLocation item) {
        int fallback = parseColor(CONFIG.getProperty("color.default"), DEFAULT_COLOR);
        if (item == null) return fallback;
        return parseColor(CONFIG.getProperty("color." + item.getNamespace() + "." + item.getPath()), fallback);
    }

    private static int parseColor(String value, int fallback) {
        if (value == null) return fallback;
        String hex = value.trim().replaceFirst("^#", "");
        if (!hex.matches("[0-9a-fA-F]{6}")) return fallback;
        return Integer.parseInt(hex, 16);
    }

    @SubscribeEvent
    public static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES || EFFECTS.isEmpty()) return;
        if (Minecraft.getInstance().level != currentLevel || opacity <= 0F) return;
        Vec3 camera = event.getCamera().getPosition();
        Matrix4f view = event.getPoseStack().last().pose();
        float delta = event.getPartialTick();
        // Draw in world space with depth testing, no depth writes and a double-sided translucent surface.
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        RenderSystem.setShaderColor(1F, 1F, 1F, 1F);
        try {
            BUFFER.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
            for (Effect e : EFFECTS) {
                float life = clamp((clock - e.start + delta) / LIFETIME);
                if (e.thrust) drawThrust(BUFFER, view, camera, e, life);
                else drawArc(BUFFER, view, camera, e, life);
            }
            BufferUploader.drawWithShader(BUFFER.end());
        } finally {
            RenderSystem.depthMask(true);
            RenderSystem.enableCull();
            RenderSystem.disableBlend();
            RenderSystem.defaultBlendFunc();
            RenderSystem.setShaderColor(1F, 1F, 1F, 1F);
        }
    }

    private static void drawArc(BufferBuilder out, Matrix4f view, Vec3 camera, Effect e, float life) {
        // Reveal the curve in swing order, hold briefly, then let the tail disappear.
        float head = Math.max(0.22F, smooth(clamp(life / 0.48F)));
        float tail = 0.78F * smooth(clamp((life - 0.38F) / 0.62F));
        float fade = (1F - smooth(clamp((life - 0.38F) / 0.62F))) * opacity;
        for (int i = 0; i < SEGMENTS; i++) {
            float u = i / (float) SEGMENTS, v = (i + 1F) / SEGMENTS;
            float a = tail + (head - tail) * u, b = tail + (head - tail) * v;
            float taperA = taper(u), taperB = taper(v);
            // Broad translucent wake and a narrower bright outer lip.
            arcStrip(out, view, camera, e, a, b, taperA, taperB, 0.31D, 0.12D,
                    0.02F, 0.28F * fade, darken(e.color));
            arcStrip(out, view, camera, e, a, b, taperA, taperB, 0.12D, 0.04D,
                    0.28F * fade, 0.88F * fade, e.color);
            arcStrip(out, view, camera, e, a, b, taperA, taperB, 0.04D, 0.0D,
                    0.88F * fade, 0.03F, brighten(e.color));
        }
    }

    private static void arcStrip(BufferBuilder out, Matrix4f view, Vec3 camera, Effect e,
                                 float a, float b, float taperA, float taperB,
                                 double inner, double outer, float alphaInner, float alphaOuter, int color) {
        vertex(out, view, camera, arcPoint(e, a, inner * taperA), color, alphaInner * taperA);
        vertex(out, view, camera, arcPoint(e, b, inner * taperB), color, alphaInner * taperB);
        vertex(out, view, camera, arcPoint(e, b, outer * taperB), color, alphaOuter * taperB);
        vertex(out, view, camera, arcPoint(e, a, outer * taperA), color, alphaOuter * taperA);
    }

    private static Vec3 arcPoint(Effect e, float progress, double inset) {
        float travel = e.reverse ? 1F - progress : progress;
        float offset = travel - 0.5F;
        // Vertical blade attacks follow the pitch plane instead of drawing a flat crescent.
        float yaw = e.yaw + offset * (e.vertical ? 9F : e.arc);
        float pitch = Math.max(-90F, Math.min(90F,
                e.pitch + offset * (e.vertical ? e.arc : 9F)));
        double radius = e.reach * (0.94D - inset);
        return e.center.add(Vec3.directionFromRotation(pitch, yaw).scale(radius));
    }

    private static void drawThrust(BufferBuilder out, Matrix4f view, Vec3 camera, Effect e, float life) {
        Vec3 forward = Vec3.directionFromRotation(e.pitch, e.yaw);
        Vec3 right = Vec3.directionFromRotation(0F, e.yaw + 90F);
        Vec3 up = right.cross(forward).normalize();
        Vec3 base = e.center.add(right.scale(e.reverse ? -0.12D : 0.12D));
        float fade = opacity * (1F - smooth(life));
        double front = e.reach * (0.55D + 0.43D * smooth(clamp(life / 0.35F)));
        double back = e.reach * (0.23D + 0.40D * life);
        // Two crossed tapered ribbons are visible from different camera angles.
        thrustStrip(out, view, camera, base, forward, right, back, front, 0.16D, e.color, fade);
        thrustStrip(out, view, camera, base, forward, up, back, front, 0.11D, brighten(e.color), fade * 0.7F);
    }

    private static void thrustStrip(BufferBuilder out, Matrix4f view, Vec3 camera, Vec3 base,
                                    Vec3 direction, Vec3 side, double back, double front,
                                    double width, int color, float alpha) {
        for (int i = 0; i < 20; i++) {
            float a = i / 20F, b = (i + 1F) / 20F;
            Vec3 pa = base.add(direction.scale(back + (front - back) * a));
            Vec3 pb = base.add(direction.scale(back + (front - back) * b));
            double wa = width * taper(a), wb = width * taper(b);
            float aa = alpha * taper(a), ab = alpha * taper(b);
            for (int sign : new int[]{-1, 1}) {
                vertex(out, view, camera, pa, color, aa);
                vertex(out, view, camera, pb, color, ab);
                vertex(out, view, camera, pb.add(side.scale(sign * wb)), color, 0F);
                vertex(out, view, camera, pa.add(side.scale(sign * wa)), color, 0F);
            }
        }
    }

    private static void vertex(BufferBuilder out, Matrix4f view, Vec3 camera, Vec3 pos, int color, float alpha) {
        Vec3 relative = pos.subtract(camera);
        out.vertex(view, (float)relative.x, (float)relative.y, (float)relative.z)
                .color((color >> 16 & 255) / 255F, (color >> 8 & 255) / 255F,
                        (color & 255) / 255F, clamp(alpha)).endVertex();
    }
    private static float clamp(float n) { return Math.max(0F, Math.min(1F, n)); }
    private static float smooth(float n) { return n * n * (3F - 2F * n); }
    private static float taper(float u) { return (float)Math.pow(Math.max(0D, Math.sin(Math.PI * u)), 0.65D); }
    private static int darken(int rgb) {
        return ((int)((rgb >> 16 & 255) * 0.60F) << 16)
                | ((int)((rgb >> 8 & 255) * 0.60F) << 8) | (int)((rgb & 255) * 0.60F);
    }
    private static int brighten(int rgb) {
        int r = ((rgb >> 16 & 255) + 255) / 2;
        int g = ((rgb >> 8 & 255) + 255) / 2;
        int b = ((rgb & 255) + 255) / 2;
        return r << 16 | g << 8 | b;
    }
}
