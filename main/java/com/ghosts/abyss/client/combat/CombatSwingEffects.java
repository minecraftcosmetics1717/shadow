package com.ghosts.abyss.client.combat;

import com.ghosts.abyss.combat.CombatHitboxes;
import com.ghosts.abyss.combat.CombatNetwork;
import com.ghosts.abyss.combat.CombatProfiles;
import com.ghosts.abyss.combat.CombatTrailStyle;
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
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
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
import java.util.UUID;

/** World-space attack ribbons and private, server-authorized readiness sparks. */
@Mod.EventBusSubscriber(modid = "abyss", bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class CombatSwingEffects {
    private static final Logger LOG = LogUtils.getLogger();
    private static final int LIFETIME = 6, SEGMENTS = 32;
    private static final int DEFAULT_COLOR = 0xF0F5FF;
    private static final float HINT_PARTICLE_SCALE = .14F;
    private static final int HINT_PARTICLE_LIFETIME = 6;
    private static final ResourceLocation HINT_PARTICLE = new ResourceLocation("jujutsucraft", "particle_black_flash_1");
    private static final List<Effect> EFFECTS = new ArrayList<>();
    private static final BufferBuilder BUFFER = new BufferBuilder(65536);
    private static ClientLevel currentLevel;
    private static int clock;
    private static boolean configured, enabled = true, showOwn = true, showHints = true;
    private static float opacity = .85F;
    private static final Properties CONFIG = new Properties();
    private CombatSwingEffects() {}

    private static final class Effect {
        final UUID owner;
        final Vec3 center;
        final float yaw, pitch, arc;
        final double reach;
        final boolean reverse, vertical, leftHand, offHand;
        final int color, start, type, index;
        final CombatTrailStyle style;
        boolean hint;
        int emitted;
        Effect(LivingEntity p, CombatNetwork.Visual m, Vec3 center, double reach, float arc,
               boolean reverse, boolean vertical, boolean leftHand, int color, CombatTrailStyle style, float yaw, float pitch) {
            this.owner = p.getUUID(); this.center = center; this.yaw = yaw; this.pitch = pitch;
            this.reach = reach; this.arc = arc; this.reverse = reverse; this.vertical = vertical;
            this.leftHand = leftHand; this.offHand = m.offHand(); this.color = color; this.start = clock;
            this.type = m.type(); this.index = m.index(); this.style = style;
        }
    }

    /** The existing SOUND packet creates every swing effect, including misses. */
    public static void spawn(AbstractClientPlayer p, CombatNetwork.Visual message) {
        spawn((LivingEntity)p, message);
    }
    /** NPCs use the exact same trail geometry and client configuration. */
    public static void spawn(LivingEntity p, CombatNetwork.Visual message) {
        spawnNative(p, message, p.getEyePosition().add(0D, -.38D, 0D), p.getYRot(), p.getXRot());
    }

    /** Native NPC effects preserve the server-side attack direction, including barrage variation. */
    public static void spawnNative(LivingEntity p, CombatNetwork.Visual message, Vec3 center, float yaw, float pitch) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || p.level() != mc.level) return;
        syncLevel(mc.level); configure();
        if (!enabled || opacity <= 0F || (!showOwn && p == mc.player)) return;
        CombatTrailStyle style = CombatTrailStyle.of(message.type(), message.index());
        double reach = CombatHitboxes.reach(message.type());
        if (style == CombatTrailStyle.PUNCH) reach = Math.min(reach, 2.35D);
        float arc = CombatHitboxes.arc(message.type(), message.index());
        boolean vertical = CombatProfiles.verticalSweep(message.type(), message.index());
        boolean leftHand = (p.getMainArm() == HumanoidArm.LEFT) ^ message.offHand();
        boolean reverse = CombatProfiles.reverseSweep(message.type(), message.index()) ^ leftHand;
        var stack = message.offHand() ? p.getOffhandItem() : p.getMainHandItem();
        int color = colorFor(ForgeRegistries.ITEMS.getKey(stack.getItem()));
        EFFECTS.add(new Effect(p, message, center, reach, arc, reverse, vertical, leftHand, color, style, yaw, pitch));
    }

    /** A subsequent private packet marks the existing trail, never creates another swing. */
    public static void hint(AbstractClientPlayer p, CombatNetwork.Visual message) {
        Minecraft mc = Minecraft.getInstance();
        if (p != mc.player || mc.level == null || mc.level != currentLevel || !showHints) return;
        for (int i = EFFECTS.size() - 1; i >= 0; i--) {
            Effect e = EFFECTS.get(i);
            if (e.owner.equals(p.getUUID()) && e.type == message.type() && e.index == message.index()
                    && e.offHand == message.offHand() && clock - e.start <= 2) {
                e.hint = true;
                return;
            }
        }
    }

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        syncLevel(mc.level);
        if (mc.level == null || mc.isPaused()) return;
        clock++;
        for (Effect e : EFFECTS) {
            int age = clock - e.start;
            if (!e.hint || age >= LIFETIME) continue;
            while (e.emitted < 2 && age >= e.emitted + 2) {
                float u = e.emitted == 0 ? .38F : .72F;
                float life = clamp(age / (float)LIFETIME);
                Vec3 pos = hintPoint(e, u, life);
                var type = ForgeRegistries.PARTICLE_TYPES.getValue(HINT_PARTICLE);
                if (type instanceof SimpleParticleType particleType) {
                    var particle = mc.particleEngine.createParticle(particleType, pos.x, pos.y, pos.z, 0D, 0D, 0D);
                    if (particle != null) {
                        particle.scale(HINT_PARTICLE_SCALE);
                        particle.setLifetime(HINT_PARTICLE_LIFETIME);
                    }
                }
                e.emitted++;
            }
        }
        EFFECTS.removeIf(e -> clock - e.start >= LIFETIME);
    }

    @SubscribeEvent
    public static void logout(ClientPlayerNetworkEvent.LoggingOut event) { syncLevel(null); }
    private static void syncLevel(ClientLevel level) {
        if (level != currentLevel) { EFFECTS.clear(); clock = 0; currentLevel = level; }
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
                CONFIG.setProperty("show_black_flash_hints", "true");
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
        showHints = Boolean.parseBoolean(CONFIG.getProperty("show_black_flash_hints", "true"));
        try {
            float value = Float.parseFloat(CONFIG.getProperty("opacity", "0.85"));
            if (Float.isFinite(value)) opacity = clamp(value);
        } catch (NumberFormatException ignored) { }
    }
    private static int colorFor(ResourceLocation item) {
        int fallback = parseColor(CONFIG.getProperty("color.default"), DEFAULT_COLOR);
        return item == null ? fallback : parseColor(CONFIG.getProperty("color." + item.getNamespace() + "." + item.getPath()), fallback);
    }
    private static int parseColor(String value, int fallback) {
        if (value == null) return fallback;
        String hex = value.trim().replaceFirst("^#", "");
        return hex.matches("[0-9a-fA-F]{6}") ? Integer.parseInt(hex, 16) : fallback;
    }

    @SubscribeEvent
    public static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES || EFFECTS.isEmpty()
                || Minecraft.getInstance().level != currentLevel || opacity <= 0F) return;
        Vec3 camera = event.getCamera().getPosition();
        Matrix4f view = event.getPoseStack().last().pose();
        float delta = event.getPartialTick();
        RenderSystem.enableDepthTest(); RenderSystem.depthMask(false);
        RenderSystem.enableBlend(); RenderSystem.defaultBlendFunc(); RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorShader); RenderSystem.setShaderColor(1F, 1F, 1F, 1F);
        try {
            BUFFER.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
            for (Effect e : EFFECTS) {
                float life = clamp((clock - e.start + delta) / LIFETIME);
                switch (e.style) {
                    case PUNCH -> drawPunch(BUFFER, view, camera, e, life);
                    case PIERCE, BLUNT_THRUST -> drawThrust(BUFFER, view, camera, e, life);
                    default -> drawArc(BUFFER, view, camera, e, life);
                }
            }
            BufferUploader.drawWithShader(BUFFER.end());
        } finally {
            RenderSystem.depthMask(true); RenderSystem.enableCull(); RenderSystem.disableBlend();
            RenderSystem.defaultBlendFunc(); RenderSystem.setShaderColor(1F, 1F, 1F, 1F);
        }
    }

    private static float head(float life) { return Math.max(.22F, smooth(clamp(life / .48F))); }
    private static float tail(float life) { return .78F * smooth(clamp((life - .38F) / .62F)); }
    private static float arcFade(float life) { return opacity * (1F - smooth(clamp((life - .38F) / .62F))); }
    private static Vec3 arcPoint(Effect e, float progress, double inset) {
        float offset = (e.reverse ? 1F - progress : progress) - .5F;
        float yaw = e.yaw + offset * (e.vertical ? 9F : e.arc);
        float pitch = Math.max(-90F, Math.min(90F, e.pitch + offset * (e.vertical ? e.arc : 9F)));
        if (e.style == CombatTrailStyle.FLEXIBLE) pitch += 4F * (float)Math.sin(progress * Math.PI * 3D);
        return e.center.add(Vec3.directionFromRotation(pitch, yaw).scale(e.reach * (.94D - inset)));
    }
    private static void drawArc(BufferBuilder out, Matrix4f view, Vec3 camera, Effect e, float life) {
        float h = head(life), t = tail(life), fade = arcFade(life);
        for (int i = 0; i < SEGMENTS; i++) {
            float u = i / (float)SEGMENTS, v = (i+1F)/SEGMENTS;
            float a = t + (h-t)*u, b = t + (h-t)*v;
            float ta = taper(u), tb = taper(v);
            if (e.style == CombatTrailStyle.SHARP) {
                // Preserve the original sharp crescent and bright cutting lip.
                arcStrip(out, view, camera, e, a,b,ta,tb,.31D,.12D,.02F,.28F*fade,darken(e.color));
                arcStrip(out, view, camera, e, a,b,ta,tb,.12D,.04D,.28F*fade,.88F*fade,e.color);
                arcStrip(out, view, camera, e, a,b,ta,tb,.04D,0D,.88F*fade,.03F,brighten(e.color));
            } else {
                // Rounded pressure wake: bright CENTER, transparent inner AND outer edges.
                double width = e.style == CombatTrailStyle.FLEXIBLE ? .13D : .22D;
                float ra = roundEnd(u), rb = roundEnd(v);
                arcStrip(out, view, camera, e,a,b,ra,rb,width*2D,width,0F,.56F*fade,e.color);
                arcStrip(out, view, camera, e,a,b,ra,rb,width,0D,.56F*fade,0F,e.color);
                arcStrip(out, view, camera, e,a,b,ra,rb,width*2.65D,width*2.15D,0F,.19F*fade,e.color);
                arcStrip(out, view, camera, e,a,b,ra,rb,width*2.15D,width*1.85D,.19F*fade,0F,e.color);
            }
        }
    }
    private static void arcStrip(BufferBuilder out, Matrix4f view, Vec3 camera, Effect e,
                                 float a,float b,float ta,float tb,double inner,double outer,float ai,float ao,int color) {
        vertex(out,view,camera,arcPoint(e,a,inner*ta),color,ai*ta);
        vertex(out,view,camera,arcPoint(e,b,inner*tb),color,ai*tb);
        vertex(out,view,camera,arcPoint(e,b,outer*tb),color,ao*tb);
        vertex(out,view,camera,arcPoint(e,a,outer*ta),color,ao*ta);
    }
    private static Vec3 forward(Effect e) { return Vec3.directionFromRotation(e.pitch,e.yaw); }
    private static Vec3 right(Effect e) { return Vec3.directionFromRotation(0F,e.yaw+90F); }
    private static Vec3 up(Effect e) { return right(e).cross(forward(e)).normalize(); }
    private static Vec3 thrustBase(Effect e) { return e.center.add(right(e).scale(e.leftHand ? -.12D : .12D)); }
    private static double thrustFront(Effect e,float life) { return e.reach*(.55D+.43D*smooth(clamp(life/.35F))); }
    private static double thrustBack(Effect e,float life) { return e.reach*(.23D+.40D*life); }
    private static void drawThrust(BufferBuilder out,Matrix4f view,Vec3 camera,Effect e,float life) {
        float fade = opacity*(1F-smooth(life));
        boolean blunt = e.style == CombatTrailStyle.BLUNT_THRUST;
        double front = thrustFront(e,life), back = thrustBack(e,life);
        thrustStrip(out,view,camera,thrustBase(e),forward(e),right(e),back,front,blunt?.31D:.16D,e.color,fade*(blunt?.66F:1F),blunt);
        thrustStrip(out,view,camera,thrustBase(e),forward(e),up(e),back,front,blunt?.24D:.11D,brighten(e.color),fade*.7F,blunt);
    }
    private static void thrustStrip(BufferBuilder out,Matrix4f view,Vec3 camera,Vec3 base,Vec3 dir,Vec3 side,
                                    double back,double front,double width,int color,float alpha,boolean blunt) {
        for (int i=0;i<20;i++) {
            float a=i/20F,b=(i+1F)/20F;
            Vec3 pa=base.add(dir.scale(back+(front-back)*a)), pb=base.add(dir.scale(back+(front-back)*b));
            double wa=width*(blunt?roundEnd(a):taper(a)), wb=width*(blunt?roundEnd(b):taper(b));
            float aa=alpha*taper(a), ab=alpha*taper(b);
            for (int sign : new int[]{-1,1}) {
                vertex(out,view,camera,pa,color,aa); vertex(out,view,camera,pb,color,ab);
                vertex(out,view,camera,pb.add(side.scale(sign*wb)),color,0F);
                vertex(out,view,camera,pa.add(side.scale(sign*wa)),color,0F);
            }
        }
    }
    private static Vec3 punchPoint(Effect e,float u,float life,int strand,double radialOffset) {
        Vec3 f=forward(e), r=right(e), up=up(e);
        Vec3 base=e.center.add(r.scale(e.leftHand?-.28D:.28D)).add(0D,-.10D,0D);
        double distance=e.reach*(.16D+.22D*life+.55D*u);
        double angle=(e.leftHand?-1D:1D)*(u*Math.PI*2.15D + life*1.4D)+strand*Math.PI;
        double radius=(.16D+.19D*Math.sin(Math.PI*u)) + radialOffset;
        return base.add(f.scale(distance)).add(r.scale(Math.cos(angle)*radius)).add(up.scale(Math.sin(angle)*radius));
    }
    private static void drawPunch(BufferBuilder out,Matrix4f view,Vec3 camera,Effect e,float life) {
        float fade=opacity*(1F-smooth(life));
        float h=head(life), t=tail(life);
        for (int strand=0;strand<2;strand++) for(int i=0;i<SEGMENTS;i++) {
            float u=i/(float)SEGMENTS,v=(i+1F)/SEGMENTS;
            float a=t+(h-t)*u,b=t+(h-t)*v;
            double wa=.11D*taper(u), wb=.11D*taper(v);
            float aa=fade*taper(u)*(strand==0?.85F:.44F), ab=fade*taper(v)*(strand==0?.85F:.44F);
            Vec3 pa=punchPoint(e,a,life,strand,0D),pb=punchPoint(e,b,life,strand,0D);
            for (int sign:new int[]{-1,1}) {
                vertex(out,view,camera,pa,e.color,aa); vertex(out,view,camera,pb,e.color,ab);
                vertex(out,view,camera,punchPoint(e,b,life,strand,sign*wb),e.color,0F);
                vertex(out,view,camera,punchPoint(e,a,life,strand,sign*wa),e.color,0F);
            }
        }
    }
    private static Vec3 hintPoint(Effect e,float u,float life) {
        float visible=tail(life)+(head(life)-tail(life))*u;
        return switch(e.style) {
            case PUNCH -> punchPoint(e,visible,life,0,0D);
            case PIERCE,BLUNT_THRUST -> thrustBase(e).add(forward(e).scale(thrustBack(e,life)+(thrustFront(e,life)-thrustBack(e,life))*u));
            case SHARP -> arcPoint(e,visible,.06D*taper(u));
            case BLUNT,FLEXIBLE -> arcPoint(e,visible,(e.style==CombatTrailStyle.FLEXIBLE?.13D:.22D)*roundEnd(u));
        };
    }
    private static void vertex(BufferBuilder out,Matrix4f view,Vec3 camera,Vec3 pos,int color,float alpha) {
        Vec3 relative=pos.subtract(camera);
        out.vertex(view,(float)relative.x,(float)relative.y,(float)relative.z)
                .color((color>>16&255)/255F,(color>>8&255)/255F,(color&255)/255F,clamp(alpha)).endVertex();
    }
    private static float clamp(float n){return Math.max(0F,Math.min(1F,n));}
    private static float smooth(float n){return n*n*(3F-2F*n);}
    private static float taper(float u){return (float)Math.pow(Math.max(0D,Math.sin(Math.PI*u)),.65D);}
    private static float roundEnd(float u){return (float)Math.sqrt(Math.max(0D,1D-Math.pow(2D*u-1D,2D)));}
    private static int darken(int rgb){return ((int)((rgb>>16&255)*.60F)<<16)|((int)((rgb>>8&255)*.60F)<<8)|(int)((rgb&255)*.60F);}
    private static int brighten(int rgb){return (((rgb>>16&255)+255)/2<<16)|(((rgb>>8&255)+255)/2<<8)|(((rgb&255)+255)/2);}
}
