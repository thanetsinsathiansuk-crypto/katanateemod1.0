package com.solarkatana.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.solarkatana.Timeline;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import java.util.Random;

import static com.solarkatana.client.Geo.*;

/** ฉากในโลก: คลื่นดาบ เครื่องบิน ดาบ 100 เล่ม ตัวละคร และระเบิด */
final class Scenes {

    static void wave(MultiBufferSource buf, PoseStack pose, Vec3 origin, Vec3 f, float t) {
        VertexConsumer g = buf.getBuffer(Types.GLOW);
        Matrix4f m = pose.last().pose();
        Vec3 s = v(-f.z, 0, f.x);
        float fade = Math.min(1, (Timeline.WAVE_LIFE - t) / 8f);
        int[] colors = {0xfff6d0, 0xffa624, 0xff3d12, 0x7a1cff};
        for (int layer = 0; layer < 4; layer++) {
            double front = t * Timeline.WAVE_SPEED - layer * 1.3;
            for (int i = 0; i < 40; i++) {
                Vec3[] p = new Vec3[6];
                for (int k = 0; k < 2; k++) {
                    double u = -1 + (i + k) / 20.0, round = Math.sqrt(Math.max(0, 1 - u * u));
                    Vec3 base = origin.add(s.scale(u * Timeline.WAVE_HALF)).add(f.scale(front - 10 * u * u));
                    p[k * 3] = base.add(f.scale(-3 * round)).add(0, 0.1, 0);
                    p[k * 3 + 1] = base.add(0, Timeline.WAVE_HEIGHT / 2, 0);
                    p[k * 3 + 2] = base.add(f.scale(-3 * round)).add(0, 0.1 + Timeline.WAVE_HEIGHT * round, 0);
                }
                float a = fade * (0.75f - layer * 0.14f);
                quad(g, m, p[0], p[3], p[4], p[1], colors[layer], a);
                quad(g, m, p[1], p[4], p[5], p[2], colors[layer], a);
                if (layer == 0 && i % 3 == 0) streak(g, m, p[1], p[1].subtract(f.scale(6 + i % 5)), 0.15, 0xffd070, fade);
            }
        }
    }

    static Vec3 planePos(Vec3 center, Vec3 dir, float t) {
        return center.add(dir.scale(-200 + 400 * (t - 5) / 110.0)).add(0, 45, 0);
    }

    static void plane(MultiBufferSource buf, PoseStack pose, Vec3 pos, Vec3 f, float t) {
        VertexConsumer c = buf.getBuffer(Types.SOLID);
        Matrix4f m = pose.last().pose();
        Vec3 s = v(-f.z, 0, f.x), up = v(0, 1, 0);
        double[][] hull = {{62, 0.3}, {55, 4}, {44, 6.5}, {20, 7.5}, {-20, 7}, {-45, 4}, {-60, 1}};
        for (int i = 0; i < hull.length - 1; i++)
            beam(c, m, pos.add(f.scale(hull[i][0])), pos.add(f.scale(hull[i + 1][0])), hull[i][1], hull[i][1], hull[i + 1][1], hull[i + 1][1], 0x39404f);
        for (int side = -1; side <= 1; side += 2) {
            Vec3 sd = s.scale(side);
            Vec3 root = pos.add(f.scale(8)).add(sd.scale(5)), tip = pos.add(f.scale(-28)).add(sd.scale(66)).add(0, 4, 0);
            beam(c, m, root, tip, 14, 1.6, 4, 0.5, 0x4a5366);
            beam(c, m, tip, tip.add(f.scale(-4)).add(0, 9, 0), 2.5, 0.5, 1, 0.3, 0xb3122e);
            beam(c, m, pos.add(f.scale(-46)).add(sd.scale(3)), pos.add(f.scale(-60)).add(sd.scale(26)).add(0, 2, 0), 7, 0.8, 2.5, 0.3, 0x4a5366);
            beam(c, m, pos.add(f.scale(-44)).add(sd.scale(3)), pos.add(f.scale(-60)).add(sd.scale(10)).add(up.scale(22)), 0.6, 8, 0.4, 3, 0xb3122e);
            for (double off : new double[]{22, 40}) {
                Vec3 e = pos.add(sd.scale(off)).add(f.scale(6 - off * 0.55)).add(0, -3.5 + off * 0.05, 0);
                beam(c, m, e.add(f.scale(9)), e.add(f.scale(-9)), 3.2, 3.2, 2.2, 2.2, 0x20242e);
                beam(c, m, e.add(f.scale(9.2)), e.add(f.scale(8.6)), 2.4, 2.4, 2.4, 2.4, 0x0a0c10);
            }
            beam(c, m, pos.add(f.scale(40)).add(sd.scale(6.6)).add(0, 1, 0), pos.add(f.scale(-25)).add(sd.scale(7.2)).add(0, 1, 0), 0.25, 0.6, 0.25, 0.6, 0x7fe9ff);
        }
        beam(c, m, pos.add(f.scale(52)).add(0, 3.5, 0), pos.add(f.scale(42)).add(0, 6.6, 0), 2.6, 0.8, 4, 1, 0x7fe9ff);
        VertexConsumer g = buf.getBuffer(Types.GLOW);
        for (int side = -1; side <= 1; side += 2)
            for (double off : new double[]{22, 40}) {
                Vec3 e = pos.add(s.scale(side * off)).add(f.scale(-3 - off * 0.55)).add(0, -3.5 + off * 0.05, 0);
                double len = 24 + 5 * Math.sin(t * 2 + off);
                streak(g, m, e.add(f.scale(3)), e.add(f.scale(-len)), 2.4, 0x2f8cff, 0.7f);
                streak(g, m, e.add(f.scale(2)), e.add(f.scale(-len * 0.6)), 1.0, 0xffffff, 0.9f);
                streak(g, m, e, e.add(f.scale(-130)), 0.6, 0xbfd8ff, 0.25f);
            }
    }

    static void swords(MultiBufferSource buf, PoseStack pose, Vec3 center, Vec3 dir, long seed, float t) {
        for (int i = 0; i < 100; i++) {
            float drop = 30 + i * 0.5f;
            if (t < drop) continue;
            double k = Math.min(1, (t - drop) / 20.0), e = 1 - (1 - k) * (1 - k);
            Vec3 from = planePos(center, dir, drop), to = center.add(Timeline.node(seed, i));
            Vec3 p = from.lerp(to, e).add(0, k >= 1 ? Math.sin(t * 0.08 + i) * 0.15 : 0, 0);
            pose.pushPose();
            pose.translate(p.x, p.y, p.z);
            pose.mulPose(Axis.YP.rotationDegrees(i * 47));
            pose.mulPose(Axis.XP.rotationDegrees((float) (180 + (1 - k) * 720)));
            pose.scale(3, 3, 3);
            pose.translate(0, 0.4, 0); // ปลายด้ามอยู่ที่จุดเหยียบ
            Geo.katana(buf, pose, t + i);
            pose.popPose();
            if (k < 1) streak(buf.getBuffer(Types.GLOW), pose.last().pose(), p, p.lerp(from, 0.2), 0.3, 0xffa624, 0.6f);
        }
    }

    /** ตำแหน่งตัวละครระหว่าง cut screen */
    static Vec3 hero(Vec3 ground, Vec3 dir, long seed, float t) {
        Vec3 center = ground.add(0, Timeline.LIFT_HEIGHT, 0), stand = ground.subtract(dir.scale(3));
        if (t < Timeline.LIFT) return stand;
        if (t < Timeline.SLASH) {
            double k = (t - Timeline.LIFT) / (Timeline.SLASH - Timeline.LIFT);
            return stand.lerp(center.add(Timeline.node(seed, 0)), k * k * (3 - 2 * k));
        }
        if (t < Timeline.DIVE) {
            int i = 0;
            while (i < Timeline.HITS - 1 && t >= Timeline.hitStart(i + 1)) i++;
            float a = Timeline.hitStart(i), b = Timeline.hitStart(i + 1);
            double k = Math.min(1, (t - a) / ((b - a) * 0.85));
            Vec3 from = center.add(Timeline.node(seed, i)), to = center.add(Timeline.node(seed, i + 1));
            return k < 0.5 ? from.lerp(center, k * 2) : center.lerp(to, k * 2 - 1);
        }
        Vec3 high = center.add(0, 22, 0), land = ground.subtract(dir.scale(4));
        if (t < Timeline.DIVE + 14) {
            double k = (t - Timeline.DIVE) / 14.0;
            return center.add(Timeline.node(seed, Timeline.HITS)).lerp(high, 1 - (1 - k) * (1 - k));
        }
        double k = Math.min(1, (t - Timeline.DIVE - 14) / (Timeline.LAND - Timeline.DIVE - 14));
        return high.lerp(land, k * k);
    }

    static void character(AbstractClientPlayer p, MultiBufferSource buf, PoseStack pose, Vec3 ground, Vec3 dir, long seed, float t) {
        if (!(Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(p) instanceof PlayerRenderer r)) return;
        PlayerModel<AbstractClientPlayer> md = r.getModel();
        Vec3 pos = hero(ground, dir, seed, t), before = hero(ground, dir, seed, t - 0.4f);
        Vec3 move = pos.subtract(before);
        boolean dashing = move.lengthSqr() > 0.05;
        Vec3 face = dashing ? move : ground.subtract(pos);
        float yaw = (float) Math.toDegrees(Math.atan2(-face.x, face.z));
        float swing = (float) Math.sin(t * 2.4);

        md.young = false;
        md.setAllVisible(true);
        md.head.setRotation(dashing ? -0.6f : 0, 0, 0);
        md.body.setRotation(0, swing * 0.25f, 0);
        if (t >= Timeline.LAND) { // ท่าแลนดิ้ง
            md.rightArm.setRotation(-0.3f, 0, 1.3f);
            md.leftArm.setRotation(-0.9f, 0, -0.4f);
            md.rightLeg.setRotation(-1.3f, 0.3f, 0);
            md.leftLeg.setRotation(0.9f, -0.2f, 0);
            md.head.setRotation(0.4f, 0, 0);
        } else if (dashing) {
            md.rightArm.setRotation(-1.6f + swing * 1.4f, swing * 0.9f, 0.3f);
            md.leftArm.setRotation(1.0f, 0, -0.5f);
            md.rightLeg.setRotation(0.9f, 0, 0.05f);
            md.leftLeg.setRotation(-0.7f, 0, -0.05f);
        } else {
            md.rightArm.setRotation(-0.4f, -0.4f, 0.5f);
            md.leftArm.setRotation(-0.6f, 0.4f, -0.2f);
            md.rightLeg.setRotation(-0.35f, 0, 0.1f);
            md.leftLeg.setRotation(0.35f, 0, -0.1f);
        }
        ModelPart[][] layers = {{md.hat, md.head}, {md.jacket, md.body}, {md.rightSleeve, md.rightArm}, {md.leftSleeve, md.leftArm}, {md.rightPants, md.rightLeg}, {md.leftPants, md.leftLeg}};
        for (ModelPart[] l : layers) l[0].copyFrom(l[1]);

        pose.pushPose();
        pose.translate(pos.x, pos.y, pos.z);
        pose.mulPose(Axis.YP.rotationDegrees(180 - yaw));
        if (dashing && t < Timeline.LAND) {
            pose.translate(0, 0.9, 0);
            pose.mulPose(Axis.XP.rotationDegrees(-45));
            pose.translate(0, -0.9, 0);
        }
        pose.scale(-0.94f, -0.94f, 0.94f);
        pose.translate(0, -1.501, 0);
        md.renderToBuffer(pose, buf.getBuffer(RenderType.entityTranslucent(p.getSkinTextureLocation())), 0xF000F0, OverlayTexture.NO_OVERLAY, 1, 1, 1, 1);
        md.rightArm.translateAndRotate(pose);
        pose.translate(-1 / 16.0, 10 / 16.0, 0);
        pose.mulPose(Axis.XP.rotationDegrees(-90));
        pose.mulPose(Axis.YP.rotationDegrees(90));
        pose.scale(1.4f, 1.4f, 1.4f);
        Geo.katana(buf, pose, t);
        pose.popPose();

        VertexConsumer g = buf.getBuffer(Types.GLOW);
        Matrix4f m = pose.last().pose();
        for (int i = 0; i < 8; i++) { // หางแสงตามตัว
            Vec3 a = hero(ground, dir, seed, t - i * 0.35f).add(0, 1, 0), b = hero(ground, dir, seed, t - (i + 1) * 0.35f).add(0, 1, 0);
            if (a.distanceToSqr(b) > 0.01) streak(g, m, a, b, 0.7 - i * 0.07, 0x55c8ff, 0.7f - i * 0.08f);
        }
    }

    static void slashes(MultiBufferSource buf, PoseStack pose, Vec3 ground, long seed, float t) {
        VertexConsumer g = buf.getBuffer(Types.GLOW);
        Matrix4f m = pose.last().pose();
        Vec3 center = ground.add(0, Timeline.LIFT_HEIGHT + 1, 0);
        for (int i = 0; i < Timeline.HITS; i++) {
            float age = t - (Timeline.hitStart(i) + Timeline.hitStart(i + 1)) / 2;
            if (age < 0) break;
            Random r = new Random(seed + i);
            Vec3 d = v(r.nextGaussian(), r.nextGaussian(), r.nextGaussian()).normalize();
            double len = 6 + r.nextDouble() * 9;
            if (age < 9) {
                float a = 1 - age / 9;
                streak(g, m, center.subtract(d.scale(len)), center.add(d.scale(len)), 0.55 * a, i % 2 == 0 ? 0x66d9ff : 0xff3df0, a);
                streak(g, m, center.subtract(d.scale(len * 0.8)), center.add(d.scale(len * 0.8)), 0.14, 0xffffff, a);
                ring(g, m, center, age * 0.8, 0.4, 0.3, 0xffffff, a * 0.5f);
            } else if (t < Timeline.DIVE + 14) { // รอยฟันค้างกลางอากาศ
                streak(g, m, center.subtract(d.scale(len * 0.5)), center.add(d.scale(len * 0.5)), 0.04, 0x9fdcff, 0.45f);
            }
        }
    }

    static void explosion(MultiBufferSource buf, PoseStack pose, Vec3 c, float age, float life, double radius, long seed) {
        if (age < 0 || age > life) return;
        double k = 1 - Math.pow(1 - age / life, 3);
        float a = 1 - age / life;
        Matrix4f m = pose.last().pose();
        VertexConsumer solid = buf.getBuffer(Types.SOLID);
        Random r = new Random(seed);
        for (int i = 0; i < 160; i++) { // เศษหินปลิว
            double ang = r.nextDouble() * Math.PI * 2, sp = 0.3 + r.nextDouble() * 1.4, vy = 0.4 + r.nextDouble() * 1.8;
            Vec3 p = c.add(Math.cos(ang) * sp * age, vy * age - 0.03 * age * age, Math.sin(ang) * sp * age);
            double size = 0.3 + r.nextDouble() * 1.2;
            if (p.y > c.y - 2) beam(solid, m, p, p.add(size * Math.cos(age * 0.4 + i), size, size * Math.sin(age * 0.4 + i)), size / 2, size / 2, size / 2, size / 2, i % 4 == 0 ? 0xff6a00 : 0x2b211d);
        }
        VertexConsumer g = buf.getBuffer(Types.GLOW);
        sphere(g, m, c, radius * k * 0.25, 0xffffff, a, 0);
        sphere(g, m, c, radius * k * 0.5, 0xffb020, a * 0.6f, 0);
        sphere(g, m, c, radius * k * 0.75, 0xff4a10, a * 0.4f, 0);
        sphere(g, m, c, radius * k, 0x8a1cff, a * 0.25f, 0);
        for (int i = 0; i < 4; i++)
            ring(g, m, c.add(0, 0.5 + i * 9 * k, 0), radius * Math.min(1, k * (1.15 - i * 0.18)), 7, 4 - i * 0.5, i % 2 == 0 ? 0xffe39a : 0xff5a1f, a);
        streak(g, m, c.add(0, -10, 0), c.add(0, 40 + 180 * k, 0), 12 * a + 0.5, 0xffd27a, a);
        streak(g, m, c.add(0, -10, 0), c.add(0, 40 + 220 * k, 0), 4 * a + 0.2, 0xffffff, a);
        for (int i = 0; i < 40; i++) {
            Vec3 d = v(r.nextGaussian(), Math.abs(r.nextGaussian()), r.nextGaussian()).normalize();
            streak(g, m, c.add(d.scale(radius * k * 0.2)), c.add(d.scale(radius * k * (0.6 + r.nextDouble() * 0.5))), 1.2 * a, 0xffc060, a * 0.8f);
        }
    }
}
