package com.solarkatana.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.vertex.PoseStack;
import com.solarkatana.*;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.*;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.glfw.GLFW;
import java.util.*;

@Mod.EventBusSubscriber(modid = SolarKatana.ID, value = Dist.CLIENT)
public final class ClientFx {
    private static final class Effect {
        final Net.Fx fx;
        final long start = ticks;
        Effect(Net.Fx fx) { this.fx = fx; }
        float age(float partial) { return ticks - start + partial; }
        int life() {
            return fx.type() == Net.WAVE ? Timeline.WAVE_LIFE : fx.type() == Net.SUN ? Timeline.SUN_TOTAL : Timeline.CUT_END;
        }
    }

    private static final List<Effect> EFFECTS = new ArrayList<>();
    private static long ticks, lastWave;
    private static ArmorStand camera;
    private static CameraType savedView;

    public static void receive(Net.Fx fx) {
        if (fx.type() == Net.STOP) EFFECTS.removeIf(e -> e.fx.type() == Net.CUT && e.fx.caster() == fx.caster());
        else EFFECTS.add(new Effect(fx));
        while (EFFECTS.size() > 40) EFFECTS.remove(0);
    }

    /** ฉากคัตซีนที่ผู้เล่นคนนี้เป็นคนใช้ */
    private static Effect mine(float partial) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return null;
        for (Effect e : EFFECTS) {
            if (e.fx.caster() != mc.player.getId() || e.fx.type() == Net.WAVE) continue;
            if (e.age(partial) < (e.fx.type() == Net.SUN ? Timeline.SUN_END : Timeline.CUT_END)) return e;
        }
        return null;
    }

    @Mod.EventBusSubscriber(modid = SolarKatana.ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class Keys {
        static final KeyMapping SUN = key("sun", GLFW.GLFW_KEY_C), CUT = key("cut", GLFW.GLFW_KEY_V);

        private static KeyMapping key(String n, int code) {
            return new KeyMapping("key.solarkatana." + n, InputConstants.Type.KEYSYM, code, "key.categories.solarkatana");
        }

        @SubscribeEvent
        public static void register(RegisterKeyMappingsEvent e) { e.register(SUN); e.register(CUT); }
    }

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent e) {
        Minecraft mc = Minecraft.getInstance();
        if (e.phase != TickEvent.Phase.END) return;
        if (mc.level == null) { EFFECTS.clear(); restore(); return; }
        if (mc.isPaused()) return;
        ticks++;
        EFFECTS.removeIf(x -> x.age(0) > x.life());
        while (Keys.SUN.consumeClick()) Net.send(Net.SUN);
        while (Keys.CUT.consumeClick()) Net.send(Net.CUT);
        if (mine(0) == null) restore();
    }

    private static void restore() {
        if (camera == null) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) mc.setCameraEntity(mc.player);
        if (savedView != null) mc.options.setCameraType(savedView);
        camera = null;
    }

    @SubscribeEvent
    public static void frame(TickEvent.RenderTickEvent e) {
        Minecraft mc = Minecraft.getInstance();
        if (e.phase != TickEvent.Phase.START || mc.level == null || mc.player == null) return;
        Effect x = mine(e.renderTickTime);
        if (x == null) return;
        float t = x.age(e.renderTickTime);
        Vec3 pos, look;
        Vec3 o = x.fx.pos(), dir = x.fx.dir();
        if (x.fx.type() == Net.SUN) {
            double rise = Math.pow(Math.min(1, t / Timeline.SUN_SPACE), 3);
            Vec3 back = new Vec3(-dir.x, 0.1, -dir.z + 0.3).normalize();
            pos = o.add(back.scale(8 + rise * 40)).add(0, 3 + rise * 90, 0);
            look = pos.add(dir.scale(100));
        } else {
            Vec3 center = o.add(0, Timeline.LIFT_HEIGHT, 0);
            double base = Math.atan2(-dir.z, -dir.x);
            double angle = base + 0.5 + t * 0.035, radius, height;
            look = center;
            if (t < 30) {
                double k = t / 30.0;
                angle = base + k * 0.8;
                radius = 6 + 26 * k;
                height = -Timeline.LIFT_HEIGHT + 3 + 8 * k;
                look = o.add(0, 1, 0);
            } else if (t < Timeline.SLASH) {
                radius = 46; height = 4;
                look = center.add(0, 22 * Math.sin(Math.PI * (t - 30) / (Timeline.SLASH - 30)), 0);
            } else if (t < Timeline.DIVE) {
                radius = 33 + 7 * Math.sin(t * 0.07);
                height = 7 * Math.sin(t * 0.045);
            } else if (t < Timeline.LAND + 8) { // ซูมเข้าตอนฟันครั้งสุดท้าย
                look = Scenes.hero(o, dir, x.fx.seed(), t).add(0, 1, 0);
                angle = base + 1.3;
                radius = 8; height = look.y - center.y + 1.5;
            } else {
                double k = Math.min(1, (t - Timeline.LAND - 8) / 30.0);
                angle = base + 1.3 + (t - Timeline.LAND) * 0.008;
                radius = 8 + 100 * k;
                height = -Timeline.LIFT_HEIGHT + 3 + 50 * k;
                look = o.add(0, 10 * k, 0);
            }
            pos = center.add(Math.cos(angle) * radius, height, Math.sin(angle) * radius);
        }
        if (camera == null) {
            camera = new ArmorStand(mc.level, pos.x, pos.y, pos.z);
            savedView = mc.options.getCameraType();
            mc.options.setCameraType(CameraType.FIRST_PERSON);
        }
        Vec3 d = look.subtract(pos);
        float yaw = (float) Math.toDegrees(Math.atan2(-d.x, d.z));
        float pitch = (float) -Math.toDegrees(Math.atan2(d.y, Math.sqrt(d.x * d.x + d.z * d.z)));
        double y = pos.y - camera.getEyeHeight();
        camera.setPos(pos.x, y, pos.z);
        camera.xo = camera.xOld = pos.x;
        camera.yo = camera.yOld = y;
        camera.zo = camera.zOld = pos.z;
        camera.setYRot(yaw); camera.setXRot(pitch);
        camera.yRotO = camera.yHeadRot = camera.yHeadRotO = yaw;
        camera.xRotO = pitch;
        if (mc.getCameraEntity() != camera) mc.setCameraEntity(camera);
    }

    @SubscribeEvent
    public static void shake(ViewportEvent.ComputeCameraAngles e) {
        for (Effect x : EFFECTS) {
            float t = x.age((float) e.getPartialTick());
            float since = x.fx.type() == Net.CUT ? t - Timeline.LAND : x.fx.type() == Net.SUN ? t - Timeline.SUN_END : -1;
            if (since >= 0 && since < 45) {
                float a = (45 - since) / 45 * 3.5f;
                e.setRoll(e.getRoll() + a * (float) Math.sin(since * 3.1));
                e.setPitch(e.getPitch() + a * (float) Math.sin(since * 4.3));
            }
        }
    }

    @SubscribeEvent
    public static void world(RenderLevelStageEvent e) {
        Minecraft mc = Minecraft.getInstance();
        if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES || mc.level == null || EFFECTS.isEmpty()) return;
        PoseStack pose = e.getPoseStack();
        MultiBufferSource.BufferSource buf = mc.renderBuffers().bufferSource();
        Vec3 eye = e.getCamera().getPosition();
        pose.pushPose();
        pose.translate(-eye.x, -eye.y, -eye.z);
        for (Effect x : EFFECTS) {
            float t = x.age(e.getPartialTick());
            Vec3 o = x.fx.pos(), dir = x.fx.dir();
            long seed = x.fx.seed();
            if (x.fx.type() == Net.WAVE) {
                Scenes.wave(buf, pose, o, dir, t);
            } else if (x.fx.type() == Net.SUN) {
                if (t < Timeline.SUN_SPACE) { // คลื่นดาบพุ่งขึ้นไปหาดวงอาทิตย์
                    Vec3 a = o.add(0, 2, 0), tip = a.add(dir.scale(180 * Math.min(1, t / 20.0)));
                    var g = buf.getBuffer(Types.GLOW);
                    Geo.streak(g, pose.last().pose(), a, tip, 3, 0xff9a20, 0.8f);
                    Geo.streak(g, pose.last().pose(), a, tip, 0.8, 0xffffff, 1);
                    Geo.sphere(g, pose.last().pose(), a.add(dir.scale(170)), 8 + t * 0.5, 0xffd060, 0.6f, -Math.PI / 2);
                }
                Scenes.explosion(buf, pose, o, t - Timeline.SUN_END, Timeline.SUN_TOTAL - Timeline.SUN_END, 200, seed);
            } else {
                Vec3 center = o.add(0, Timeline.LIFT_HEIGHT, 0);
                if (t > 5 && t < 160) Scenes.plane(buf, pose, Scenes.planePos(center, dir, t), dir, t);
                if (t < Timeline.LAND) Scenes.swords(buf, pose, center, dir, seed, t);
                if (mc.level.getEntity(x.fx.caster()) instanceof AbstractClientPlayer p)
                    Scenes.character(p, buf, pose, o, dir, seed, t);
                if (t > Timeline.SLASH) Scenes.slashes(buf, pose, o, seed, t);
                Scenes.explosion(buf, pose, o, t - Timeline.LAND, Timeline.CUT_END - Timeline.LAND, Timeline.BLAST, seed);
            }
        }
        pose.popPose();
        buf.endBatch();
    }

    @SubscribeEvent
    public static void hud(RenderGuiEvent.Post e) {
        Effect x = mine(e.getPartialTick());
        if (x == null) return;
        GuiGraphics g = e.getGuiGraphics();
        int w = g.guiWidth(), h = g.guiHeight();
        float t = x.age(e.getPartialTick());
        if (x.fx.type() == Net.SUN) {
            if (t >= Timeline.SUN_SPACE) Space.draw(g, w, h, t, x.fx.seed());
        } else {
            if (t > Timeline.SLASH && t < Timeline.DIVE + 14) { // เปลี่ยนสีจอตอนสโลโมชั่น
                g.fill(0, 0, w, h, 0x48180A60);
                g.fillGradient(0, 0, w, h / 3, 0x9000A0FF, 0x0000A0FF);
                g.fillGradient(0, h * 2 / 3, w, h, 0x00FF00C8, 0x90FF00C8);
                int hits = 0;
                while (hits < Timeline.HITS && t >= (Timeline.hitStart(hits) + Timeline.hitStart(hits + 1)) / 2) hits++;
                g.drawString(Minecraft.getInstance().font, "SLOW MOTION  " + hits + " HITS", 12, h / 8 + 6, 0xFFEFFFFF);
            }
            float since = t - Timeline.LAND;
            if (since >= 0 && since < 10) g.fill(0, 0, w, h, (int) (230 * (1 - since / 10)) << 24 | 0xFFFFFF);
        }
        int bar = h / 9;
        if (x.fx.type() == Net.CUT) {
            g.fill(0, 0, w, bar, 0xFF000000);
            g.fill(0, h - bar, w, h, 0xFF000000);
        }
    }

    @SubscribeEvent
    public static void overlays(RenderGuiOverlayEvent.Pre e) { if (mine(0) != null) e.setCanceled(true); }

    @SubscribeEvent
    public static void hand(RenderHandEvent e) { if (mine(0) != null) e.setCanceled(true); }

    @SubscribeEvent
    public static void hideReal(RenderPlayerEvent.Pre e) {
        for (Effect x : EFFECTS)
            if (x.fx.type() == Net.CUT && x.fx.caster() == e.getEntity().getId()) e.setCanceled(true);
    }

    @SubscribeEvent
    public static void move(MovementInputUpdateEvent e) {
        if (mine(0) == null) return;
        var in = e.getInput();
        in.forwardImpulse = in.leftImpulse = 0;
        in.up = in.down = in.left = in.right = in.jumping = in.shiftKeyDown = false;
    }

    @SubscribeEvent
    public static void click(InputEvent.InteractionKeyMappingTriggered e) {
        Minecraft mc = Minecraft.getInstance();
        if (mine(0) != null) { e.setSwingHand(false); e.setCanceled(true); return; }
        if (mc.player != null && e.isAttack() && mc.player.getMainHandItem().is(SolarKatana.KATANA.get())) {
            if (ticks - lastWave >= 3) { // กันการยิงรัวทุก tick ตอนกดค้างใส่บล็อก
                lastWave = ticks;
                Net.send(Net.WAVE);
                e.setSwingHand(true);
            } else e.setSwingHand(false);
            e.setCanceled(true);
        }
    }
}
