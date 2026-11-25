package faygolover.rpmedicine.server;

import faygolover.rpmedicine.RpMedicine;
import faygolover.rpmedicine.core.Body;
import faygolover.rpmedicine.core.BodyPart;
import faygolover.rpmedicine.core.BodyPartState;
import faygolover.rpmedicine.core.Falls;
import faygolover.rpmedicine.core.InjuryProfile;
import faygolover.rpmedicine.core.MedicalSettings;
import faygolover.rpmedicine.core.MedicalState;
import faygolover.rpmedicine.core.WoundType;
import faygolover.rpmedicine.data.DamageRules;
import faygolover.rpmedicine.integration.CarryOnCompat;
import faygolover.rpmedicine.integration.Integrations;
import faygolover.rpmedicine.integration.StaminaCompat;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.living.LivingFallEvent;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import faygolover.rpmedicine.entity.MedCartEntity;

/**
 * Бытовые падения (docs/16_falls.md), всё на сервере.
 * <ul>
 *   <li><b>Свеситься.</b> Стоял на земле на Shift, отпустил и в течение {@code fallHangWindowTicks} оторвался от земли
 *   не на бегу — «свесился на руках»: падение короче на {@code fallHangReduction}.</li>
 *   <li><b>Ловля.</b> Пока игрок падает, запоминаем, кто рядом на него смотрит. При приземлении те из них, кто стоит
 *   рядом с пустыми руками, укорачивают падение, тратят выносливость и при большом уроне сами ушибаются.</li>
 * </ul>
 * Падение меняется в {@link LivingFallEvent} с высоким приоритетом — RP Perks (Удачливый, Неудачливый) видят уже
 * укороченную высоту.
 */
public final class FallService {
    private FallService() {}

    private static final ResourceLocation HANG = new ResourceLocation(RpMedicine.MODID, "fall_hang");
    private static final ResourceLocation CATCH = new ResourceLocation(RpMedicine.MODID, "fall_catch");
    private static final ResourceLocation FALL = new ResourceLocation(RpMedicine.MODID, "fall");
    /** Ловцов ищем в этом радиусе от падающего, блоков. */
    private static final double WATCH_RANGE_SQR = 8 * 8;

    private static final class Seen {
        long last = Long.MIN_VALUE / 2;
        int count;
        double score;
    }

    private static final class Track {
        int shiftTicks;
        long releaseTick = Long.MIN_VALUE / 2;
        long jumpTick = Long.MIN_VALUE / 2;
        boolean wasOnGround = true;
        boolean hang;
        boolean hasPos;
        double px, pz;
        double hSpeed;
        final Map<UUID, Seen> seen = new HashMap<>();
    }

    private static final Map<UUID, Track> TRACKS = new HashMap<>();

    public static void forget(ServerPlayer sp) {
        TRACKS.remove(sp.getUUID());
    }

    public static void clear() {
        TRACKS.clear();
    }

    /** Конец тика игрока на сервере. */
    public static void tick(ServerPlayer sp) {
        MedicalSettings s = MedicalSettings.get();
        if (!s.fallHangEnabled && !s.fallCatchEnabled) return;
        Track t = TRACKS.computeIfAbsent(sp.getUUID(), k -> new Track());
        long now = sp.server.getTickCount();
        if (t.hasPos) t.hSpeed = Math.hypot(sp.getX() - t.px, sp.getZ() - t.pz);
        t.px = sp.getX();
        t.pz = sp.getZ();
        t.hasPos = true;

        boolean ground = sp.onGround();
        if (ground) {
            if (sp.isShiftKeyDown()) {
                t.shiftTicks++;
            } else {
                if (t.shiftTicks > 0 && t.shiftTicks >= s.fallHangHoldTicks) t.releaseTick = now;
                t.shiftTicks = 0;
            }
            // Приземлился (падение уже посчитано) — метки сняты.
            if (sp.fallDistance <= 0) {
                t.hang = false;
                t.seen.clear();
            }
        } else if (t.wasOnGround) {
            // Shift отпущен в тот же тик, что и шаг с края.
            if (!sp.isShiftKeyDown() && t.shiftTicks > 0 && t.shiftTicks >= s.fallHangHoldTicks) t.releaseTick = now;
            t.shiftTicks = 0;
            t.hang = canHang(sp, t, now, s);
        }
        if (!ground && s.fallCatchEnabled && sp.fallDistance >= s.fallCatchMinFall) watch(sp, t, now, s);
        t.wasOnGround = ground;
    }

    public static void onJump(LivingEvent.LivingJumpEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer sp)) return;
        Track t = TRACKS.get(sp.getUUID());
        if (t != null) t.jumpTick = sp.server.getTickCount();
    }

    private static boolean canHang(ServerPlayer sp, Track t, long now, MedicalSettings s) {
        if (!s.fallHangEnabled || sp.isShiftKeyDown()) return false;
        if (now - t.releaseTick > s.fallHangWindowTicks) return false;
        if (!s.fallHangAllowJump && now - t.jumpTick <= 2) return false;
        if (sp.isSprinting() || t.hSpeed > s.fallHangMaxSpeed) return false;
        if (sp.isInWater() || sp.onClimbable() || sp.isPassenger() || sp.isFallFlying() || sp.getAbilities().flying) return false;
        if (Medical.isDown(sp) || Medical.placedByOthers(sp) || Integrations.cuffed(sp)) return false;
        MedicalState m = Medical.state(sp);
        if (s.fallHangNeedsArm && m != null && !armWorks(m, BodyPart.RIGHT_ARM, s) && !armWorks(m, BodyPart.LEFT_ARM, s)) return false;
        return !StaminaCompat.exhausted(sp);
    }

    private static boolean armWorks(MedicalState m, BodyPart arm, MedicalSettings s) {
        BodyPartState ps = m.part(arm);
        return !ps.missing && !ps.hasFracture() && !ps.dislocated && ps.integrity() >= s.limbIntegrityThreshold;
    }

    /** Кто смотрит на падающего в этот тик. */
    private static void watch(ServerPlayer faller, Track t, long now, MedicalSettings s) {
        Vec3 c = faller.getBoundingBox().getCenter();
        double cosMax = Math.cos(Math.toRadians(s.fallCatchViewAngle));
        for (ServerPlayer p : faller.serverLevel().players()) {
            if (p == faller || p.isSpectator() || p.distanceToSqr(faller) > WATCH_RANGE_SQR) continue;
            double score;
            if (s.fallCatchLookUpPitch > 0) {
                // Наклон головы: в Minecraft вверх — отрицательный.
                if (-p.getXRot() < s.fallCatchLookUpPitch) continue;
                score = -p.getXRot() / 90.0;
            } else {
                Vec3 to = c.subtract(p.getEyePosition());
                double len = to.length();
                if (len < 1.0e-3) continue;
                score = p.getViewVector(1f).dot(to) / len;
                if (score < cosMax) continue;
            }
            if (!p.hasLineOfSight(faller)) continue;
            Seen se = t.seen.computeIfAbsent(p.getUUID(), k -> new Seen());
            if (now - se.last > s.fallCatchWindowTicks) se.count = 0;
            se.count++;
            se.last = now;
            se.score = score;
        }
    }

    /** Приземление: свесился и ловцы. */
    public static void onFall(LivingFallEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer sp)) return;
        Track t = TRACKS.get(sp.getUUID());
        if (t == null) return;
        MedicalSettings s = MedicalSettings.get();
        long now = sp.server.getTickCount();
        float d = e.getDistance();
        if (t.hang) {
            t.hang = false;
            if (s.fallHangEnabled && d > 0) {
                d = (float) Math.max(0, d - s.fallHangReduction);
                StaminaCompat.spend(sp, (float) s.fallHangStamina, HANG);
            }
        }
        if (s.fallCatchEnabled && !t.seen.isEmpty()) {
            MobEffectInstance jump = sp.getEffect(MobEffects.JUMP);
            double damage = Falls.vanillaDamage(d, jump == null ? 0 : jump.getAmplifier() + 1, e.getDamageMultiplier());
            if (damage > 0) d = (float) caught(sp, t, d, damage, now, s);
        }
        t.seen.clear();
        e.setDistance(d);
        // Вес (Вес 2.0, §8.2): тяжёлому падать больнее, лёгкому чуть мягче.
        faygolover.rpmedicine.capability.MedicalData md = faygolover.rpmedicine.capability.MedicalCapability.get(sp);
        if (md != null) e.setDamageMultiplier((float) (e.getDamageMultiplier() * Body.fallFactor(md.state, s)));
    }

    private record Catcher(ServerPlayer player, double score) {}

    private static double caught(ServerPlayer faller, Track t, double distance, double damage, long now, MedicalSettings s) {
        double hf = Falls.heightFactor(damage, s);
        if (hf <= 0) return distance;
        List<Catcher> list = new ArrayList<>();
        for (var en : t.seen.entrySet()) {
            Seen se = en.getValue();
            if (now - se.last > s.fallCatchWindowTicks || se.count < s.fallCatchSeenTicks) continue;
            ServerPlayer p = faller.server.getPlayerList().getPlayer(en.getKey());
            if (p != null && p.level() == faller.level() && canCatch(p, faller, s)) list.add(new Catcher(p, se.score));
        }
        if (list.isEmpty()) return distance;
        list.sort((a, b) -> Double.compare(b.score, a.score));
        int n = Math.min(list.size(), Math.max(1, s.fallCatchMaxCatchers));
        double reduction = 0;
        List<Component> names = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            ServerPlayer p = list.get(i).player();
            double w = Falls.weight(i, n, s);
            double need = Falls.staminaNeed(damage, w, s);
            double power = 1.0;
            float have = StaminaCompat.available(p);
            if (have >= 0 && need > 0) {
                power = Math.max(0, Math.min(1, have / need));
                StaminaCompat.spend(p, (float) Math.min(have, need), CATCH);
            }
            if (power <= 0) continue;
            reduction += Falls.baseReduction(i, s) * hf * power;
            hurtCatcher(p, Falls.catcherDamage(damage, w, s));
            if (s.fallCatchSlowTicks > 0) {
                p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, s.fallCatchSlowTicks, 1, false, false, false));
            }
            p.displayClientMessage(Component.translatable("rpmedicine.msg.fall_caught_other", faller.getDisplayName()), true);
            names.add(p.getDisplayName());
        }
        if (names.isEmpty()) return distance;
        Component who = names.size() == 1 ? names.get(0)
                : Component.translatable("rpmedicine.msg.fall_catchers_two", names.get(0), names.get(1));
        faller.displayClientMessage(Component.translatable("rpmedicine.msg.fall_caught", who), true);
        return Math.max(0, distance - reduction);
    }

    private static boolean canCatch(ServerPlayer p, ServerPlayer faller, MedicalSettings s) {
        if (p.isSpectator() || !p.isAlive() || p.isSleeping() || p.isPassenger() || p.isSprinting() || !p.onGround()) return false;
        if (Medical.isDown(p) || Medical.placedByOthers(p) || Integrations.cuffed(p)) return false;
        if (!p.getMainHandItem().isEmpty() || !p.getOffhandItem().isEmpty()) return false;
        if (CarryService.isCarrying(p) || CarryOnCompat.carrying(p)) return false;
        if (MedCartEntity.pushedBy(p) != null) return false;
        double dx = p.getX() - faller.getX();
        double dz = p.getZ() - faller.getZ();
        if (dx * dx + dz * dz > s.fallCatchRadius * s.fallCatchRadius || Math.abs(p.getY() - faller.getY()) > 1.0) return false;
        Track pt = TRACKS.get(p.getUUID());
        if (pt != null && pt.hSpeed > s.fallCatchMaxSpeed) return false;
        // Ловят двумя руками.
        MedicalState m = Medical.state(p);
        return m == null || (armWorks(m, BodyPart.RIGHT_ARM, s) && armWorks(m, BodyPart.LEFT_ARM, s));
    }

    /** Ушиб рук и груди ловца, без ванильного урона (ни красной вспышки, ни звука удара). */
    private static void hurtCatcher(ServerPlayer p, double damage) {
        if (damage <= 0) return;
        MedicalState m = Medical.state(p);
        if (m == null) return;
        InjuryProfile fall = DamageRules.INSTANCE.byId(FALL);
        InjuryProfile prof = new InjuryProfile("rpmedicine:fall_catch", WoundType.BRUISE, InjuryProfile.Location.HIT_POINT);
        prof.fracture = fall.fracture;
        DamageHandler.applyInjury(p, m, prof, damage * 0.35, BodyPart.RIGHT_ARM, 0, null);
        DamageHandler.applyInjury(p, m, prof, damage * 0.35, BodyPart.LEFT_ARM, 0, null);
        DamageHandler.applyInjury(p, m, prof, damage * 0.30, BodyPart.CHEST, 0, null);
    }
}
