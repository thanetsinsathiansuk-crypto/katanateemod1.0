package com.solarkatana.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/** รูปทรง 3D ทั้งหมดสร้างจากโค้ด ไม่ใช้ภาพ 2D */
public final class Geo {
    private static final Vec3 LIGHT = new Vec3(0.4, 0.85, 0.3).normalize();

    public static Vec3 v(double x, double y, double z) { return new Vec3(x, y, z); }

    public static void quad(VertexConsumer c, Matrix4f m, Vec3 a, Vec3 b, Vec3 d, Vec3 e, int rgb, float alpha) {
        int al = (int) (Math.max(0, Math.min(1, alpha)) * 255);
        for (Vec3 p : new Vec3[]{a, b, d, e})
            c.vertex(m, (float) p.x, (float) p.y, (float) p.z).color(rgb >> 16 & 255, rgb >> 8 & 255, rgb & 255, al).endVertex();
    }

    private static int shade(int rgb, Vec3 a, Vec3 b, Vec3 c) {
        Vec3 n = b.subtract(a).cross(c.subtract(a)).normalize();
        double k = 0.45 + 0.55 * Math.abs(n.dot(LIGHT));
        return (int) ((rgb >> 16 & 255) * k) << 16 | (int) ((rgb >> 8 & 255) * k) << 8 | (int) ((rgb & 255) * k);
    }

    public static void face(VertexConsumer c, Matrix4f m, Vec3 a, Vec3 b, Vec3 d, Vec3 e, int rgb) {
        quad(c, m, a, b, d, e, shade(rgb, a, b, e.equals(a) ? d : e), 1);
    }

    /** กล่องที่ปลายสองด้านขนาดต่างกันได้ */
    public static void beam(VertexConsumer c, Matrix4f m, Vec3 a, Vec3 b, double wa, double ha, double wb, double hb, int rgb) {
        Vec3 f = b.subtract(a).normalize();
        Vec3 s = f.cross(Math.abs(f.y) > 0.9 ? v(0, 0, 1) : v(0, 1, 0)).normalize();
        Vec3 u = s.cross(f);
        Vec3[] p = {a.add(s.scale(wa)).add(u.scale(ha)), a.add(s.scale(-wa)).add(u.scale(ha)), a.add(s.scale(-wa)).add(u.scale(-ha)), a.add(s.scale(wa)).add(u.scale(-ha))};
        Vec3[] q = {b.add(s.scale(wb)).add(u.scale(hb)), b.add(s.scale(-wb)).add(u.scale(hb)), b.add(s.scale(-wb)).add(u.scale(-hb)), b.add(s.scale(wb)).add(u.scale(-hb))};
        for (int i = 0; i < 4; i++) face(c, m, p[i], p[(i + 1) % 4], q[(i + 1) % 4], q[i], rgb);
        face(c, m, p[0], p[1], p[2], p[3], rgb);
        face(c, m, q[0], q[1], q[2], q[3], rgb);
    }

    public static Vec3 sph(Vec3 c, double r, double lat, double lon) {
        return c.add(Math.cos(lat) * Math.cos(lon) * r, Math.sin(lat) * r, Math.cos(lat) * Math.sin(lon) * r);
    }

    public static void sphere(VertexConsumer vc, Matrix4f m, Vec3 c, double r, int rgb, float a, double maxLatFrom) {
        int la = 12, lo = 24;
        for (int i = 0; i < la; i++) {
            double t0 = maxLatFrom + (Math.PI / 2 - maxLatFrom) * i / la, t1 = maxLatFrom + (Math.PI / 2 - maxLatFrom) * (i + 1) / la;
            for (int j = 0; j < lo; j++) {
                double p0 = Math.PI * 2 * j / lo, p1 = Math.PI * 2 * (j + 1) / lo;
                quad(vc, m, sph(c, r, t0, p0), sph(c, r, t0, p1), sph(c, r, t1, p1), sph(c, r, t1, p0), rgb, a);
            }
        }
    }

    /** วงแหวนทรงท่อ (คลื่นกระแทก) */
    public static void ring(VertexConsumer vc, Matrix4f m, Vec3 c, double r, double w, double h, int rgb, float a) {
        for (int j = 0; j < 48; j++) {
            double p0 = Math.PI * j / 24, p1 = Math.PI * (j + 1) / 24;
            Vec3 d0 = v(Math.cos(p0), 0, Math.sin(p0)), d1 = v(Math.cos(p1), 0, Math.sin(p1));
            Vec3 in0 = c.add(d0.scale(Math.max(0, r - w))), in1 = c.add(d1.scale(Math.max(0, r - w)));
            Vec3 out0 = c.add(d0.scale(r)), out1 = c.add(d1.scale(r));
            Vec3 top0 = c.add(d0.scale(r - w / 2)).add(0, h, 0), top1 = c.add(d1.scale(r - w / 2)).add(0, h, 0);
            quad(vc, m, in0, in1, top1, top0, rgb, a);
            quad(vc, m, out0, out1, top1, top0, rgb, a);
        }
    }

    /** เส้นแสงแหลมหัวท้าย (รอยฟัน) */
    public static void streak(VertexConsumer vc, Matrix4f m, Vec3 a, Vec3 b, double w, int rgb, float al) {
        Vec3 mid = a.add(b).scale(0.5), f = b.subtract(a).normalize();
        Vec3 s = f.cross(Math.abs(f.y) > 0.9 ? v(1, 0, 0) : v(0, 1, 0)).normalize().scale(w);
        Vec3 u = f.cross(s).normalize().scale(w);
        quad(vc, m, a, mid.add(s), b, mid.subtract(s), rgb, al);
        quad(vc, m, a, mid.add(u), b, mid.subtract(u), rgb, al);
    }

    /** คาตานะ: ด้ามอยู่ที่จุดกำเนิด ใบดาบชี้ +Y */
    public static void katana(MultiBufferSource buf, PoseStack pose, float pulse) {
        Matrix4f m = pose.last().pose();
        VertexConsumer c = buf.getBuffer(Types.SOLID);
        beam(c, m, v(0, -0.34, 0), v(0, 0, 0), 0.032, 0.024, 0.032, 0.024, 0x16101c);
        for (int i = 0; i < 6; i++) { // ด้ายพันด้าม
            double y = -0.31 + i * 0.052;
            beam(c, m, v(-0.034, y, 0), v(0.034, y + 0.035, 0), 0.028, 0.008, 0.028, 0.008, 0xb3122e);
        }
        beam(c, m, v(0, -0.40, 0), v(0, -0.34, 0), 0.02, 0.018, 0.045, 0.035, 0xffc43d);
        for (int i = 0; i < 8; i++) { // โกร่งดาบรูปดวงอาทิตย์
            double a = i * Math.PI / 4;
            Vec3 out = v(Math.cos(a) * 0.14, 0.012, Math.sin(a) * 0.10);
            beam(c, m, v(0, 0.012, 0), out, 0.03, 0.016, 0.004, 0.006, i % 2 == 0 ? 0xffc43d : 0xff7a18);
        }
        beam(c, m, v(0, 0.02, 0), v(0, 0.09, 0), 0.04, 0.022, 0.036, 0.018, 0xffd86b);
        Vec3 last = v(0, 0.09, 0);
        double lastW = 0.048;
        for (int i = 1; i <= 14; i++) { // ใบดาบโค้ง
            double k = i / 14.0;
            Vec3 next = v(0.17 * k * k, 0.09 + 1.25 * k, 0);
            double w = i < 12 ? 0.048 - 0.012 * k : 0.036 * (14 - i) / 3.0 + 0.002;
            beam(c, m, last, next, lastW, 0.012, w, 0.010, 0xdfe8f5);
            beam(c, m, last.add(-lastW * 0.55, 0, 0), next.add(-w * 0.55, 0, 0), 0.006, 0.015, 0.006, 0.013, 0x8fa2bd);
            last = next;
            lastW = w;
        }
        VertexConsumer g = buf.getBuffer(Types.GLOW);
        for (int i = 0; i < 14; i++) { // คมดาบเรืองแสง + เปลวพลังงาน
            double k0 = i / 14.0, k1 = (i + 1) / 14.0;
            Vec3 a = v(0.17 * k0 * k0 + 0.048 - 0.02 * k0, 0.09 + 1.25 * k0, 0), b = v(0.17 * k1 * k1 + 0.048 - 0.02 * k1, 0.09 + 1.25 * k1, 0);
            double f = 0.02 + 0.025 * Math.abs(Math.sin(pulse * 0.3 + i));
            streak(g, m, a, b.add(0, 0.03, 0), f, 0xff8c1a, 0.55f);
            streak(g, m, a, b.add(0, 0.03, 0), 0.008, 0xfff2b0, 0.9f);
        }
        sphere(g, m, v(0, 0.012, 0.028), 0.022, 0x66e0ff, 0.9f, -Math.PI / 2);
    }
}
