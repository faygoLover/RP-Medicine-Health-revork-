package faygolover.rpmedicine.server;

import faygolover.rpcore.api.hitbox.BodySkeleton;
import faygolover.rpcore.api.hitbox.RpHitboxes;
import faygolover.rpcore.api.hitbox.SkeletonBox;
import faygolover.rpmedicine.network.HitboxDebugPacket;
import faygolover.rpmedicine.network.Network;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Рассылка серверных 11 коробок скелета ведущим, включившим {@code /rpmedicine hitboxes}.
 * Когда никто не смотрит — список пуст, нагрузка и сетевой трафик равны нулю.
 */
public final class HitboxDebugService {
    private HitboxDebugService() {}

    private static final double RANGE = 24.0;
    private static final Set<UUID> WATCHERS = new HashSet<>();

    public static boolean toggle(ServerPlayer sp, Boolean forceState) {
        boolean next = forceState != null ? forceState : !WATCHERS.contains(sp.getUUID());
        if (next) {
            WATCHERS.add(sp.getUUID());
            sendFrame(sp);
        } else {
            WATCHERS.remove(sp.getUUID());
            Network.send(sp, new HitboxDebugPacket(false, List.of()));
        }
        return next;
    }

    public static void tick(MinecraftServer server) {
        if (WATCHERS.isEmpty() || server.getTickCount() % 2 != 0) return;
        Iterator<UUID> it = WATCHERS.iterator();
        while (it.hasNext()) {
            ServerPlayer sp = server.getPlayerList().getPlayer(it.next());
            if (sp == null || !sp.hasPermissions(2)) {
                it.remove();
                continue;
            }
            sendFrame(sp);
        }
    }

    private static void sendFrame(ServerPlayer viewer) {
        AABB area = viewer.getBoundingBox().inflate(RANGE);
        List<LivingEntity> entities = viewer.serverLevel().getEntitiesOfClass(
                LivingEntity.class, area, e -> e.isAlive() && RpHitboxes.handles(e));
        List<HitboxDebugPacket.WireBox> boxes = new ArrayList<>(entities.size() * SkeletonBox.COUNT);
        for (LivingEntity e : entities) {
            BodySkeleton sk = RpHitboxes.current(e);
            for (SkeletonBox b : SkeletonBox.VALUES) {
                if (!sk.isActive(b)) continue;
                boxes.add(new HitboxDebugPacket.WireBox((byte) b.ordinal(), sk.box(b)));
            }
        }
        Network.send(viewer, new HitboxDebugPacket(true, boxes));
    }

    public static void forget(ServerPlayer sp) {
        WATCHERS.remove(sp.getUUID());
    }

    public static void clear() {
        WATCHERS.clear();
    }
}
