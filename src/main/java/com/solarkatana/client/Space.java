package com.solarkatana.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import com.solarkatana.Timeline;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import java.util.*;

import static com.solarkatana.client.Geo.*;

/** ฉากอวกาศ 3D: ฉายภาพเปอร์สเปกทีฟเอง จึงไม่ติดระยะมองเห็นของเกม */
final class Space {
    private static Vec3 cam;
    private static double cx, cy, focal;

    private record Poly(Vec3 a, Vec3 b, Vec3 c, Vec3 d, int rgb, double depth) {}

    private static Vec3 project(Vec3 p) {
        Vec3 r = p.subtract(cam);
        double z = Math.max(1, r.z);
        return new Vec3(cx + r.x / z * focal, cy - r.y / z * focal, 0);
    }

    private static void quad3(VertexConsumer vc, Matrix4f m, Vec3 a, Vec3 b, Vec3 c, Vec3 d, int rgb, float al) {
        if (a.z - cam.z < 1 || c.z - cam.z < 1) return;
        quad(vc, m, project(a), project(b), project(c), project(d), rgb, al);
    }

    private static Vec3 tilt(Vec3 p, Vec3 o, double angle) {
        Vec3 r = p.subtract(o);
        double cos = Math.cos(angle), sin = Math.sin(angle);
        return o.add(r.x, r.y * cos - r.z * sin, r.y * sin + r.z * cos);
    }

    private static int mix(int a, int b, double k) {
        k = Math.max(0, Math.min(1, k));
        int r = (int) ((a >> 16 & 255) * (1 - k) + (b >> 16 & 255) * k);
        int g = (int) ((a >> 8 & 255) * (1 - k) + (b >> 8 & 255) * k);
        return r << 16 | g << 8 | (int) ((a & 255) * (1 - k) + (b & 255) * k);
    }

    private static double noise(Vec3 n) {
        return Math.sin(n.x * 4.1 + Math.sin(n.y * 5.3)) + Math.sin(n.y * 3.7 + n.z * 4.9) + 0.6 * Math.sin(n.z * 9.1 + n.x * 7.7);
    }

    /** ลูกโลก/ดวงอาทิตย์; half: 0 = เต็มลูก, ±1 = ครึ่งลูก */
    private static void body(VertexConsumer vc, Matrix4f m, Vec3 c, double r, boolean earth, double burn, int half, Vec3 offset, float t) {
        List<Poly> list = new ArrayList<>();
        int la = 36, lo = 56;
        for (int i = 0; i < la; i++) {
            double t0 = -Math.PI / 2 + Math.PI * i / la, t1 = t0 + Math.PI / la;
            if (half != 0 && Math.signum((t0 + t1) / 2) != half) continue;
            for (int j = 0; j < lo; j++) {
                double p0 = Math.PI * 2 * j / lo, p1 = p0 + Math.PI * 2 / lo, spin = t * 0.004;
                Vec3 mid = sph(Vec3.ZERO, 1, (t0 + t1) / 2, (p0 + p1) / 2);
                Vec3 tex = sph(Vec3.ZERO, 1, (t0 + t1) / 2, (p0 + p1) / 2 + spin);
                int col;
                if (earth) {
                    col = noise(tex) > 0.5 ? 0x3f9b46 : 0x1d5fc4;
                    if (Math.abs(tex.y) > 0.9) col = 0xeef4ff;
                    // ไฟลามจากด้านที่หันเข้าหาดวงอาทิตย์
                    double front = burn * 2.6 - (1 - mid.dot(v(-0.8, 0.2, -0.56).normalize()));
                    if (front > 0) {
                        double crack = Math.abs(Math.sin(tex.x * 13 + Math.sin(tex.z * 11)) + Math.sin(tex.y * 15));
                        int charred = crack < 0.22 ? 0xff5a08 : mix(0x120b08, 0x2b1a12, noise(tex.scale(2)) * 0.5 + 0.5);
                        col = front < 0.25 ? mix(0xfff2a0, 0xff4a00, front * 4) : charred;
                    }
                } else {
                    col = mix(0xff6a00, 0xfff1a0, noise(tex.scale(2.2).add(t * 0.02, 0, 0)) * 0.35 + 0.5);
                }
                double light = earth ? 0.45 + 0.55 * Math.max(0, mid.dot(v(-0.5, 0.3, -0.8).normalize())) : 0.8 + 0.2 * Math.max(0, -mid.z);
                col = mix(0x000000, col, col == 0xff5a08 ? 1 : light);
                Vec3 o = c.add(offset);
                double tilt = half * 0.6 * Math.min(1, offset.length() / 20);
                Vec3 a = tilt(sph(o, r, t0, p0), o, tilt), b = tilt(sph(o, r, t0, p1), o, tilt), d = tilt(sph(o, r, t1, p1), o, tilt), e = tilt(sph(o, r, t1, p0), o, tilt);
                list.add(new Poly(a, b, d, e, col, a.add(d).scale(0.5).distanceToSqr(cam)));
            }
        }
        if (half != 0) { // หน้าตัดแกนร้อนของดวงอาทิตย์
            Vec3 o = c.add(offset);
            double tilt = half * 0.6 * Math.min(1, offset.length() / 20);
            for (int k = 0; k < 6; k++)
                for (int j = 0; j < 40; j++) {
                    double r0 = r * k / 6, r1 = r * (k + 1) / 6, p0 = Math.PI * j / 20, p1 = Math.PI * (j + 1) / 20;
                    Vec3 a = sph(o, r0, 0, p0), b = sph(o, r0, 0, p1), d = sph(o, r1, 0, p1), e = sph(o, r1, 0, p0);
                    a = tilt(a, o, tilt); b = tilt(b, o, tilt); d = tilt(d, o, tilt); e = tilt(e, o, tilt);
                    list.add(new Poly(a, b, d, e, mix(0xffffff, 0xff3000, k / 5.0), a.add(d).scale(0.5).distanceToSqr(cam)));
                }
        }
        list.sort(Comparator.comparingDouble((Poly q) -> q.depth).reversed());
        for (Poly q : list) quad3(vc, m, q.a, q.b, q.c, q.d, q.rgb, 1);
    }

    private static void halo(VertexConsumer g, Matrix4f m, Vec3 c, double r0, double r1, int rgb, float al) {
        for (int i = 0; i < 48; i++) {
            double p0 = Math.PI * i / 24, p1 = Math.PI * (i + 1) / 24;
            quad3(g, m, c.add(Math.cos(p0) * r0, Math.sin(p0) * r0, 0), c.add(Math.cos(p1) * r0, Math.sin(p1) * r0, 0),
                    c.add(Math.cos(p1) * r1, Math.sin(p1) * r1, 0), c.add(Math.cos(p0) * r1, Math.sin(p0) * r1, 0), rgb, al);
        }
    }

    static void draw(GuiGraphics gg, int w, int h, float t, long seed) {
        gg.fill(0, 0, w, h, 0xFF01010A);
        cx = w / 2.0; cy = h / 2.0; focal = h * 1.2;
        Vec3 sun = v(0, 0, 0), earth = v(420, -30, 60);
        double pan = Math.max(0, Math.min(1, (t - Timeline.SUN_EARTH) / 30.0));
        pan = pan * pan * (3 - 2 * pan);
        double zoomIn = Math.max(0, 1 - (t - Timeline.SUN_SPACE) / 20.0);
        double shake = t > Timeline.SUN_SLASH && t < Timeline.SUN_SLASH + 25 ? Math.sin(t * 7) * 4 : 0;
        cam = sun.add(0, 0, -330 + zoomIn * 200).lerp(earth.add(0, 0, -190), pan).add(shake, shake * 0.6, 0);

        Matrix4f m = gg.pose().last().pose();
        VertexConsumer g = gg.bufferSource().getBuffer(Types.FLAT_GLOW);
        Random r = new Random(seed);
        for (int i = 0; i < 700; i++) {
            Vec3 s = v(r.nextDouble() * 2400 - 1100, r.nextDouble() * 1600 - 800, 200 + r.nextDouble() * 900);
            double z = 0.6 + r.nextDouble() * 1.6;
            quad3(g, m, s.add(-z, 0, 0), s.add(0, z, 0), s.add(z, 0, 0), s.add(0, -z, 0), 0xcfe0ff, 0.9f);
        }

        float since = t - Timeline.SUN_SLASH;
        double split = since < 0 ? 0 : 6 + 22 * (1 - Math.exp(-since / 20.0));
        VertexConsumer solid = gg.bufferSource().getBuffer(Types.FLAT);
        if (since < 0) body(solid, m, sun, 70, false, 0, 0, Vec3.ZERO, t);
        else {
            body(solid, m, sun, 70, false, 0, -1, v(-split * 0.4, -split, 0), t);
            body(solid, m, sun, 70, false, 0, 1, v(split * 0.4, split, 0), t);
        }

        g = gg.bufferSource().getBuffer(Types.FLAT_GLOW);
        for (int i = 0; i < 5; i++) halo(g, m, sun, 70 + i * 5, 76 + i * 7, 0xff8c1a, 0.16f - i * 0.025f);
        if (since > -6 && since < 14) { // รอยฟัน
            double len = 260 * Math.min(1, (since + 6) / 6.0);
            Vec3 a = v(-160, -20, -75), b = a.add(v(320, 40, 0).normalize().scale(len));
            quad3(g, m, a, a.add(b).scale(0.5).add(0, 7, 0), b, a.add(b).scale(0.5).add(0, -7, 0), 0xffffff, 1);
            quad3(g, m, a, a.add(b).scale(0.5).add(0, 18, 0), b, a.add(b).scale(0.5).add(0, -18, 0), 0x55c8ff, 0.5f);
        }
        if (since > 4) {
            double grow = (since - 4) * 5;
            float al = (float) Math.max(0, 1 - grow / 450);
            halo(g, m, sun, grow, grow + 14, 0xffd070, al);
            halo(g, m, sun, grow * 0.7, grow * 0.7 + 30, 0xff3a10, al * 0.7f);
            for (int i = 0; i < 90; i++) {
                Vec3 d = v(r.nextGaussian(), r.nextGaussian() * 0.45, r.nextGaussian() * 0.5).normalize();
                double dist = 20 + (since - 4) * (1 + r.nextDouble() * 4);
                Vec3 a = sun.add(d.scale(dist)), b = sun.add(d.scale(dist + 18)), s = v(-d.y, d.x, 0).scale(1.6);
                quad3(g, m, a, a.add(b).scale(0.5).add(s), b, a.add(b).scale(0.5).subtract(s), i % 3 == 0 ? 0xffffff : 0xff7a18, 0.75f);
            }
        }

        double burn = Math.max(0, Math.min(1, (t - Timeline.SUN_HIT) / 55.0));
        if (pan > 0) {
            solid = gg.bufferSource().getBuffer(Types.FLAT);
            body(solid, m, earth, 55, true, burn, 0, Vec3.ZERO, t);
            g = gg.bufferSource().getBuffer(Types.FLAT_GLOW);
            int atmos = burn > 0.5 ? 0xff4a10 : 0x3a9bff;
            for (int i = 0; i < 4; i++) halo(g, m, earth, 55 + i * 2, 58 + i * 3, atmos, 0.3f - i * 0.06f);
            float wave = t - (Timeline.SUN_HIT - 20);
            if (wave > 0 && wave < 70) { // คลื่นเพลิงจากดวงอาทิตย์พุ่งชนโลก
                for (int i = 0; i < 70; i++) {
                    Vec3 start = earth.add(-260 - r.nextDouble() * 90, r.nextDouble() * 120 - 40, -50 - r.nextDouble() * 40);
                    Vec3 end = earth.add(-45, r.nextDouble() * 70 - 35, -35);
                    double k = Math.min(1, wave / (22 + r.nextDouble() * 30));
                    Vec3 a = start.lerp(end, k), b = start.lerp(end, Math.max(0, k - 0.18));
                    if (k < 1) quad3(g, m, a, a.add(b).scale(0.5).add(0, 3, 0), b, a.add(b).scale(0.5).add(0, -3, 0), 0xff8a20, 0.9f);
                }
            }
        }
        gg.flush();
        float flash = 0;
        if (since > 0 && since < 12) flash = 1 - since / 12;
        if (t > Timeline.SUN_END - 10) flash = (t - Timeline.SUN_END + 10) / 10f;
        if (t < Timeline.SUN_SPACE + 8) flash = 1 - (t - Timeline.SUN_SPACE) / 8f;
        if (flash > 0) gg.fill(0, 0, w, h, (int) (Math.min(1, flash) * 255) << 24 | 0xFFF4DC);
    }
}
