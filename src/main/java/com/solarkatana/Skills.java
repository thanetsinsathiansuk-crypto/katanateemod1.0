package com.solarkatana;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import java.util.*;

@Mod.EventBusSubscriber(modid = SolarKatana.ID)
public final class Skills {
    private static final float DAMAGE = 1000f;
    private static final int SCORCH_RADIUS = 64; // ตั้ง 0 ถ้าไม่อยากให้พื้นโลกไหม้จริง
    private static final String FROZEN = "sk_frozen";

    private interface Task { boolean tick(); default void abort() {} }
    private static final List<Task> TASKS = new ArrayList<>();
    private static final Set<UUID> BUSY = new HashSet<>();
    private static final Set<UUID> HELD = new HashSet<>();

    static void use(ServerPlayer p, int type) {
        if (!p.isAlive() || p.isSpectator() || !p.getMainHandItem().is(SolarKatana.KATANA.get()) || BUSY.contains(p.getUUID())) return;
        if (type == Net.WAVE) wave(p);
        else if (type == Net.SUN) sun(p);
        else if (type == Net.CUT) cut(p);
    }

    private static void hurt(ServerPlayer p, LivingEntity e) {
        e.invulnerableTime = 0;
        e.hurt(p.damageSources().playerAttack(p), DAMAGE);
    }

    private static void area(ServerPlayer p, ServerLevel level, Vec3 c, double radius) {
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, new AABB(c, c).inflate(radius),
                e -> e != p && e.isAlive() && e.position().distanceTo(c) <= radius)) hurt(p, e);
    }

    private static void wave(ServerPlayer p) {
        ServerLevel level = p.serverLevel();
        Vec3 look = p.getLookAngle();
        Vec3 dir = new Vec3(look.x, 0, look.z);
        if (dir.lengthSqr() < 1e-4) dir = Vec3.directionFromRotation(0, p.getYRot());
        dir = dir.normalize();
        Vec3 origin = p.position(), f = dir, side = new Vec3(-f.z, 0, f.x);
        Net.fx(level, new Net.Fx(Net.WAVE, p.getId(), 0, origin, f, level.random.nextLong()));
        Set<Integer> hit = new HashSet<>();
        int[] t = {0};
        TASKS.add(() -> {
            double front = ++t[0] * Timeline.WAVE_SPEED;
            AABB box = new AABB(origin, origin).inflate(front + 30, 12, front + 30);
            for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, box, e -> e != p && e.isAlive())) {
                Vec3 d = e.position().subtract(origin);
                double s = d.dot(side), u = s / Timeline.WAVE_HALF;
                if (Math.abs(u) > 1 || d.y + e.getBbHeight() < -1 || d.y > Timeline.WAVE_HEIGHT) continue;
                double edge = front - 10 * u * u; // ขอบคลื่นโค้งเสี้ยวจันทร์
                if (d.dot(f) <= edge + 1.5 && d.dot(f) >= edge - 4 && hit.add(e.getId())) hurt(p, e);
            }
            return t[0] >= Timeline.WAVE_LIFE;
        });
    }

    private static Vec3 sunDir(ServerLevel level) {
        double a = level.getTimeOfDay(1f) * Math.PI * 2;
        return new Vec3(-Math.sin(a), Math.cos(a), 0);
    }

    private static void sun(ServerPlayer p) {
        ServerLevel level = p.serverLevel();
        Vec3 sun = sunDir(level);
        if (!level.dimensionType().hasSkyLight() || sun.y < -0.05 || p.getLookAngle().dot(sun) < Math.cos(Math.toRadians(15))) {
            p.displayClientMessage(Component.literal("§6เล็งไปที่ดวงอาทิตย์ก่อน (ใช้ได้ตอนกลางวันใน Overworld)"), true);
            return;
        }
        BUSY.add(p.getUUID());
        boolean wasInv = p.isInvulnerable();
        p.setInvulnerable(true);
        Vec3 start = p.position();
        Net.fx(level, new Net.Fx(Net.SUN, p.getId(), 0, start, sun, level.random.nextLong()));
        int[] t = {0};
        TASKS.add(new Task() {
            public boolean tick() {
                if (p.isRemoved() || !p.isAlive()) { abort(); return true; }
                p.setDeltaMovement(Vec3.ZERO);
                p.fallDistance = 0;
                if (++t[0] < Timeline.SUN_END) return false;
                area(p, level, start, 300);
                if (SCORCH_RADIUS > 0) TASKS_LATER.add(scorch(level, BlockPos.containing(start)));
                abort();
                return true;
            }
            public void abort() { p.setInvulnerable(wasInv); BUSY.remove(p.getUUID()); }
        });
    }

    private static final List<Task> TASKS_LATER = new ArrayList<>();

    private static Task scorch(ServerLevel level, BlockPos c) {
        List<BlockPos> columns = new ArrayList<>();
        int r = SCORCH_RADIUS;
        for (int x = -r; x <= r; x++)
            for (int z = -r; z <= r; z++)
                if (x * x + z * z <= r * r) columns.add(c.offset(x, 0, z));
        columns.sort(Comparator.comparingDouble(b -> b.distSqr(c)));
        Iterator<BlockPos> it = columns.iterator();
        return () -> {
            for (int n = 0; n < 250 && it.hasNext(); n++) {
                BlockPos col = it.next();
                if (!level.hasChunkAt(col)) continue;
                int top = level.getHeight(Heightmap.Types.WORLD_SURFACE, col.getX(), col.getZ());
                for (int y = top; y > top - 24 && y > level.getMinBuildHeight(); y--) {
                    BlockPos pos = new BlockPos(col.getX(), y, col.getZ());
                    BlockState s = level.getBlockState(pos);
                    if (s.isAir() || s.hasBlockEntity()) continue;
                    if (s.is(BlockTags.LEAVES) || s.is(BlockTags.FLOWERS) || s.is(Blocks.GRASS) || s.is(Blocks.TALL_GRASS) || s.is(Blocks.FERN) || s.is(Blocks.SNOW)) {
                        level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2 | 16);
                    } else if (s.is(BlockTags.LOGS)) {
                        level.setBlock(pos, Blocks.BASALT.defaultBlockState(), 2);
                    } else if (s.is(BlockTags.DIRT) || s.is(BlockTags.SAND)) {
                        int k = level.random.nextInt(20);
                        level.setBlock(pos, (k == 0 ? Blocks.MAGMA_BLOCK : k < 8 ? Blocks.BLACKSTONE : Blocks.COARSE_DIRT).defaultBlockState(), 2);
                        break;
                    } else break;
                }
            }
            return !it.hasNext();
        };
    }

    private static void cut(ServerPlayer p) {
        if (p.getCooldowns().isOnCooldown(SolarKatana.KATANA.get())) return;
        ServerLevel level = p.serverLevel();
        Vec3 eye = p.getEyePosition(), end = eye.add(p.getLookAngle().scale(64));
        EntityHitResult res = ProjectileUtil.getEntityHitResult(p, eye, end, new AABB(eye, end).inflate(2),
                e -> e instanceof LivingEntity && e.isAlive() && !e.isSpectator(), 64 * 64);
        if (res == null) {
            p.displayClientMessage(Component.literal("§bเล็งไปที่สิ่งมีชีวิตก่อน"), true);
            return;
        }
        LivingEntity target = (LivingEntity) res.getEntity();
        if (BUSY.contains(target.getUUID()) || target.getPersistentData().getBoolean(FROZEN)) return;

        BUSY.add(p.getUUID()); BUSY.add(target.getUUID()); HELD.add(target.getUUID());
        Vec3 ground = target.position();
        Vec3 flat = ground.subtract(p.position()).multiply(1, 0, 1);
        Vec3 dir = flat.lengthSqr() < 1e-4 ? new Vec3(0, 0, 1) : flat.normalize();
        boolean pInv = p.isInvulnerable(), tInv = target.isInvulnerable(), grav = target.isNoGravity();
        boolean ai = target instanceof Mob m && m.isNoAi();
        p.setInvulnerable(true);
        target.getPersistentData().putBoolean(FROZEN, true);
        target.getPersistentData().putBoolean("sk_ai", ai);
        target.getPersistentData().putBoolean("sk_grav", grav);
        target.getPersistentData().putBoolean("sk_inv", tInv);
        target.setInvulnerable(true);
        target.setNoGravity(true);
        if (target instanceof Mob m) m.setNoAi(true);
        Net.fx(level, new Net.Fx(Net.CUT, p.getId(), target.getId(), ground, dir, level.random.nextLong()));

        Vec3 land = ground.subtract(dir.scale(4));
        int[] t = {0};
        TASKS.add(new Task() {
            public boolean tick() {
                if (p.isRemoved() || !p.isAlive() || target.isRemoved() || !target.isAlive()) {
                    Net.fx(level, new Net.Fx(Net.STOP, p.getId(), 0, ground, dir, 0));
                    abort();
                    return true;
                }
                int now = ++t[0];
                double lift = now < Timeline.LIFT ? 0 : Math.min(1, (now - Timeline.LIFT) / (double) (Timeline.SLASH - Timeline.LIFT));
                if (now > Timeline.DIVE + 14) lift = Math.max(0, 1 - (now - Timeline.DIVE - 14) / 10.0);
                target.teleportTo(ground.x, ground.y + lift * Timeline.LIFT_HEIGHT, ground.z);
                target.setDeltaMovement(Vec3.ZERO);
                target.fallDistance = 0;
                p.setDeltaMovement(Vec3.ZERO);
                p.fallDistance = 0;
                if (now < Timeline.CUT_END) return false;
                abort();
                Vec3 spot = level.noCollision(p, p.getBoundingBox().move(land.subtract(p.position()))) ? land : p.position();
                p.teleportTo(spot.x, spot.y, spot.z);
                hurt(p, target);
                area(p, level, ground, Timeline.BLAST);
                p.getCooldowns().addCooldown(SolarKatana.KATANA.get(), 100);
                return true;
            }
            public void abort() {
                p.setInvulnerable(pInv);
                release(target);
                BUSY.remove(p.getUUID()); BUSY.remove(target.getUUID());
            }
        });
    }

    private static void release(Entity e) {
        var d = e.getPersistentData();
        if (!d.getBoolean(FROZEN)) return;
        e.setInvulnerable(d.getBoolean("sk_inv"));
        e.setNoGravity(d.getBoolean("sk_grav"));
        if (e instanceof Mob m) m.setNoAi(d.getBoolean("sk_ai"));
        d.remove(FROZEN);
        HELD.remove(e.getUUID());
    }

    @SubscribeEvent
    public static void tick(TickEvent.ServerTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        // ใช้สำเนา เพราะดาเมจอาจทำให้เกิด task ใหม่ระหว่างวนลูป
        for (Task task : new ArrayList<>(TASKS)) if (task.tick()) TASKS.remove(task);
        TASKS.addAll(TASKS_LATER);
        TASKS_LATER.clear();
    }

    /** กันม็อบค้างแข็งถ้าเกมปิดหรือเด้งกลาง cut screen */
    @SubscribeEvent
    public static void join(EntityJoinLevelEvent e) {
        if (!e.getLevel().isClientSide && !HELD.contains(e.getEntity().getUUID())) release(e.getEntity());
    }

    @SubscribeEvent
    public static void stop(ServerStoppingEvent e) {
        TASKS.forEach(Task::abort);
        TASKS.clear(); BUSY.clear(); HELD.clear();
    }
}
