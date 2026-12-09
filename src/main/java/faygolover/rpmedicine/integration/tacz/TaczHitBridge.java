package faygolover.rpmedicine.integration.tacz;

import com.tacz.guns.entity.EntityKineticBullet;
import faygolover.rpcore.api.hitbox.BodySkeleton;
import faygolover.rpcore.api.hitbox.BoxHit;
import faygolover.rpcore.api.hitbox.Obb;
import faygolover.rpcore.api.hitbox.RpHitboxes;
import faygolover.rpmedicine.config.ServerConfig;
import faygolover.rpmedicine.server.HitResolver;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Мост между проверкой попадания пули TaCZ ({@code EntityUtil.getHitResult}) и 11-боксовым скелетом RP Core.
 * Считает пересечение луча пули со скелетом на момент времени стрелка (лаг-компенсация), отсекает промахи
 * в пустые углы ванильного хитбокса и мимо лежачих трупов, и сохраняет найденный {@link BoxHit} до конца тика.
 */
public final class TaczHitBridge {
    private TaczHitBridge() {}

    private record Key(int bulletId, int targetId) {}

    private static final Map<Key, BoxHit> HITS = new ConcurrentHashMap<>();

    @Nullable
    public static EntityKineticBullet.EntityResult interceptHitResult(Projectile bullet, Entity entity, Vec3 startVec, Vec3 endVec) {
        if (entity.level().isClientSide) return null;
        if (!ServerConfig.SPEC.isLoaded()
                || !ServerConfig.HITBOX_SKELETON_ENABLED.get()
                || !ServerConfig.HITBOX_TACZ_MIXIN_ENABLED.get()) {
            return null;
        }
        if (!(entity instanceof LivingEntity target) || !RpHitboxes.handles(target)) return null;
        // Стрелок не попадает сам в себя на вылете пули.
        if (entity == bullet.getOwner() && bullet.tickCount < 2) return null;

        long rewindMs = HitResolver.shooterRewindMs(bullet.getOwner());
        BodySkeleton sk = RpHitboxes.rewound(target, rewindMs);
        double margin = ServerConfig.HITBOX_MARGIN_PIXELS.get() * Obb.PIXEL;

        BoxHit hit = HitResolver.firstPresentHit(target, sk, startVec, endVec, margin);
        if (hit == null) {
            return MISS_SENTINEL;
        }
        HITS.put(new Key(bullet.getId(), target.getId()), hit);
        boolean headshot = "head".equals(hit.zoneId());
        return new EntityKineticBullet.EntityResult(target, hit.worldHit(), headshot);
    }

    /** Маркер «скелет обработал цель, и пуля прошла мимо всех 11 коробок» (в мир не уходит, миксин заменяет его на null). */
    public static final EntityKineticBullet.EntityResult MISS_SENTINEL =
            new EntityKineticBullet.EntityResult(null, Vec3.ZERO, false);

    @Nullable
    public static BoxHit cached(int bulletId, int targetId) {
        return HITS.get(new Key(bulletId, targetId));
    }

    public static void clear() {
        HITS.clear();
    }
}
