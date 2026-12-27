package com.solarkatana;

import net.minecraft.world.phys.Vec3;
import java.util.Random;

/** เวลาและตำแหน่งที่เซิร์ฟเวอร์กับไคลเอนต์ใช้ร่วมกัน (หน่วย: tick) */
public final class Timeline {
    public static final int WAVE_LIFE = 30;
    public static final double WAVE_SPEED = 2.5, WAVE_HALF = 25, WAVE_HEIGHT = 8;

    public static final int SUN_SPACE = 30, SUN_SLASH = 55, SUN_EARTH = 110, SUN_HIT = 145, SUN_END = 220, SUN_TOTAL = 300;

    public static final int LIFT = 70, SLASH = 90, SLOW_HITS = 8, HITS = 100, DIVE = 286, LAND = 310, CUT_END = 390;
    public static final double LIFT_HEIGHT = 20, BLAST = 150;

    /** เวลาเริ่มของการฟันครั้งที่ i */
    public static float hitStart(int i) {
        return i <= SLOW_HITS ? SLASH + i * 6f : SLASH + SLOW_HITS * 6f + (i - SLOW_HITS) * 1.6f;
    }

    /** จุดเหยียบ/จุดลอยของดาบเล่มที่ i (สัมพัทธ์กับจุดศูนย์กลาง) */
    public static Vec3 node(long seed, int i) {
        Random r = new Random(seed * 31 + i * 7919L);
        r.nextDouble();
        double a = Math.toRadians(i * 163.0 + r.nextDouble() * 20);
        double rad = 8 + r.nextDouble() * 12;
        return new Vec3(Math.cos(a) * rad, -8 + r.nextDouble() * 16, Math.sin(a) * rad);
    }
}
