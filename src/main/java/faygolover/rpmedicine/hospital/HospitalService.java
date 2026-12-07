package faygolover.rpmedicine.hospital;

import faygolover.rpmedicine.capability.MedicalData;
import faygolover.rpmedicine.config.ServerConfig;
import faygolover.rpmedicine.core.MedicalSettings;
import faygolover.rpmedicine.core.MedicalState;
import faygolover.rpmedicine.core.StepInput;
import faygolover.rpmedicine.entity.BodyStubEntity;
import faygolover.rpmedicine.entity.CorpseEntity;
import faygolover.rpmedicine.network.MonitorPacket;
import faygolover.rpmedicine.network.Network;
import faygolover.rpmedicine.registry.ModSounds;
import faygolover.rpmedicine.server.ActionManager;
import faygolover.rpmedicine.server.CarryService;
import faygolover.rpmedicine.server.DownedService;
import faygolover.rpmedicine.server.Medical;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import faygolover.rpmedicine.registry.ModBlocks;
import java.util.ArrayList;
import net.minecraft.world.level.block.state.properties.DirectionProperty;

/**
 * Госпиталь (ТЗ второго этапа, п. 2): больничная койка, монитор показателей, стойка капельницы.
 * Блоки — чужие, их функции задаёт датапак ({@link HospitalBlocks}).
 */
public final class HospitalService {
    private HospitalService() {}

    /** Блоки вокруг пациента ищутся не чаще раза в столько тиков (п. 14 ТЗ второго этапа). */
    private static final int SCAN_TICKS = 40;
    private static final int ALARM_TICKS = 40;

    // ------------------------------------------------------------------ койка

    /** Точка, где лежит пациент: центр верхней грани блока. */
    public static Vec3 bedSpot(Level level, BlockPos pos) {
        // Двухблочная койка: середина между половинами.
        Direction other = otherHalf(level, pos);
        double ox = other != null ? other.getStepX() * 0.5 : 0, oz = other != null ? other.getStepZ() * 0.5 : 0;
        double x = pos.getX() + 0.5 + ox, z = pos.getZ() + 0.5 + oz;
        // Своя койка: на 1/16 к ногам, иначе лежит слишком далеко (тест 03.11). FACING — к изголовью.
        BlockState st0 = level.getBlockState(pos);
        if (st0.is(ModBlocks.HOSPITAL_BED.get())) {
            Direction feet = st0.getValue(TwoPartBlock.FACING).getOpposite();
            x += feet.getStepX() / 16.0;
            z += feet.getStepZ() / 16.0;
        }
        // Высота — верх того, что под телом (обеих половин): иначе подушка или спинка выталкивает тело,
        // его трясёт, а при вставании прилетает урон (замечание 06.10).
        double top = topUnder(level, pos, x, z);
        if (other != null) top = Math.max(top, topUnder(level, pos.relative(other), x, z));
        if (top < 0) top = 0.5625;
        return new Vec3(x, pos.getY() + top, z);
    }

    /** Верх коллизии блока в квадрате 0,6 вокруг (x, z), относительно низа койки; −1 — пусто. */
    private static double topUnder(Level level, BlockPos p, double x, double z) {
        VoxelShape shape = level.getBlockState(p).getCollisionShape(level, p);
        double[] top = {-1};
        double lx = x - p.getX(), lz = z - p.getZ();
        shape.forAllBoxes((x1, y1, z1, x2, y2, z2) -> {
            if (x2 > lx - 0.3 && x1 < lx + 0.3 && z2 > lz - 0.3 && z1 < lz + 0.3) top[0] = Math.max(top[0], Math.min(1.5, y2));
        });
        return top[0];
    }

    /** Где вторая половина двухблочной койки: соседний блок того же типа, или null. */
    @Nullable
    public static Direction otherHalf(Level level, BlockPos pos) {
        BlockState st0 = level.getBlockState(pos);
        if (st0.getBlock() instanceof TwoPartBlock tp && !tp.vertical()) return tp.toOther(st0);
        var block = st0.getBlock();
        for (Direction d : Direction.Plane.HORIZONTAL) if (level.getBlockState(pos.relative(d)).is(block)) return d;
        return null;
    }

    /** Четверть поворота лежащего: вдоль двухблочной койки, иначе по взгляду. */
    public static byte bedQuarter(Level level, BlockPos pos, float yRot) {
        // Своя койка и стол: только головой к изголовью (замечание 06.10). Тело лежит головой против взгляда.
        BlockState st0 = level.getBlockState(pos);
        if (st0.getBlock() instanceof TwoPartBlock tp && !tp.vertical())
            return (byte) Math.floorMod(Math.round(st0.getValue(TwoPartBlock.FACING).getOpposite().toYRot() / 90f), 4);
        Direction other = otherHalf(level, pos);
        if (other != null) return (byte) Math.floorMod(Math.round(other.toYRot() / 90f), 4);
        BlockState st = level.getBlockState(pos);
        for (var prop : st.getProperties()) {
            if (prop.getName().equals("facing") && st.getValue(prop) instanceof Direction f && f.getAxis().isHorizontal())
                return (byte) Math.floorMod(Math.round(f.toYRot() / 90f), 4);
        }
        return (byte) Math.floorMod(Math.round(yRot / 90f), 4);
    }

    /** Койка, на которой лежит человек, или null. */
    @Nullable
    public static BlockPos bedOf(@Nullable Entity e) {
        if (e instanceof Player p) {
            MedicalData d = Medical.data(p);
            return d != null ? d.bedPos : null;
        }
        if (e instanceof BodyStubEntity stub) return stub.bedPos();
        return null;
    }

    public static boolean isOnBed(@Nullable Entity e) {
        return bedOf(e) != null;
    }

    /** Занята ли койка кем-то, кроме {@code except}. */
    public static boolean occupied(Level level, BlockPos pos, @Nullable Entity except) {
        return !level.getEntitiesOfClass(LivingEntity.class, new AABB(pos).inflate(2),
                x -> x != except && x.isAlive() && pos.equals(bedOf(x))).isEmpty();
    }

    /**
     * ПКМ по блоку: лечь на койку пустой рукой или положить на неё того, кого несёшь.
     *
     * @return true — событие поглощено
     */
    public static boolean onUseBlock(ServerPlayer sp, BlockPos pos) {
        BlockState st = sp.level().getBlockState(pos);
        if (!HospitalBlocks.isBed(st)) return false;
        if (sp.distanceToSqr(Vec3.atCenterOf(pos)) > sq(ServerConfig.INTERACT_DISTANCE.get() + 1.0)) return false;
        Entity carried = CarryService.carried(sp);
        if (carried instanceof LivingEntity patient) {
            if (occupied(sp.level(), pos, patient)) {
                sp.displayClientMessage(Component.translatable("rpmedicine.bed.occupied").withStyle(ChatFormatting.YELLOW), true);
                return true;
            }
            CarryService.dropCarried(sp);
            placeOnBed(patient, pos);
            sp.displayClientMessage(Component.translatable("rpmedicine.bed.placed", patient.getDisplayName()), true);
            return true;
        }
        if (sp.isShiftKeyDown() || Medical.isDown(sp) || !sp.getMainHandItem().isEmpty()) return false;
        MedicalData d = Medical.data(sp);
        if (d == null) return false;
        if (pos.equals(d.bedPos)) return true;
        if (occupied(sp.level(), pos, sp)) {
            sp.displayClientMessage(Component.translatable("rpmedicine.bed.occupied").withStyle(ChatFormatting.YELLOW), true);
            return true;
        }
        placeOnBed(sp, pos);
        sp.displayClientMessage(Component.translatable("rpmedicine.bed.lie_down"), true);
        return true;
    }

    /** Положить человека на койку (койка уже проверена). */
    public static void placeOnBed(LivingEntity e, BlockPos pos) {
        Vec3 spot = bedSpot(e.level(), pos);
        if (e instanceof ServerPlayer sp) {
            MedicalData d = Medical.data(sp);
            if (d == null) return;
            if (sp.isPassenger()) sp.stopRiding();
            ActionManager.cancel(sp, null);
            sp.stopUsingItem();
            sp.setSprinting(false);
            d.bedPos = pos.immutable();
            d.bedQuarter = bedQuarter(sp.level(), pos, sp.getYRot());
            d.hospitalScanTick = Long.MIN_VALUE / 2;
            sp.teleportTo(spot.x, spot.y, spot.z);
            sp.setDeltaMovement(Vec3.ZERO);
            Medical.changed(sp);
            DownedService.broadcastPose(sp);
        } else if (e instanceof BodyStubEntity stub) {
            stub.setBedPos(pos.immutable());
            stub.teleportTo(spot.x, spot.y, spot.z);
            stub.setDeltaMovement(Vec3.ZERO);
        }
    }

    /** Игрок лежит на столе с фиксацией. */
    public static boolean onRestraintTable(LivingEntity e) {
        if (!(e instanceof ServerPlayer sp)) return false;
        MedicalData d = Medical.data(sp);
        return d != null && d.bedPos != null && HospitalBlocks.is(sp.level().getBlockState(d.bedPos), HospitalFunction.RESTRAINT_TABLE);
    }

    /** Встать с койки (или снять с неё). {@code standUp} — переставить рядом с койкой. */
    public static void leaveBed(ServerPlayer sp, boolean standUp) {
        MedicalData d = Medical.data(sp);
        if (d == null || d.bedPos == null) return;
        BlockPos bed = d.bedPos;
        d.bedPos = null;
        d.monitorPos = null;
        if (d.state.restrained) {
            d.state.restrained = false;
            Medical.changed(sp);
        }
        if (standUp) {
            Vec3 out = standUpSpot(sp.serverLevel(), bed, sp);
            sp.teleportTo(out.x, out.y, out.z);
        }
        sp.fallDistance = 0;
        Medical.changed(sp);
        DownedService.broadcastPose(sp);
    }

    /** Свободное место рядом с койкой, где помещается стоящий игрок. */
    private static Vec3 standUpSpot(ServerLevel level, BlockPos bed, Entity e) {
        for (Direction dir : Direction.Plane.HORIZONTAL) {
            BlockPos p = bed.relative(dir);
            for (int dy = 0; dy <= 1; dy++) {
                BlockPos feet = p.above(dy);
                Vec3 v = new Vec3(feet.getX() + 0.5, feet.getY(), feet.getZ() + 0.5);
                AABB box = e.getType().getDimensions().makeBoundingBox(v);
                if (level.noCollision(box) && !level.getBlockState(feet.below()).getCollisionShape(level, feet.below()).isEmpty())
                    return v;
            }
        }
        return bedSpot(level, bed).add(0, 0.1, 0);
    }

    // ------------------------------------------------------------------ тики

    /** Каждый тик игрока на сервере: удержание на койке, кэш блоков рядом, тревога монитора. */
    public static void tickPlayer(ServerPlayer sp, MedicalData d) {
        MedicalState m = d.state;
        BlockPos bed = d.bedPos;
        long now = sp.serverLevel().getGameTime();
        if (bed != null) {
            if (sp.isPassenger() || CarryService.isCarried(sp)) {
                // Подняли и тащат — уже не на койке.
                leaveBed(sp, false);
                return;
            }
            if ((now + sp.getId()) % 10 == 0 && !HospitalBlocks.isBed(sp.level().getBlockState(bed))) {
                leaveBed(sp, false);
                return;
            }
            if (!m.isDown() && sp.isShiftKeyDown()) {
                if (m.restrained) {
                    if ((now + sp.getId()) % 20 == 0)
                        sp.displayClientMessage(Component.translatable("rpmedicine.bed.restrained").withStyle(ChatFormatting.YELLOW), true);
                    return;
                }
                leaveBed(sp, true);
                sp.displayClientMessage(Component.translatable("rpmedicine.bed.stood_up"), true);
                return;
            }
            Vec3 spot = bedSpot(sp.level(), bed);
            if (sp.position().distanceToSqr(spot) > 0.04) {
                sp.teleportTo(spot.x, spot.y, spot.z);
                sp.setDeltaMovement(Vec3.ZERO);
            }
            // Лёжа не падают: иначе при вставании — урон от «падения».
            sp.fallDistance = 0;
        }
        boolean drip = m.salineDripRemaining > 0;
        if ((bed != null || drip) && now - d.hospitalScanTick >= SCAN_TICKS) {
            d.hospitalScanTick = now;
            d.monitorPos = bed != null ? adjacentMonitor(sp.level(), bed) : null;
            d.nearOxygen = bed != null && HospitalBlocks.findNearest(sp.level(), bed, HospitalFunction.OXYGEN, HospitalBlocks.radius(HospitalFunction.OXYGEN)) != null;
            // Операционный стол (третий этап): аппарат ИВЛ, кислород и монитор в самом столе.
            d.onTable = bed != null && (HospitalBlocks.is(sp.level().getBlockState(bed), HospitalFunction.OPERATING_TABLE)
                    || HospitalBlocks.is(sp.level().getBlockState(bed), HospitalFunction.RESTRAINT_TABLE));
            if (d.onTable && d.monitorPos == null) d.monitorPos = bed;
            d.nearIvStand = drip && HospitalBlocks.findNearest(sp.level(), sp.blockPosition(), HospitalFunction.IV_STAND,
                    HospitalBlocks.radius(HospitalFunction.IV_STAND)) != null;
        } else if (bed == null && !drip) {
            d.monitorPos = null;
            d.nearIvStand = false;
            d.nearOxygen = false;
            d.onTable = false;
        }
        if (d.monitorPos != null && now - d.lastAlarmTick >= ALARM_TICKS && alarm(m)) {
            d.lastAlarmTick = now;
            playAlarm(sp.serverLevel(), d.monitorPos);
        }
    }

    /** Заглушка на койке: койку убрали или тело унесли — уже не на койке; тревога монитора. */
    public static void tickStub(BodyStubEntity stub) {
        BlockPos bed = stub.bedPos();
        if (bed == null || (stub.tickCount + stub.getId()) % ALARM_TICKS != 0) return;
        if (stub.isPassenger() || !HospitalBlocks.isBed(stub.level().getBlockState(bed))) {
            stub.setBedPos(null);
            return;
        }
        if (!(stub instanceof CorpseEntity) && alarm(stub.state())) {
            BlockPos mon = adjacentMonitor(stub.level(), bed);
            if (mon != null) playAlarm((ServerLevel) stub.level(), mon);
        }
    }

    private static boolean alarm(MedicalState m) {
        return m.heart != MedicalState.Heart.NORMAL || m.spo2 < MedicalSettings.get().monitorAlarmSpo2;
    }

    private static void playAlarm(ServerLevel level, BlockPos pos) {
        level.playSound(null, pos, ModSounds.MONITOR_ALARM.get(), SoundSource.BLOCKS, 1.0f, 1.6f);
    }

    /** Условия на шаг физиологии: койка ускоряет заживление, стойка позволяет капельнице идти на ходу. */
    public static void applyConditions(MedicalData d, StepInput in, MedicalSettings s) {
        d.state.onOxygen = d.bedPos != null && (d.nearOxygen || d.onTable);
        if (d.bedPos != null) {
            in.healFactor *= s.bedHealFactor;
            in.bloodRegenFactor *= s.bedBloodRegenFactor;
            in.brainRecoveryFactor *= s.bedBrainRecoveryFactor;
            in.infectionRiskFactor *= s.bedInfectionFactor;
            in.immunityFactor *= s.immunityBedFactor;
            in.oxygen = d.nearOxygen || d.onTable;
            in.ventilator = d.onTable;
            in.still = true;
            in.dripFactor *= s.dripBedFactor;
        }
        if (d.nearIvStand) {
            in.still = true;
            in.dripFactor *= s.dripIvStandFactor;
        }
    }

    // ------------------------------------------------------------------ монитор

    /**
     * Пациент на койке, стоящей вплотную к монитору (замечание живого теста 10: раньше — любая койка в радиусе).
     * Вплотную две койки — правая, если смотреть на экран монитора.
     */
    @Nullable
    public static LivingEntity monitorPatient(Level level, BlockPos monitor) {
        LivingEntity best = null;
        double bestScore = -Double.MAX_VALUE;
        Direction right = screenRight(level.getBlockState(monitor));
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, new AABB(monitor).inflate(4), HospitalService::isOnBed)) {
            BlockPos bed = bedOf(e);
            if (bed == null || !touches(level, bed, monitor)) continue;
            // Правее по экрану — больше; без направления у блока — ближе к монитору.
            double score = right != null ? (bed.getX() - monitor.getX()) * right.getStepX() + (bed.getZ() - monitor.getZ()) * right.getStepZ()
                    : -bed.distSqr(monitor);
            if (score > bestScore) {
                bestScore = score;
                best = e;
            }
        }
        return best;
    }

    /** Монитор вплотную к койке (любой её половине), или null. */
    @Nullable
    public static BlockPos adjacentMonitor(Level level, BlockPos bed) {
        List<BlockPos> cells = bedCells(level, bed);
        BlockPos best = null;
        double bestDist = Double.MAX_VALUE;
        for (BlockPos c : cells) {
            for (Direction d : Direction.Plane.HORIZONTAL) {
                for (int dy = -1; dy <= 1; dy++) {
                    BlockPos p = c.relative(d).above(dy);
                    if (cells.contains(p) || !HospitalBlocks.is(level.getBlockState(p), HospitalFunction.MONITOR)) continue;
                    double dist = p.distSqr(bed);
                    if (dist < bestDist) {
                        bestDist = dist;
                        best = p;
                    }
                }
            }
        }
        return best;
    }

    /** Койка касается монитора боком (по горизонтали, монитор может стоять на ступень выше или ниже). */
    static boolean touches(Level level, BlockPos bed, BlockPos monitor) {
        for (BlockPos c : bedCells(level, bed)) {
            // Операционный стол — сам себе монитор.
            if (c.equals(monitor)) return true;
            if (Math.abs(c.getX() - monitor.getX()) + Math.abs(c.getZ() - monitor.getZ()) == 1 && Math.abs(c.getY() - monitor.getY()) <= 1)
                return true;
        }
        return false;
    }

    /** Клетки койки: сама и вторая половина (у двухблочных койки чужих модов — соседний такой же блок). */
    static List<BlockPos> bedCells(Level level, BlockPos bed) {
        List<BlockPos> out = new ArrayList<>(2);
        out.add(bed);
        BlockState st = level.getBlockState(bed);
        if (st.getBlock() instanceof TwoPartBlock tp) {
            out.add(bed.relative(tp.toOther(st)));
            return out;
        }
        for (Direction d : Direction.Plane.HORIZONTAL) {
            if (level.getBlockState(bed.relative(d)).is(st.getBlock())) {
                out.add(bed.relative(d));
                break;
            }
        }
        return out;
    }

    /** Право по экрану монитора: смотрящий стоит перед экраном (экран — в сторону FACING), правая рука — по часовой. */
    @Nullable
    private static Direction screenRight(BlockState st) {
        for (var prop : st.getProperties()) {
            if (prop instanceof DirectionProperty dp && dp.getName().equals("facing")) {
                Direction f = st.getValue(dp);
                if (f.getAxis().isHorizontal()) return f.getOpposite().getClockWise();
            }
        }
        return null;
    }

    /** Игрок смотрит на монитор: отправить цифры пациента (п. 2.3). */
    public static void onMonitorRequest(ServerPlayer viewer, BlockPos pos) {
        if (viewer.distanceToSqr(Vec3.atCenterOf(pos)) > sq(ServerConfig.MONITOR_VIEW_DISTANCE.get() + 1)) return;
        if (!viewer.level().isLoaded(pos)) return;
        var state = viewer.level().getBlockState(pos);
        if (!HospitalBlocks.is(state, HospitalFunction.MONITOR) && !HospitalBlocks.is(state, HospitalFunction.OPERATING_TABLE)
                && !HospitalBlocks.is(state, HospitalFunction.RESTRAINT_TABLE)) return;
        if (Medical.isDown(viewer)) return;
        if (Medical.medicineLevel(viewer) < ServerConfig.MONITOR_MIN_LEVEL.get()) {
            Network.send(viewer, MonitorPacket.locked(pos));
            return;
        }
        LivingEntity patient = monitorPatient(viewer.level(), pos);
        MedicalState m = Medical.state(patient);
        Network.send(viewer, m == null ? MonitorPacket.empty(pos) : MonitorPacket.of(pos, m));
    }

    private static double sq(double v) {
        return v * v;
    }
}
