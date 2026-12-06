package faygolover.rpmedicine.core;

import java.util.random.RandomGenerator;

/**
 * Шрамы и следы травм (П11, {@code docs/15_scars_and_wear.md}). Следы части 0–100 копятся от зажившего: шрамы
 * средних и тяжёлых ран (меньше — у хорошо зашитых, больше — у открытых и заражённых), сросшиеся переломы,
 * вправленные вывихи. Сами не проходят. Снижают максимум части, с порогов мешают, ноют на холоде и после нагрузки,
 * делают повторные переломы и вывихи хуже. Только ядро, без Minecraft.
 */
public final class Scars {
    private Scars() {}

    /** Уровень следов части: 0 — ниже первого порога, 1 — от первого, 2 — от второго. */
    public static int level(BodyPartState ps, MedicalSettings s) {
        if (!s.scarsEnabled || ps.missing) return 0;
        if (ps.trauma >= s.traumaSevere) return 2;
        return ps.trauma >= s.traumaMild ? 1 : 0;
    }

    /** Метка на силуэте: 0 — нет, 1 — есть шрамы, 2 — от первого порога следов, 3 — от второго. */
    public static int mark(BodyPartState ps, MedicalSettings s) {
        if (!s.scarsEnabled || ps.missing || ps.trauma < 0.5) return 0;
        return 1 + level(ps, s);
    }

    static void add(BodyPartState ps, double points) {
        if (points <= 0 || ps.missing) return;
        ps.trauma = Math.min(100, ps.trauma + points);
    }

    /** Следов от зажившей раны (0 — шрама нет). */
    public static double woundScar(Wound w, MedicalSettings s) {
        if (!s.scarsEnabled || w.type == WoundType.BRUISE || w.peakSeverity < s.scarMinPeak) return 0;
        // Обморожение первой степени (поверхностное) шрамов не оставляет.
        if (w.type == WoundType.FROSTBITE && w.peakSeverity < s.frostbiteDegree2) return 0;
        double per100 = w.surgical ? s.scarSurgicalPer100 : s.scarPointsPer100.getOrDefault(w.type, 0.0);
        double pts = per100 * w.peakSeverity / 100.0;
        if (w.sutured) {
            double q = Physiology.clamp((w.sutureQuality - 0.4) / 0.6, 0, 1);
            pts *= Physiology.lerp(s.scarSutureWorst, s.scarSutureBest, q);
        } else if (w.canBeSutured() && w.peakSeverity >= s.scarOpenFromPeak) {
            pts *= s.scarOpenFactor;
        }
        if (w.type.isThermal() && w.isDressed()) pts *= s.scarDressedThermalFactor;
        if (w.wasInfected) pts *= s.scarInfectedFactor;
        return pts;
    }

    /** Рана зажила (естественно, не командой ГМа). */
    public static void onWoundHealed(BodyPartState ps, Wound w, MedicalSettings s) {
        double pts = woundScar(w, s);
        if (pts <= 0) return;
        add(ps, pts);
        ps.scars++;
    }

    /** Перелом сросся: следы, неправильное срастание без остеосинтеза при плохой шине, счётчик для повторных. */
    public static void onFractureHealed(BodyPartState ps, BodyPartState.Fracture was, boolean fixated, RandomGenerator rnd, MedicalSettings s) {
        if (!s.scarsEnabled) return;
        if (ps.part == BodyPart.CHEST) {
            add(ps, s.traumaFractureRibs);
        } else {
            add(ps, was == BodyPartState.Fracture.OPEN ? s.traumaFractureOpen : s.traumaFractureClosed);
            double chance = fixated ? 0 : (1 - Physiology.clamp(ps.splintQuality, 0, 1)) * s.malunionChance;
            if (chance > 0 && rnd.nextDouble() < chance) add(ps, s.traumaMalunion);
        }
        ps.fracturesHealed++;
    }

    /** Вывих вправлен. */
    public static void onDislocationReduced(BodyPartState ps, MedicalSettings s) {
        if (!s.scarsEnabled) return;
        add(ps, s.traumaDislocation);
        ps.dislocations++;
    }

    /** Множитель скорости срастания: каждое прежнее срастание здесь — медленнее. */
    public static double fractureHealFactor(BodyPartState ps, MedicalSettings s) {
        if (!s.scarsEnabled || ps.fracturesHealed <= 0) return 1.0;
        return Math.max(s.repeatFractureHealMin, Math.pow(s.repeatFractureHealFactor, ps.fracturesHealed));
    }

    /** Множитель шанса вывиха: сустав, который уже вывихивали, выскакивает легче. */
    public static double dislocationChanceFactor(BodyPartState ps, MedicalSettings s) {
        if (!s.scarsEnabled || ps.dislocations <= 0) return 1.0;
        return Math.min(s.repeatDislocationMax, 1 + s.repeatDislocationStep * ps.dislocations);
    }

    /** Множитель нового сотрясения: прошлое ещё «свежее» — тяжелее. Запоминает это сотрясение. */
    public static double concussionFactor(MedicalState m, MedicalSettings s) {
        if (!s.scarsEnabled) return 1.0;
        double f = m.concussionRecent > 0 ? s.concussionRepeatFactor : 1.0;
        m.concussionRecent = s.concussionRepeatHours * 3600.0;
        return f;
    }

    /** Живот со следами от второго порога: внутреннее кровотечение сильнее. */
    public static double internalBleedFactor(BodyPartState ps, MedicalSettings s) {
        return ps.part == BodyPart.ABDOMEN && level(ps, s) >= 2 ? s.traumaAbdomenInternalSevere : 1.0;
    }

    /** Регенератин: снимает долю нынешних следов части. Возвращает, сколько снято. */
    public static double regenerine(BodyPartState ps, MedicalSettings s) {
        double cut = ps.trauma * Physiology.clamp(s.regenerineShare, 0, 1);
        reduce(ps, cut);
        return cut;
    }

    /** Снять следы плоско (команда ГМа). */
    public static void reduce(BodyPartState ps, double points) {
        ps.trauma = Math.max(0, ps.trauma - Math.max(0, points));
        if (ps.trauma < 0.5) ps.clearHistory();
    }

    /** Поставить следы (команда ГМа). */
    public static void set(BodyPartState ps, double trauma) {
        ps.trauma = Physiology.clamp(trauma, 0, 100);
        if (ps.trauma < 0.5) ps.clearHistory();
        else if (ps.scars == 0) ps.scars = 1;
    }

    /** Перк «Лицо со шрамом»: один раз за персонажа — следы на каждой части. */
    public static void applyScarredStart(MedicalState m, MedicalSettings s) {
        if (m.scarredApplied) return;
        m.scarredApplied = true;
        if (!s.scarsEnabled) return;
        for (BodyPartState ps : m.parts) {
            if (ps.missing || ps.trauma >= s.scarredStartTrauma) continue;
            ps.trauma = s.scarredStartTrauma;
            ps.scars = Math.max(ps.scars, 2);
        }
    }

    /** Боль части: старые раны ноют. */
    public static double achePain(MedicalState m, BodyPartState ps, MedicalSettings s) {
        if (m.acheSeconds <= 0) return 0;
        // На зону ноет одна часть — самая побитая: иначе рука из трёх частей болела бы втрое.
        for (BodyPart p : ps.part.zone.parts()) {
            double other = m.part(p).trauma;
            if (other > ps.trauma || other == ps.trauma && p.pos < ps.part.pos) return 0;
        }
        return switch (level(ps, s)) {
            case 2 -> s.achePainSevere;
            case 1 -> s.achePainMild;
            default -> 0;
        };
    }

    /** Есть ли хоть одна часть от первого порога. */
    public static boolean anyMarked(MedicalState m, MedicalSettings s) {
        for (BodyPartState ps : m.parts) if (level(ps, s) > 0) return true;
        return false;
    }

    /**
     * Шаг: «свежесть» сотрясения (RP-время), ноющие старые раны (холод и нагрузка), головная боль от следов на голове.
     * {@code scarred} — у персонажа перк «Лицо со шрамом».
     */
    public static void tick(MedicalState m, StepInput in, boolean scarred, MedicalSettings s) {
        if (scarred) applyScarredStart(m, s);
        if (!s.scarsEnabled) return;
        double dt = in.dt;
        if (m.concussionRecent > 0 && in.online) m.concussionRecent = Math.max(0, m.concussionRecent - dt * (in.rpTime ? in.rpScale : 0));
        m.acheSeconds = Math.max(0, m.acheSeconds - dt);
        m.headacheSeconds = Math.max(0, m.headacheSeconds - dt);
        // Нагрузка: бег копится, отдых её снимает (вдвое медленнее, чем копится).
        if (in.sprintSeconds > 0) m.sprintLoad += in.sprintSeconds;
        else m.sprintLoad = Math.max(0, m.sprintLoad - dt * 0.5);
        if (!anyMarked(m, s)) return;
        boolean cold = in.ambientTempShift <= -s.acheColdShift;
        boolean load = m.sprintLoad >= s.acheSprintSeconds;
        if (cold || load) m.acheSeconds = Math.max(m.acheSeconds, s.acheSeconds);
        // Голова: редкая головная боль (RP-время, вне сети и на паузе не болит).
        int head = level(m.part(BodyPart.HEAD), s);
        if (head > 0 && in.online && in.rpTime && m.down == MedicalState.Down.NONE) {
            double perHour = head == 2 ? s.headachePerHourSevere : s.headachePerHourMild;
            double rpSeconds = dt * in.rpScale;
            if (in.random.nextDouble() < perHour * rpSeconds / 3600.0) {
                m.painSpike(s.headachePain, s.headacheSeconds);
                m.headacheSeconds = s.headacheSeconds;
            }
        }
    }

    /** Части от первого порога мешают (вызывает {@link GameplayEffects}). */
    static void gameplay(MedicalState m, GameplayEffects.Mods r, double satiety, MedicalSettings s) {
        if (!s.scarsEnabled) return;
        double legRegen = 1.0, speed = 0;
        for (BodyPart p : BodyPart.VALUES) {
            if (!p.isLowerLimb()) continue;
            int lv = level(m.part(p), s);
            if (lv == 2) {
                legRegen = Math.min(legRegen, s.traumaLegStaminaRegenSevere);
                speed = Math.max(speed, s.traumaLegSpeedSevere);
            } else if (lv == 1) {
                legRegen = Math.min(legRegen, s.traumaLegStaminaRegenMild);
            }
        }
        r.staminaRegen *= legRegen;
        if (speed > 0) r.speed = Math.max(r.crawl ? 0.05 : s.minSpeedFactor, r.speed - speed);
        for (BodyPart.Side side : BodyPart.SIDES) if (armLevel(m, side, s) == 2) r.useTimeFactor *= s.traumaArmUseSevere;
        int chest = level(m.part(BodyPart.CHEST), s);
        if (chest > 0) {
            r.staminaCap = Math.max(0.1, r.staminaCap * (chest == 2 ? s.traumaChestCapSevere : s.traumaChestCapMild));
            if (chest == 2) r.staminaRegen *= s.traumaChestRegenSevere;
        }
        if (level(m.part(BodyPart.ABDOMEN), s) > 0 && satiety < s.traumaAbdomenHungry) r.staminaRegen *= s.traumaAbdomenHungerRegen;
    }

    /** Ступень следов руки — по самой побитой её части. */
    private static int armLevel(MedicalState m, BodyPart.Side side, MedicalSettings s) {
        int lv = 0;
        for (BodyPart p : BodyPart.arm(side)) lv = Math.max(lv, level(m.part(p), s));
        return lv;
    }

    /** Твёрдость руки в мини-играх: рабочая рука со следами дрожит сильнее. */
    public static double steadiness(MedicalState m, BodyPart.Side working, MedicalSettings s) {
        return switch (armLevel(m, working, s)) {
            case 2 -> s.traumaArmSteadySevere;
            case 1 -> s.traumaArmSteadyMild;
            default -> 1.0;
        };
    }
}
