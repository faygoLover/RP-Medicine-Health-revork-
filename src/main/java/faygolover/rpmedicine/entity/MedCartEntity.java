package faygolover.rpmedicine.entity;

import faygolover.rpmedicine.config.ServerConfig;
import faygolover.rpmedicine.integration.StaminaCompat;
import faygolover.rpmedicine.registry.ModEntities;
import faygolover.rpmedicine.registry.ModItems;
import faygolover.rpmedicine.server.CarryService;
import faygolover.rpmedicine.server.Medical;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.DismountHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.EntityMountEvent;
import net.minecraftforge.network.NetworkHooks;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.ToIntFunction;
import net.minecraft.world.damagesource.DamageSource;

/**
 * Инвалидное кресло и каталка (27.10.2026). Модели — блоки Doomsday Decoration, рисуются целиком
 * ({@code client/render/MedCartRenderer}). Один класс на оба: каталка — {@link #lying()}.
 * <ul>
 *   <li>ПКМ — сесть (лечь); в кресле сидящий катится сам, медленно (W/S, поворот — взглядом). Shift — встать.</li>
 *   <li>ПКМ пустой рукой сзади (у каталки — с любого торца) — взяться за ручки: везёт перед собой, идёт медленнее,
 *       тратит выносливость. Shift — отпустить.</li>
 *   <li>Медик, который тащит лежачего, ПКМ — усаживает (укладывает) его. Снять — как обычно, Shift+ПКМ по лежачему.</li>
 *   <li>Shift+ПКМ пустой рукой по пустому — забрать предметом.</li>
 * </ul>
 * Сеть: кто везёт — данные сущности ({@link #PUSHER}); место кресла каждый клиент считает сам от положения
 * везущего, как и сервер, — без рывков и лишних пакетов. Сам сидящий ведёт кресло со своего клиента, как лодку.
 */
public class MedCartEntity extends Entity {
    private static final EntityDataAccessor<Integer> PUSHER = SynchedEntityData.defineId(MedCartEntity.class, EntityDataSerializers.INT);
    /** Каталку везут с головного торца (тянут за собой): её поворот — наоборот к везущему. */
    private static final EntityDataAccessor<Boolean> FROM_FRONT = SynchedEntityData.defineId(MedCartEntity.class, EntityDataSerializers.BOOLEAN);
    private static final UUID SLOW_ID = UUID.fromString("6c1f0a52-8e3d-4b7a-9d21-3a5e7c4b2f90");
    /** Сервер: кто что везёт. */
    private static final Map<UUID, MedCartEntity> PUSHING = new HashMap<>();
    /** Пассажира снимает сам мод (лежачий сам слезть не может). */
    private static boolean releasing;
    /** Клиент: звук колёс (ставит ClientSetup). */
    public static Consumer<MedCartEntity> clientTick = c -> {};
    /** Клиент: какими руками сидящий толкает ободы — бит 1 левая, бит 2 правая (ставит ClientSetup; Ж11). */
    public static ToIntFunction<Player> armsFree = p -> 3;

    // Сам седок катит кресло толчками рук по ободам, как кресло Superb Warfare без мотора (Ж9, docs/13_wheelchair_vs_sbw.md).
    /** Тиков между толчками (держит W — толкает сам в этом ритме). */
    private static final int PUSH_TICKS = 12;
    /** За тик на земле: скорость вдоль кресла (накат) и вбок (колёса не скользят боком). */
    private static final double ROLL = 0.93, SIDE = 0.5;
    /** Средняя скорость при толчках в ритме = толчок × 1,19 (накат 0,93 за 12 тиков). */
    private static final double PUSH_TO_AVERAGE = 1.19;
    /** Поворот за тик (градусы): двумя руками, одной; одной рукой каждый толчок уводит в сторону. */
    private static final float TURN = 4f, TURN_ONE_ARM = 2f, ONE_ARM_DRIFT = 5f;
    /** Каталку за ручками поворачивать тяжелее (Ж10): градусы за тик, пустую и с лежачим. */
    private static final float STRETCHER_TURN = 7f, STRETCHER_TURN_LOADED = 5f;

    private int pushCooldown;
    /** Клиент: углы колёс (радианы) — большие левое и правое, малые передние; прошлый тик — для плавности. */
    public float wheelL, wheelR, caster, wheelLO, wheelRO, casterO;
    @Nullable
    private Vec3 wheelPos;
    private float wheelYaw;

    private int lerpSteps;
    private double lerpX, lerpY, lerpZ;
    private float lerpYRot;
    /** Сервер: где было секунду назад (расход выносливости — только в движении). */
    @Nullable
    private Vec3 secondAgo;

    public MedCartEntity(EntityType<? extends MedCartEntity> type, Level level) {
        super(type, level);
        setMaxUpStep(0.4f);
    }

    /** Каталка (лежат), иначе кресло (сидят). */
    public boolean lying() {
        return getType() == ModEntities.STRETCHER.get();
    }

    /** Каталка на ложе: игрок стоит у головного торца, тело — к ногам (камера у головы, {@code DownedPose}). */
    public static final double HEAD_OFFSET = 0.9;

    /** Уступ, на который заезжает: само кресло — низкий, кресло и каталка за ручками — повыше (конфиг; каталка — с 03.11). */
    private float stepHeight(boolean pushed) {
        if (!ServerConfig.SPEC.isLoaded()) return pushed ? 0.6f : 0.4f;
        double v = pushed ? ServerConfig.CART_WHEELCHAIR_PUSHED_STEP.get() : ServerConfig.CART_STEP.get();
        return (float) v;
    }

    /** Расстояние от везущего до середины: за ручки кресла — 1 блок, каталка длиной 2 — полтора. */
    private double reach() {
        return lying() ? 1.5 : 1.0;
    }

    @Override
    protected void defineSynchedData() {
        entityData.define(PUSHER, -1);
        entityData.define(FROM_FRONT, false);
    }

    @Nullable
    public Player pusher() {
        int id = entityData.get(PUSHER);
        return id >= 0 && level().getEntity(id) instanceof Player p ? p : null;
    }

    // ------------------------------------------------------------------ движение

    @Override
    public void tick() {
        super.tick();
        Player pusher = pusher();
        if (!level().isClientSide && pusher != null && !canKeepPushing(pusher)) {
            release();
            pusher = null;
        }
        setMaxUpStep(stepHeight(pusher != null));
        if (pusher != null) {
            lerpSteps = 0;
            followPusher(pusher);
        } else if (isControlledByLocalInstance()) {
            lerpSteps = 0;
            syncPacketPositionCodec(getX(), getY(), getZ());
            drive(getControllingPassenger() instanceof Player p ? p : null);
        } else {
            tickLerp();
        }
        if (level().isClientSide) {
            clientTick.accept(this);
            spinWheels();
        }
        else if (tickCount % 20 == 0) spendStamina(pusher);
    }

    /** Кресло перед везущим: по его взгляду, на длине рук; поворачивается за ним не рывком. */
    private void followPusher(Player p) {
        float turn = !lying() ? 12f : getPassengers().isEmpty() ? STRETCHER_TURN : STRETCHER_TURN_LOADED;
        setYRot(approachDeg(getYRot(), p.getYRot() + (entityData.get(FROM_FRONT) ? 180f : 0f), turn));
        Vec3 fwd = Vec3.directionFromRotation(0, p.getYRot());
        Vec3 want = p.position().add(fwd.scale(reach()));
        Vec3 d = new Vec3(want.x - getX(), 0, want.z - getZ());
        if (d.lengthSqr() > 0.49) d = d.normalize().scale(0.7);
        double dy = onGround() ? -0.04 : Math.max(getDeltaMovement().y - 0.08, -0.6);
        setDeltaMovement(d.x, dy, d.z);
        move(MoverType.SELF, getDeltaMovement());
        if (onGround()) setDeltaMovement(getDeltaMovement().multiply(1, 0, 1));
    }

    /**
     * Сам сидящий (на его клиенте) или никто (сервер): катится, тормозит, падает. Седок толкает ободы: W — толчок
     * вперёд (держит — толчки в ритме), S — назад, слабее; поворот — взглядом, на месте тоже. Накат и боковое трение —
     * как у кресла Superb Warfare. Руки (Ж11): одна — толчки слабее, поворот медленнее и кресло уводит в сторону
     * больной руки; обе — сам не едет и не поворачивает (только везут за ручки).
     */
    private void drive(@Nullable Player rider) {
        Vec3 v = getDeltaMovement();
        if (rider == null && onGround() && v.horizontalDistanceSqr() < 1e-6) {
            setDeltaMovement(Vec3.ZERO);
            return;
        }
        Vec3 fwd = Vec3.directionFromRotation(0, getYRot());
        double along = v.x * fwd.x + v.z * fwd.z;
        double sx = v.x - fwd.x * along, sz = v.z - fwd.z * along;
        double roll = onGround() ? ROLL : 0.99, side = onGround() ? SIDE : 0.99;
        along *= roll;
        sx *= side;
        sz *= side;
        if (pushCooldown > 0) pushCooldown--;
        if (rider != null) {
            int arms = armsFree.applyAsInt(rider);
            boolean both = arms == 3;
            if (arms != 0) setYRot(approachDeg(getYRot(), rider.getYRot(), both ? TURN : TURN_ONE_ARM));
            double self = ServerConfig.CART_SELF_SPEED.get();
            int dir = rider.zza > 0.01f ? 1 : rider.zza < -0.01f ? -1 : 0;
            if (dir != 0 && arms != 0 && pushCooldown == 0 && onGround()) {
                along += dir * self / PUSH_TO_AVERAGE * (both ? 1.0 : 0.6) * (dir < 0 ? 0.6 : 1.0);
                pushCooldown = PUSH_TICKS;
                // Толкает одно колесо: левой рукой — левое, кресло поворачивает вправо (поворот растёт), правой — влево.
                if (!both) setYRot(getYRot() + (arms == 1 ? ONE_ARM_DRIFT : -ONE_ARM_DRIFT) * dir);
            }
            along = Mth.clamp(along, -self * 1.2, self * 2.5);
            fwd = Vec3.directionFromRotation(0, getYRot());
        }
        double vy = onGround() ? -0.04 : Math.max(v.y - 0.08, -1.0);
        setDeltaMovement(fwd.x * along + sx, vy, fwd.z * along + sz);
        move(MoverType.SELF, getDeltaMovement());
        if (onGround()) setDeltaMovement(getDeltaMovement().multiply(1, 0, 1));
    }

    /**
     * Клиент: колёса крутятся по пройденному (Ж8). Большие — радиус 0,355, колея ±0,48: при повороте левое и правое
     * катятся по-разному (на месте — навстречу); малые передние — радиус 0,086, только по ходу.
     */
    private void spinWheels() {
        wheelLO = wheelL;
        wheelRO = wheelR;
        casterO = caster;
        Vec3 now = position();
        if (wheelPos != null) {
            Vec3 fwd = Vec3.directionFromRotation(0, getYRot());
            double d = (now.x - wheelPos.x) * fwd.x + (now.z - wheelPos.z) * fwd.z;
            double turn = Math.toRadians(Mth.wrapDegrees(getYRot() - wheelYaw)) * 0.48;
            if (Math.abs(d) < 2 && Math.abs(turn) < 1) {
                // Поворот вправо (поворот растёт): левое колесо идёт вперёд, правое назад.
                wheelL -= (float) ((d + turn) / 0.355);
                wheelR -= (float) ((d - turn) / 0.355);
                caster -= (float) (d / 0.086);
            }
        }
        wheelPos = now;
        wheelYaw = getYRot();
    }

    private void tickLerp() {
        if (lerpSteps <= 0) return;
        double x = getX() + (lerpX - getX()) / lerpSteps;
        double y = getY() + (lerpY - getY()) / lerpSteps;
        double z = getZ() + (lerpZ - getZ()) / lerpSteps;
        setYRot(getYRot() + Mth.wrapDegrees(lerpYRot - getYRot()) / lerpSteps);
        lerpSteps--;
        setPos(x, y, z);
    }

    @Override
    public void lerpTo(double x, double y, double z, float yRot, float xRot, int steps, boolean teleport) {
        // Везут — место считаем сами от везущего, пакеты сервера только дёргали бы.
        if (pusher() != null) return;
        lerpX = x;
        lerpY = y;
        lerpZ = z;
        lerpYRot = yRot;
        lerpSteps = 3;
    }

    @Override
    @Nullable
    public LivingEntity getControllingPassenger() {
        // Сам ведёт только сидящий в кресле, пока его никто не везёт.
        if (lying() || entityData.get(PUSHER) >= 0) return null;
        return getFirstPassenger() instanceof Player p ? p : null;
    }

    private static float approachDeg(float from, float to, float max) {
        return from + Mth.clamp(Mth.wrapDegrees(to - from), -max, max);
    }

    // ------------------------------------------------------------------ пассажир

    @Override
    protected void positionRider(Entity e, MoveFunction f) {
        if (!hasPassenger(e)) return;
        // Сиденье кресла чуть впереди середины (0,16) на высоте 0,62; ложе каталки — на высоте 1, игрок — у изголовья
        // (тело лежит к ногам, камера у головы).
        Vec3 fwd = Vec3.directionFromRotation(0, getYRot());
        double off = lying() ? -HEAD_OFFSET : 0.16;
        f.accept(e, getX() + fwd.x * off, getY() + (lying() ? 0.97 : -0.07), getZ() + fwd.z * off);
        if (e instanceof LivingEntity le) le.setYBodyRot(getYRot());
    }

    /**
     * Лежащий на каталке и на сервере лежит (Ж2, Ж5): иначе его хитбокс стоит у изголовья в рост (верх ~2,8 над полом,
     * глаза ~2,6) — задевает перемычки дверей (удушье) и не совпадает с моделью. Размер — {@code BedPose.onSize}.
     */
    @Override
    protected void addPassenger(Entity e) {
        super.addPassenger(e);
        if (lying()) e.refreshDimensions();
    }

    @Override
    protected void removePassenger(Entity e) {
        super.removePassenger(e);
        if (lying()) e.refreshDimensions();
    }

    @Override
    public void onPassengerTurned(Entity e) {
        if (lying()) return;
        // Как в лодке: голова сидящего не выворачивается дальше 105° от кресла.
        float f = Mth.wrapDegrees(e.getYRot() - getYRot());
        float c = Mth.clamp(f, -105f, 105f);
        e.yRotO += c - f;
        e.setYRot(e.getYRot() + c - f);
        e.setYHeadRot(e.getYRot());
    }

    @Override
    public boolean shouldRiderSit() {
        return !lying();
    }

    @Override
    public double getPassengersRidingOffset() {
        return lying() ? 1.32 : 0.28;
    }

    @Override
    public Vec3 getDismountLocationForPassenger(LivingEntity e) {
        // Встаёт сбоку (справа, слева), иначе спереди или сзади.
        for (float turn : new float[]{90f, -90f, 0f, 180f}) {
            Vec3 dir = Vec3.directionFromRotation(0, getYRot() + turn);
            double dist = (turn == 0f || turn == 180f) ? reach() : 0.9;
            Vec3 at = position().add(dir.scale(dist));
            BlockPos bp = BlockPos.containing(at.x, getY() + 0.5, at.z);
            for (BlockPos p : new BlockPos[]{bp, bp.below(), bp.above()}) {
                double floor = level().getBlockFloorHeight(p);
                if (!DismountHelper.isBlockFloorValid(floor)) continue;
                Vec3 v = new Vec3(at.x, p.getY() + floor, at.z);
                for (Pose pose : e.getDismountPoses())
                    if (DismountHelper.canDismountTo(level(), v, e, pose)) {
                        e.setPose(pose);
                        return v;
                    }
            }
        }
        return super.getDismountLocationForPassenger(e);
    }

    /** Снять пассажира с кресла или каталки по воле мода (лежачий сам не слезает). */
    public static void unseat(Entity rider) {
        releasing = true;
        try {
            rider.stopRiding();
        } finally {
            releasing = false;
        }
    }

    /** Лежачий сам с кресла и каталки не слезает (снять — Shift+ПКМ, как тело). */
    public static void onMount(EntityMountEvent e) {
        if (releasing || !e.isDismounting() || e.getLevel().isClientSide) return;
        if (e.getEntityBeingMounted() instanceof MedCartEntity c && !c.isRemoved() && !e.getEntityMounting().isRemoved()
                && Medical.isDown(e.getEntityMounting()))
            e.setCanceled(true);
    }

    // ------------------------------------------------------------------ ПКМ

    @Override
    public InteractionResult interact(Player p, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND || hasPassenger(p) || p.isPassenger()) return InteractionResult.PASS;
        if (level().isClientSide) return InteractionResult.SUCCESS;
        ServerPlayer sp = (ServerPlayer) p;
        // Тащит лежачего — усадить (уложить).
        Entity dragged = CarryService.carried(sp);
        if (dragged != null) {
            seatDragged(sp, dragged);
            return InteractionResult.CONSUME;
        }
        boolean empty = sp.getMainHandItem().isEmpty();
        if (sp.isShiftKeyDown()) {
            if (empty) pickUp(sp);
            return InteractionResult.CONSUME;
        }
        if (entityData.get(PUSHER) == sp.getId()) return InteractionResult.CONSUME;
        double side = handlesSide(sp);
        if (empty && side != 0 && pusher() == null) {
            grab(sp, side > 0);
            return InteractionResult.CONSUME;
        }
        if (!getPassengers().isEmpty()) {
            say(sp, "rpmedicine.cart.occupied", true);
            return InteractionResult.CONSUME;
        }
        if (sp.startRiding(this)) say(sp, lying() ? "rpmedicine.cart.lie" : "rpmedicine.cart.sit", false);
        return InteractionResult.CONSUME;
    }

    /**
     * С какой стороны игрок у ручек: −1 — сзади (у кресла только так), +1 — у головного торца каталки, 0 — сбоку
     * или спереди кресла.
     */
    private double handlesSide(Player p) {
        Vec3 to = new Vec3(p.getX() - getX(), 0, p.getZ() - getZ());
        if (to.lengthSqr() < 1e-4) return 0;
        double dot = to.normalize().dot(Vec3.directionFromRotation(0, getYRot()));
        if (dot < -0.5) return -1;
        return lying() && dot > 0.6 ? 1 : 0;
    }

    /** Взяться за ручки. */
    public boolean grab(ServerPlayer sp, boolean fromFront) {
        if (pusher() != null || PUSHING.containsKey(sp.getUUID()) || CarryService.isCarrying(sp) || Medical.isDown(sp) || hasPassenger(sp))
            return false;
        entityData.set(FROM_FRONT, lying() && fromFront);
        entityData.set(PUSHER, sp.getId());
        PUSHING.put(sp.getUUID(), this);
        var speed = sp.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed != null && speed.getModifier(SLOW_ID) == null)
            speed.addTransientModifier(new AttributeModifier(SLOW_ID, "rpmedicine cart", -ServerConfig.CART_PUSH_SLOWDOWN.get(),
                    AttributeModifier.Operation.MULTIPLY_TOTAL));
        secondAgo = position();
        say(sp, "rpmedicine.cart.grab", false);
        return true;
    }

    /** Отпустить ручки (сервер). */
    public void release() {
        Player p = pusher();
        entityData.set(PUSHER, -1);
        PUSHING.values().removeIf(c -> c == this);
        setDeltaMovement(Vec3.ZERO);
        if (p != null) {
            var speed = p.getAttribute(Attributes.MOVEMENT_SPEED);
            if (speed != null) speed.removeModifier(SLOW_ID);
            if (p instanceof ServerPlayer sp) say(sp, "rpmedicine.cart.released", false);
        }
    }

    private boolean canKeepPushing(Player p) {
        return p.isAlive() && !p.isRemoved() && p.level() == level() && !p.isShiftKeyDown() && !p.isPassenger()
                && !Medical.isDown(p) && p.distanceToSqr(this) < 9
                && !(p instanceof ServerPlayer sp && CarryService.isCarrying(sp));
    }

    /** Раз в секунду: везущий тратит выносливость, если кресло правда едет. */
    private void spendStamina(@Nullable Player p) {
        Vec3 was = secondAgo;
        secondAgo = position();
        if (!(p instanceof ServerPlayer sp) || was == null || was.distanceToSqr(position()) < 0.25) return;
        double k = getPassengers().isEmpty() ? 0.25 : 1.0;
        StaminaCompat.consumeCart(sp, (float) (ServerConfig.CART_PUSH_STAMINA_PER_SECOND.get() * k));
    }

    /** Медик кладёт того, кого тащит: в кресло — только игрока (тело вышедшего лежит), на каталку — любого. */
    private void seatDragged(ServerPlayer medic, Entity dragged) {
        if (!getPassengers().isEmpty()) {
            say(medic, "rpmedicine.cart.occupied", true);
            return;
        }
        if (!lying() && !(dragged instanceof Player)) {
            say(medic, "rpmedicine.cart.only_stretcher", true);
            return;
        }
        CarryService.dropCarried(medic);
        if (dragged.startRiding(this, true)) {
            say(medic, lying() ? "rpmedicine.cart.placed_lie" : "rpmedicine.cart.placed_sit", false);
            Medical.changed(dragged);
        }
    }

    /** Shift+ПКМ пустой рукой: забрать предметом. */
    private void pickUp(ServerPlayer sp) {
        if (!getPassengers().isEmpty() || pusher() != null) {
            say(sp, "rpmedicine.cart.busy", true);
            return;
        }
        ItemStack st = new ItemStack(lying() ? ModItems.STRETCHER.get() : ModItems.WHEELCHAIR.get());
        if (!sp.getInventory().add(st)) spawnAtLocation(st);
        discard();
    }

    private static void say(ServerPlayer sp, String key, boolean warn) {
        Component c = Component.translatable(key);
        sp.displayClientMessage(warn ? c.copy().withStyle(ChatFormatting.YELLOW) : c, true);
    }

    // ------------------------------------------------------------------ служебное

    /** Кого везёт игрок (сервер). */
    @Nullable
    public static MedCartEntity pushedBy(ServerPlayer sp) {
        return PUSHING.get(sp.getUUID());
    }

    /** Вышел: отпустить ручки, встать с кресла — иначе ваниль унесёт кресло с игроком из мира. */
    public static void onLogout(ServerPlayer sp) {
        MedCartEntity c = PUSHING.get(sp.getUUID());
        if (c != null) c.release();
        if (sp.getVehicle() instanceof MedCartEntity) unseat(sp);
    }

    public static void clear() {
        PUSHING.clear();
    }

    @Override
    public void remove(RemovalReason reason) {
        if (!level().isClientSide && entityData.get(PUSHER) >= 0) release();
        super.remove(reason);
    }

    @Override
    public boolean isPickable() {
        return !isRemoved();
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        return false;
    }

    @Override
    @Nullable
    public ItemStack getPickResult() {
        return new ItemStack(lying() ? ModItems.STRETCHER.get() : ModItems.WHEELCHAIR.get());
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {}

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {}

    @Override
    public Packet<ClientGamePacketListener> getAddEntityPacket() {
        return NetworkHooks.getEntitySpawningPacket(this);
    }
}
