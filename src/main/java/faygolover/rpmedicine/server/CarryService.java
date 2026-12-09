package faygolover.rpmedicine.server;

import faygolover.rpmedicine.capability.MedicalData;
import faygolover.rpmedicine.config.ServerConfig;
import faygolover.rpmedicine.integration.Integrations;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.EntityMountEvent;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import faygolover.rpmedicine.core.BodyPart;
import faygolover.rpmedicine.core.MedicalSettings;
import faygolover.rpmedicine.entity.MedCartEntity;
import faygolover.rpmedicine.integration.CoreCompat;
import faygolover.rpmedicine.network.CarryPacket;
import faygolover.rpmedicine.network.Network;
import java.util.ArrayList;
import java.util.SplittableRandom;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraftforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

/**
 * Переноска лежачего — волоком по земле (решения, п. 1.16; было «на плече»). Тело лежит и тянется за
 * медиком, медик идёт медленнее, не бегает и не стреляет. Взять — Shift+ПКМ по лежачему, положить —
 * Shift+ПКМ по блоку или по койке.
 * <p>
 * Как в Carry On (замечание 24): медик развёрнут к телу и тянет к нему руки (рисуют клиенты по {@link CarryPacket}),
 * тело лежит головой к медику и держится на длине рук, как на верёвке. Отходит — тело тянется следом; идёт на тело —
 * толкает его перед собой, ещё медленнее.
 */
public final class CarryService {
    private CarryService() {}

    private static final SplittableRandom JERK = new SplittableRandom();
    /** Несущий → кого несёт. */
    private static final Map<UUID, Entity> CARRIED = new HashMap<>();
    /** Разрешённое нами слезание (сброс). */
    private static boolean dropping;
    /** Где был несущий в прошлый тик (куда идёт — от тела или на тело). */
    private static final Map<UUID, Vec3> LAST_POS = new HashMap<>();
    /** Тиков осталось держать «толкает»: без дрожания скорости на границе. */
    private static final Map<UUID, Integer> PUSH_HOLD = new HashMap<>();
    /** Тело на длине рук (от медика до середины тела); ближе — толкает, дальше — тянет. */
    private static final double REACH = 1.6;
    private static final double REACH_MIN = 1.3;

    public static boolean isCarrying(ServerPlayer sp) {
        return CARRIED.containsKey(sp.getUUID());
    }

    /** Кого несёт игрок (или null). */
    @Nullable
    public static Entity carried(ServerPlayer sp) {
        return CARRIED.get(sp.getUUID());
    }

    public static boolean isCarried(Entity e) {
        return CARRIED.containsValue(e);
    }

    /** Серверный угол разворота тела, которое тащат волоком (головой к медику, как в CarryPose), либо null. */
    @Nullable
    public static Float draggedYaw(LivingEntity target) {
        if (CARRIED.isEmpty() || !(target.level() instanceof net.minecraft.server.level.ServerLevel sl)) return null;
        for (Map.Entry<UUID, Entity> en : CARRIED.entrySet()) {
            if (en.getValue() != target) continue;
            ServerPlayer carrier = sl.getServer().getPlayerList().getPlayer(en.getKey());
            if (carrier == null) return null;
            return (float) Math.toDegrees(Math.atan2(-(target.getX() - carrier.getX()), target.getZ() - carrier.getZ()));
        }
        return null;
    }

    public static boolean pickUp(ServerPlayer carrier, LivingEntity target) {
        if (carrier == target || isCarrying(carrier) || !Medical.isDown(target)) return false;
        if (MedCartEntity.pushedBy(carrier) != null) return false;
        if (target.isPassenger() && !(target.getVehicle() instanceof MedCartEntity)) return false;
        if (Medical.isDown(carrier)) return false;
        MedicalData d = Medical.data(carrier);
        if (d != null && d.lastMods.armsDisabled) {
            carrier.displayClientMessage(Component.translatable("rpmedicine.refuse.arms_broken").withStyle(ChatFormatting.YELLOW), true);
            return false;
        }
        if (carrier.distanceTo(target) > ServerConfig.INTERACT_DISTANCE.get() + 0.5) return false;
        if (isCarried(target)) return false;
        // С кресла, каталки или крюка — снять.
        if (target.isPassenger()) MedCartEntity.unseat(target);
        if (target instanceof faygolover.rpmedicine.entity.CorpseEntity c && c.isHanging()) c.setHookPos(null);
        CARRIED.put(carrier.getUUID(), target);
        // Рывок при подъёме на плечо — малый шанс вывиха плеча (второй этап, п. 7).
        var s = MedicalSettings.get();
        var m = Medical.state(target);
        if (m != null && s.dislocationsEnabled && JERK.nextDouble() < s.carryDislocationChance) {
            var arm = m.part(JERK.nextBoolean() ? BodyPart.LEFT_UPPER_ARM : BodyPart.RIGHT_UPPER_ARM);
            if (!arm.hasFracture() && !arm.missing) arm.dislocated = true;
        }
        if (target instanceof ServerPlayer tp) ActionManager.cancel(tp, null);
        ActionManager.cancel(carrier, null);
        setCarrying(carrier, true);
        broadcast(carrier, target.getId());
        carrier.displayClientMessage(Component.translatable("rpmedicine.msg.carrying"), true);
        return true;
    }

    /** Волочь чужое тело ({@link faygolover.rpcore.api.DraggableBody}, труп RP Boss): как тело-заглушку, без медицины. */
    public static boolean pickUpBody(ServerPlayer carrier, Entity body) {
        if (!(body instanceof faygolover.rpcore.api.DraggableBody db) || !db.canDrag(carrier)) return false;
        if (isCarrying(carrier) || isCarried(body) || Medical.isDown(carrier) || MedCartEntity.pushedBy(carrier) != null) return false;
        MedicalData d = Medical.data(carrier);
        if (d != null && d.lastMods.armsDisabled) {
            carrier.displayClientMessage(Component.translatable("rpmedicine.refuse.arms_broken").withStyle(ChatFormatting.YELLOW), true);
            return false;
        }
        if (carrier.distanceTo(body) > ServerConfig.INTERACT_DISTANCE.get() + 0.5) return false;
        CARRIED.put(carrier.getUUID(), body);
        ActionManager.cancel(carrier, null);
        setCarrying(carrier, true);
        broadcast(carrier, body.getId());
        carrier.displayClientMessage(Component.translatable("rpmedicine.msg.carrying"), true);
        return true;
    }

    /** Сбросить тело, которое несёт игрок. */
    public static void dropCarried(ServerPlayer carrier) {
        Entity e = CARRIED.remove(carrier.getUUID());
        setCarrying(carrier, false);
        LAST_POS.remove(carrier.getUUID());
        PUSH_HOLD.remove(carrier.getUUID());
        if (e == null) return;
        broadcast(carrier, -1);
        // Волоком: тело и так лежит на земле позади — отпустить там, где есть.
        e.setDeltaMovement(Vec3.ZERO);
        Medical.changed(e);
    }

    /** Положить тело на указанное место (Shift+ПКМ по блоку): блок рядом, место свободно. */
    public static boolean dropAt(ServerPlayer carrier, BlockPos pos) {
        Entity e = CARRIED.get(carrier.getUUID());
        if (e == null) return false;
        Vec3 spot = new Vec3(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
        var level = carrier.level();
        // На блок с полной коллизией не кладём; если место занято — уровень выше.
        if (!level.getBlockState(pos).getCollisionShape(level, pos).isEmpty()) {
            if (!level.getBlockState(pos.above()).getCollisionShape(level, pos.above()).isEmpty()) return false;
            spot = spot.add(0, 1, 0);
        }
        if (carrier.position().distanceTo(spot) > ServerConfig.INTERACT_DISTANCE.get() + 1.0) return false;
        dropCarried(carrier);
        e.teleportTo(spot.x, spot.y, spot.z);
        carrier.displayClientMessage(Component.translatable("rpmedicine.msg.put_down"), true);
        return true;
    }

    /** Сбросить игрока, если его несут (пришёл в себя, умер, вышел). */
    public static void dropIfCarried(Entity e) {
        for (var en : new ArrayList<>(CARRIED.entrySet())) {
            if (en.getValue() != e) continue;
            ServerPlayer carrier = e.getServer() != null ? e.getServer().getPlayerList().getPlayer(en.getKey()) : null;
            if (carrier != null) dropCarried(carrier);
            else CARRIED.remove(en.getKey());
        }
    }

    /** Каждый тик несущего. */
    public static void tickCarrier(ServerPlayer carrier) {
        Entity e = CARRIED.get(carrier.getUUID());
        if (e == null) return;
        boolean foreign = e instanceof faygolover.rpcore.api.DraggableBody;
        if (e.isRemoved() || e.level() != carrier.level() || Medical.isDown(carrier) || !foreign && !Medical.isDown(e)
                || foreign && !((faygolover.rpcore.api.DraggableBody) e).canDrag(carrier) || e.distanceTo(carrier) > 4.5) {
            dropCarried(carrier);
            return;
        }
        // Тело на длине рук, как на верёвке (замечание 24): отходит — тянется следом, идёт на тело — толкает.
        Vec3 c = carrier.position();
        Vec3 cur = e.position();
        Vec3 d = new Vec3(cur.x - c.x, 0, cur.z - c.z);
        double dist = d.length();
        if (dist < 1e-3) {
            d = Vec3.directionFromRotation(0, carrier.getYRot()).multiply(1, 0, 1);
            dist = 0;
        }
        Vec3 dir = d.normalize();
        double keep = dist > REACH ? REACH : dist < REACH_MIN ? REACH_MIN : dist;
        Vec3 want = c.add(dir.scale(keep));
        // Плавно, без рывков; по высоте — как медик (ступеньки, склоны). Тело лежит головой к медику.
        Vec3 next = cur.lerp(new Vec3(want.x, carrier.getY(), want.z), 0.5);
        float yaw = (float) Math.toDegrees(Math.atan2(-dir.x, dir.z));
        if (cur.distanceToSqr(next) > 1e-4 || Math.abs(Mth.wrapDegrees(e.getYRot() - yaw)) > 2) {
            if (e instanceof ServerPlayer tp) tp.connection.teleport(next.x, next.y, next.z, yaw, tp.getXRot());
            else if (e instanceof faygolover.rpcore.api.DraggableBody db) db.dragTo(next, yaw);
            else e.moveTo(next.x, next.y, next.z, yaw, e.getXRot());
            e.fallDistance = 0;
        }
        // Идёт на тело (пациентом вперёд) — медленнее (замечание 24).
        Vec3 last = LAST_POS.put(carrier.getUUID(), c);
        if (last != null) {
            Vec3 mv = new Vec3(c.x - last.x, 0, c.z - last.z);
            int hold = PUSH_HOLD.getOrDefault(carrier.getUUID(), 0);
            if (mv.lengthSqr() > 1e-4 && mv.normalize().dot(dir) > 0.3) hold = 10;
            else if (hold > 0) hold--;
            PUSH_HOLD.put(carrier.getUUID(), hold);
            MedicalData md = Medical.data(carrier);
            if (md != null && md.carryPushing != (hold > 0)) {
                md.carryPushing = hold > 0;
                md.markDirty();
            }
        }
        if (carrier.tickCount % 20 == 0) {
            // Сильному нести легче (0.7.0): расход делится на множитель Силы.
            double k = MedicalSettings.get().carryStrengthDiscount
                    ? Math.max(0.5, CoreCompat.strengthFactor(carrier)) : 1.0;
            Integrations.consumeStamina(carrier, (float) (ServerConfig.CARRY_STAMINA_PER_SECOND.get() / k));
        }
    }

    /** Лежачий не может слезть сам. */
    public static void onMount(EntityMountEvent event) {
        if (dropping || !event.isDismounting() || event.getLevel().isClientSide) return;
        Entity rider = event.getEntityMounting();
        if (Medical.isDown(rider) && event.getEntityBeingMounted() instanceof ServerPlayer carrier && CARRIED.get(carrier.getUUID()) == rider) {
            if (!rider.isRemoved() && !carrier.isRemoved() && !carrier.isDeadOrDying()) event.setCanceled(true);
        }
    }

    public static void onLogout(ServerPlayer sp) {
        dropCarried(sp);
        dropIfCarried(sp);
    }

    public static void clear() {
        CARRIED.clear();
        LAST_POS.clear();
        PUSH_HOLD.clear();
    }

    /** Сказать всем, кто видит медика (и ему), кого он тащит; −1 — никого. */
    private static void broadcast(ServerPlayer carrier, int carriedId) {
        Network.CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> carrier),
                new CarryPacket(carrier.getId(), carriedId));
    }

    /** Новый наблюдатель увидел медика, который тащит тело. */
    public static void onStartTracking(ServerPlayer viewer, Entity target) {
        if (!(target instanceof ServerPlayer carrier)) return;
        Entity e = CARRIED.get(carrier.getUUID());
        if (e != null) Network.CHANNEL.send(PacketDistributor.PLAYER.with(() -> viewer),
                new CarryPacket(carrier.getId(), e.getId()));
    }

    private static void setCarrying(ServerPlayer sp, boolean on) {
        MedicalData d = Medical.data(sp);
        if (d != null && (d.carrying != on || !on && d.carryPushing)) {
            d.carrying = on;
            if (!on) d.carryPushing = false;
            d.markDirty();
        }
    }
}
