package faygolover.rpmedicine.server;

import faygolover.rpcore.api.hitbox.BodySkeleton;
import faygolover.rpcore.api.hitbox.BoxHit;
import faygolover.rpcore.api.hitbox.Obb;
import faygolover.rpcore.api.hitbox.RpHitboxes;
import faygolover.rpcore.api.hitbox.SkeletonBox;
import faygolover.rpmedicine.config.ServerConfig;
import faygolover.rpmedicine.core.BodyPart;
import faygolover.rpmedicine.core.HitLocator;
import faygolover.rpmedicine.core.Injuries;
import faygolover.rpmedicine.core.MedicalState;
import faygolover.rpmedicine.data.ArmorRules;
import faygolover.rpmedicine.entity.BodyStubEntity;
import faygolover.rpmedicine.integration.CoreBody;
import faygolover.rpmedicine.integration.Integrations;
import faygolover.rpmedicine.integration.tacz.TaczHitBridge;
import faygolover.rpmedicine.integration.zc.ZcCompat;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Random;
import java.util.Set;

/**
 * Точка удара → часть тела и геометрия коробки (п. 2.2 ТЗ, docs/20_hit_design.md §2–3, §10).
 * При включённом {@code hitbox_skeleton_enabled} пересекает луч удара с 11-боксовым скелетом RP Core
 * (с учётом истории поз под пинг); для рукопашных мобов строит удар на высоте плеч/роста моба, а не в глаза.
 */
public final class HitResolver {
    private HitResolver() {}

    public record ResolvedHit(BodyPart part, @Nullable BoxHit boxHit) {}

    public static boolean useSkeleton(LivingEntity target) {
        return (!ServerConfig.SPEC.isLoaded() || ServerConfig.HITBOX_SKELETON_ENABLED.get())
                && RpHitboxes.handles(target);
    }

    public static double marginBlocks() {
        double px = ServerConfig.SPEC.isLoaded() ? ServerConfig.HITBOX_MARGIN_PIXELS.get() : 1.0;
        return px * Obb.PIXEL;
    }

    /** Точное определение части тела и грани/угла по источнику урона (снаряд, ближний бой игрока или моба). */
    public static ResolvedHit resolve(LivingEntity target, DamageSource src, RandomSource rnd) {
        if (useSkeleton(target)) {
            ResolvedHit skHit = resolveWithSkeleton(target, src);
            if (skHit != null) return skHit;
        }
        return new ResolvedHit(locateFallback(target, src, rnd), null);
    }

    /** Определение части тела и угла встречи для пули (на Шаге А, когда миксин выключен, или по кэшу миксина). */
    public static ResolvedHit resolveBullet(LivingEntity target, Entity bullet, @Nullable Entity shooter, boolean taczHeadshot) {
        BoxHit cached = Integrations.tacz() ? TaczHitBridge.cached(bullet.getId(), target.getId()) : null;
        if (cached != null) {
            BodyPart bp = BodyPart.byId(cached.zoneId()).orElse(BodyPart.CHEST);
            return new ResolvedHit(bp, cached);
        }
        if (useSkeleton(target)) {
            Vec3 start = bullet.position();
            Vec3 motion = bullet.getDeltaMovement();
            Vec3 from = start.subtract(motion);
            Vec3 to = extendRayEnd(start, motion);
            Traced t = traceAsSeen(target, shooter, from, to, marginBlocks());
            if (t.hit() != null) {
                BodyPart bp = BodyPart.byId(t.hit().zoneId()).orElse(BodyPart.CHEST);
                return new ResolvedHit(bp, t.hit());
            }
            SkeletonBox closest = t.skeleton().closestBox(start);
            BodyPart bp = BodyPart.byId(closest.primaryZone).orElse(taczHeadshot ? BodyPart.HEAD : BodyPart.CHEST);
            return new ResolvedHit(bp, null);
        }
        if (taczHeadshot) return new ResolvedHit(BodyPart.HEAD, null);
        Vec3 start = bullet.position();
        Vec3 motion = bullet.getDeltaMovement();
        Vec3 hit = axisPoint(target, target.getBoundingBox().inflate(0.15), start.subtract(motion), start.add(motion.scale(2)));
        return new ResolvedHit(locate(target, hit != null ? hit : target.getBoundingBox().getCenter()), null);
    }

    /** Находит первое попадание вдоль луча, пропуская отнятые без протеза кисти и стопы. */
    @Nullable
    public static BoxHit firstPresentHit(LivingEntity target, BodySkeleton sk, Vec3 from, Vec3 to, double marginBlocks) {
        List<BoxHit> all = sk.traceAll(from, to, marginBlocks);
        if (all.isEmpty()) return null;
        MedicalState m = Medical.state(target);
        for (BoxHit h : all) {
            if (m != null) {
                BodyPart bp = BodyPart.byId(h.zoneId()).orElse(null);
                if (bp != null && !CoreBody.partPresentOrProsthetic(m, bp)) continue;
            }
            return h;
        }
        return null;
    }

    /**
     * Насколько клиент показывает чужого игрока позже сервера сверх пинга, мс: положение рассылается раз в 2 тика,
     * и клиент плавно доводит модель ещё 3 тика.
     */
    private static final long[] VIEW_DELAYS_MS = {150L, 100L, 200L};

    /** Попадание по скелету цели; {@code hit} — null, если мимо, {@code skeleton} — поза, которую видел стрелок. */
    public record Traced(BodySkeleton skeleton, @Nullable BoxHit hit) {}

    /**
     * Луч по цели в тот момент, который видел стрелок. Точная задержка показа плавает в пределах тика, поэтому после
     * самой вероятной проверяются соседние. Мобы стреляют на сервере и видят цель без задержки.
     */
    public static Traced traceAsSeen(LivingEntity target, @Nullable Entity shooter, Vec3 from, Vec3 to, double marginBlocks) {
        if (!(shooter instanceof ServerPlayer sp)) {
            BodySkeleton sk = RpHitboxes.current(target);
            return new Traced(sk, firstPresentHit(target, sk, from, to, marginBlocks));
        }
        long ping = Math.max(0, Math.min(900, sp.latency));
        BodySkeleton seen = null;
        for (long delay : VIEW_DELAYS_MS) {
            BodySkeleton sk = RpHitboxes.rewound(target, ping + delay);
            BoxHit hit = firstPresentHit(target, sk, from, to, marginBlocks);
            if (hit != null) return new Traced(sk, hit);
            if (seen == null) seen = sk;
        }
        return new Traced(seen, null);
    }

    private static Vec3 extendRayEnd(Vec3 start, Vec3 motion) {
        double len = motion.length();
        if (len < 1e-5) return start;
        return start.add(motion.scale(Math.max(2.0, 3.5 / len)));
    }

    @Nullable
    private static ResolvedHit resolveWithSkeleton(LivingEntity target, DamageSource src) {
        Entity direct = src.getDirectEntity();
        Entity attacker = src.getEntity();
        double margin = marginBlocks();

        // 1. Снаряд (стрела, болт, осколок)
        if (direct != null && direct != attacker) {
            Vec3 start = direct.position();
            Vec3 motion = direct.getDeltaMovement();
            BodySkeleton sk = RpHitboxes.closestToPoint(target, start, 300L);
            BoxHit hit = firstPresentHit(target, sk, start.subtract(motion), extendRayEnd(start, motion), margin);
            if (hit != null) {
                return new ResolvedHit(BodyPart.byId(hit.zoneId()).orElse(BodyPart.CHEST), hit);
            }
            SkeletonBox cb = sk.closestBox(start);
            return new ResolvedHit(BodyPart.byId(cb.primaryZone).orElse(BodyPart.CHEST), null);
        }

        // 2. Рукопашный моб: удар на высоте его плеч/лап с небольшим боковым разбросом, а не всегда в глаза игрока.
        if (attacker instanceof Mob mob) {
            BodySkeleton sk = RpHitboxes.current(target);
            double strikeY = mob.getY() + mob.getBbHeight() * (0.55 + mob.getRandom().nextDouble() * 0.30);
            AABB bounds = sk.bounds(margin);
            strikeY = clamp(strikeY, bounds.minY + 0.08, bounds.maxY - 0.05);
            Vec3 from = new Vec3(mob.getX(), strikeY, mob.getZ());
            double sideJitter = (mob.getRandom().nextDouble() - 0.5) * 0.36;
            double dx = target.getX() - mob.getX(), dz = target.getZ() - mob.getZ();
            double len = Math.max(1e-4, Math.sqrt(dx * dx + dz * dz));
            double px = -dz / len * sideJitter, pz = dx / len * sideJitter;
            Vec3 aim = new Vec3(target.getX() + px, strikeY, target.getZ() + pz);
            Vec3 dir = aim.subtract(from);
            Vec3 to = from.add(dir.scale(2.5));
            BoxHit hit = firstPresentHit(target, sk, from, to, margin + 0.06);
            if (hit != null) {
                return new ResolvedHit(BodyPart.byId(hit.zoneId()).orElse(BodyPart.CHEST), hit);
            }
            SkeletonBox cb = sk.closestBox(aim);
            return new ResolvedHit(BodyPart.byId(cb.primaryZone).orElse(BodyPart.CHEST), null);
        }

        // 3. Ближний бой игрока: луч взгляда по цели там, где он её видел.
        if (attacker instanceof LivingEntity le) {
            Vec3 eye = le.getEyePosition();
            Vec3 to = eye.add(le.getLookAngle().scale(8.0));
            Traced t = traceAsSeen(target, le, eye, to, margin);
            if (t.hit() != null) {
                return new ResolvedHit(BodyPart.byId(t.hit().zoneId()).orElse(BodyPart.CHEST), t.hit());
            }
            SkeletonBox cb = t.skeleton().closestBox(eye);
            return new ResolvedHit(BodyPart.byId(cb.primaryZone).orElse(BodyPart.CHEST), null);
        }

        Vec3 pos = src.getSourcePosition();
        if (pos != null) {
            BodySkeleton sk = RpHitboxes.current(target);
            SkeletonBox cb = sk.closestBox(pos);
            return new ResolvedHit(BodyPart.byId(cb.primaryZone).orElse(BodyPart.CHEST), null);
        }
        return null;
    }

    /** Точка удара по источнику урона или null, если её не определить. */
    @Nullable
    public static Vec3 hitPoint(LivingEntity target, DamageSource src) {
        AABB box = target.getBoundingBox().inflate(0.15);
        Entity direct = src.getDirectEntity();
        Entity attacker = src.getEntity();
        if (direct != null && direct != attacker) {
            Vec3 start = direct.position();
            Vec3 motion = direct.getDeltaMovement();
            Vec3 hit = axisPoint(target, box, start.subtract(motion), start.add(motion.scale(2)));
            if (hit != null) return hit;
            if (box.contains(start)) return start;
            return closest(box, start);
        }
        if (attacker instanceof LivingEntity le) {
            Vec3 eye = le.getEyePosition();
            Vec3 hit = axisPoint(target, box, eye, eye.add(le.getLookAngle().scale(8)));
            if (hit != null) return hit;
            return closest(box, eye);
        }
        Vec3 pos = src.getSourcePosition();
        if (pos != null) return closest(box, pos);
        return null;
    }

    @Nullable
    public static Vec3 axisPoint(LivingEntity target, AABB box, Vec3 from, Vec3 to) {
        Vec3 in = clip(box, from, to);
        if (in == null) return null;
        Vec3 out = clip(box, to, from);
        if (out == null) out = in;
        Vec3 d = out.subtract(in);
        double hx = d.x, hz = d.z;
        double len2 = hx * hx + hz * hz;
        double t = 0.5;
        if (len2 > 1e-6) {
            double cx = target.getX() - in.x, cz = target.getZ() - in.z;
            t = clamp((cx * hx + cz * hz) / len2, 0, 1);
        }
        return in.add(d.scale(t));
    }

    @Nullable
    private static Vec3 clip(AABB box, Vec3 from, Vec3 to) {
        Optional<Vec3> r = box.clip(from, to);
        return r.orElse(null);
    }

    private static Vec3 closest(AABB box, Vec3 p) {
        return new Vec3(clamp(p.x, box.minX, box.maxX), clamp(p.y, box.minY, box.maxY), clamp(p.z, box.minZ, box.maxZ));
    }

    private static double clamp(double v, double lo, double hi) {
        return v < lo ? lo : Math.min(v, hi);
    }

    public static boolean isHorizontal(LivingEntity e) {
        if (e instanceof BodyStubEntity) return true;
        Pose p = e.getPose();
        return p == Pose.SWIMMING || p == Pose.SLEEPING || p == Pose.FALL_FLYING || p == Pose.DYING;
    }

    /** Часть тела по мировой точке удара (через 11 коробок скелета, либо запасной HitLocator). */
    public static BodyPart locate(LivingEntity target, Vec3 point) {
        if (useSkeleton(target)) {
            BodySkeleton sk = RpHitboxes.current(target);
            SkeletonBox cb = sk.closestBox(point);
            Obb obb = sk.box(cb);
            double dy = (point.y - obb.cy) * obb.uy + (point.x - obb.cx) * obb.ux + (point.z - obb.cz) * obb.uz;
            double ny = obb.hy > 1e-6 ? clamp(dy / obb.hy, -1.0, 1.0) : 0.0;
            return BodyPart.byId(cb.zoneId(ny)).orElse(BodyPart.CHEST);
        }
        return locateLegacy(target, point);
    }

    private static BodyPart locateLegacy(LivingEntity target, Vec3 point) {
        double yaw = Math.toRadians(target.yBodyRot);
        double fx = -Math.sin(yaw);
        double fz = Math.cos(yaw);
        double rx = -Math.cos(yaw);
        double rz = -Math.sin(yaw);
        Vec3 c = target.position();
        double dx = point.x - c.x;
        double dz = point.z - c.z;
        double halfWidth = Math.max(0.2, target.getBbWidth() / 2.0);
        double lateral = (dx * rx + dz * rz) / halfWidth;
        if (isHorizontal(target)) {
            // Лёжа на спине (DownedPose / BodyStubRenderer): голова направлена в -dir (-fx, -fz), ноги в +dir.
            double along = 0.5 - (dx * fx + dz * fz) / 1.8;
            return HitLocator.locate(along, lateral, HitLocator.Posture.HORIZONTAL);
        }
        double h = (point.y - target.getY()) / Math.max(0.1, target.getBbHeight());
        HitLocator.Posture posture = target.isCrouching() ? HitLocator.Posture.CROUCHING : HitLocator.Posture.STANDING;
        return HitLocator.locate(h, lateral, posture);
    }

    /** Часть тела по источнику урона; если точку не определить — случайная. */
    public static BodyPart locate(LivingEntity target, DamageSource src, RandomSource rnd) {
        return resolve(target, src, rnd).part();
    }

    private static BodyPart locateFallback(LivingEntity target, DamageSource src, RandomSource rnd) {
        Vec3 p = hitPoint(target, src);
        if (p == null) return Injuries.randomPart(new Random(rnd.nextLong()));
        return locateLegacy(target, p);
    }

    /** Части тела, не закрытые ничем: обычная одежда закрывает весь свой слот, броня — только свои зоны (у жилета нет рукавов). */
    public static Set<BodyPart> exposedParts(LivingEntity target) {
        EnumSet<BodyPart> out = EnumSet.noneOf(BodyPart.class);
        for (BodyPart p : BodyPart.VALUES) {
            if (!covered(target.getItemBySlot(ArmorRules.slotForPart(p)), p)) out.add(p);
        }
        return out;
    }

    private static boolean covered(ItemStack worn, BodyPart part) {
        if (worn.isEmpty()) return false;
        if (Integrations.zeroContact() && ZcCompat.isCarrier(worn)) return part.isTorso();
        ArmorRules.Spec spec = ArmorRules.INSTANCE.find(worn);
        return spec == null || spec.covers(part);
    }

    /** С какой стороны источник: от −1 (слева) до 1 (справа) — для взрыва. */
    public static double sideOf(LivingEntity target, DamageSource src) {
        Vec3 pos = src.getSourcePosition();
        if (pos == null) return 0;
        double yaw = Math.toRadians(target.yBodyRot);
        double rx = -Math.cos(yaw);
        double rz = -Math.sin(yaw);
        double dx = pos.x - target.getX();
        double dz = pos.z - target.getZ();
        double len = Math.sqrt(dx * dx + dz * dz);
        if (len < 1e-4) return 0;
        return (dx * rx + dz * rz) / len;
    }
}
