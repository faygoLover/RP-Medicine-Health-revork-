package faygolover.rpmedicine.core;

import faygolover.rpmedicine.core.BodyPartState.Fracture;

import java.util.Iterator;
import java.util.Random;
import java.util.SplittableRandom;
import java.util.random.RandomGenerator;

/** Заживление по времени игрока в сети (п. 6.4 ТЗ). Используется шагом физиологии и прокруткой {@code /rptime}. */
public final class Healing {
    private Healing() {}

    /** Время заживления раны в секундах. */
    public static double woundHealSeconds(Wound w, BodyPartState ps, MedicalSettings s) {
        double t = w.peakSeverity / 100.0;
        double minutes = Physiology.lerp(s.healMinutesMin.getOrDefault(w.type, 30.0), s.healMinutesMax.getOrDefault(w.type, 60.0), Physiology.clamp(t, 0, 1));
        if (!w.isDressed()) minutes *= s.undressedHealFactor.getOrDefault(w.type, 2.0);
        if (w.bandageBoost) minutes /= 1.25;
        if (w.sutured) minutes /= w.weakSuture() ? Math.max(1, s.sutureHealFactor * 0.5) : s.sutureHealFactor;
        if (w.cooled) minutes /= Math.max(1, s.coldPackHealFactor);
        return Math.max(1, minutes * 60.0);
    }

    /** Заживает ли рана сейчас: заражённая — нет; огнестрел — пока пуля внутри, осколочная — пока осколки внутри — нет. */
    public static boolean canHeal(Wound w, BodyPartState ps) {
        if (w.isInfected()) return false;
        // Мёртвые ткани не заживают.
        if (ps.necrosis > 0 && !ps.missing) return false;
        if (w.type == WoundType.GUNSHOT && ps.bullets > 0) return false;
        if (w.type == WoundType.SHRAPNEL && ps.fragments > 0) return false;
        return true;
    }

    public static double fractureHealSeconds(BodyPartState ps, MedicalSettings s) {
        if (ps.part == BodyPart.CHEST) return s.ribHealMinutes * 60.0;
        double q = ps.fixated ? s.osteosynthesisHealFactor : ps.splintQuality;
        double minutes = Physiology.lerp(s.fractureHealMinutesMin, s.fractureHealMinutesMax, ps.fracture == Fracture.OPEN ? 1 : 0.5);
        // Повторный перелом в том же месте срастается дольше (П11).
        return minutes * 60.0 / Math.max(0.25, q) / Scars.fractureHealFactor(ps, s);
    }

    /** Продвигает заживление на {@code seconds} секунд в сети. */
    public static void advance(MedicalState m, double seconds, MedicalSettings s) {
        advance(m, seconds, new SplittableRandom(), s);
    }

    /** То же со своим генератором (неправильное срастание перелома — бросок). */
    public static void advance(MedicalState m, double seconds, RandomGenerator rnd, MedicalSettings s) {
        double speed = s.healSpeedMultiplier * (m.healBoostSeconds > 0 ? 1.5 : 1.0);
        double dt = seconds * speed;
        for (BodyPartState ps : m.parts) {
            boolean hadWounds = !ps.wounds.isEmpty();
            Iterator<Wound> it = ps.wounds.iterator();
            while (it.hasNext()) {
                Wound w = it.next();
                if (!canHeal(w, ps)) continue;
                double rate = w.peakSeverity / woundHealSeconds(w, ps, s);
                w.severity -= rate * dt;
                if (w.severity <= 0.01) {
                    it.remove();
                    // Зажившая средняя или тяжёлая рана оставляет шрам (П11).
                    Scars.onWoundHealed(ps, w, s);
                }
            }
            Body.healMuscle(ps, dt, s);
            // Артерия: тампонада гемостатиком убирает флаг сразу; иначе — когда зажила последняя рана части.
            if (ps.arterial && hadWounds && ps.wounds.isEmpty()) ps.arterial = false;

            if (ps.hasFracture()) {
                boolean heals = ps.part == BodyPart.CHEST || ps.splint || ps.fixated;
                if (heals) {
                    ps.fractureHeal += dt / fractureHealSeconds(ps, s);
                    if (ps.fractureHeal >= 1) {
                        Scars.onFractureHealed(ps, ps.fracture, ps.fixated, rnd, s);
                        ps.fracture = Fracture.NONE;
                        ps.fractureHeal = 0;
                        ps.fixated = false;
                    }
                }
            }
        }
        // Органы ниже порога заживают сами (третий этап, п. 2.4).
        Organs.heal(m, dt, s);
    }

    /**
     * Прокрутка времени ({@code /rptime sleep|skip}, {@code server/RpTimeService}): заживление и восстановление крови
     * (только при отсутствии кровотечения), инфекция и сепсис, действие и окна доз лекарств.
     * Идёт шагами по минуте, чтобы раны успевали закрываться.
     */
    public static void fastForward(MedicalState m, double seconds, MedicalSettings s) {
        fastForward(m, seconds, 8.0, s);
    }

    /** То же; {@code rpPerReal} — RP-секунд в реальной секунде прокрутки (сутки ÷ длина суток) для веществ. */
    public static void fastForward(MedicalState m, double seconds, double rpPerReal, MedicalSettings s) {
        fastForward(m, seconds, rpPerReal, 1.0, s);
    }

    /** То же; {@code healFactor} — заживление × (кровать, сон, перки, возраст — на момент прокрутки). */
    public static void fastForward(MedicalState m, double seconds, double rpPerReal, double healFactor, MedicalSettings s) {
        Substances.advance(m, seconds, rpPerReal, s);
        // Остальное — время тела по нынешним числам (1:1 при 3-часовых сутках).
        double left = seconds * rpPerReal / StepInput.REFERENCE_RP_SCALE;
        while (left > 0) {
            double dt = Math.min(60, left);
            left -= dt;
            advance(m, dt * healFactor, s);
            for (BodyPartState ps : m.parts) {
                for (Wound w : ps.wounds) if (w.isDressed()) w.dressingAge += dt;
                if (ps.hasTourniquet()) {
                    // Жгут тоже «проматывается»: ишемия копится, потом некроз (замечание 88).
                    ps.tourniquetSeconds += dt;
                    double over = ps.tourniquetSeconds - s.tourniquetSafeMinutes * 60.0;
                    if (over > 0) ps.ischemia = Math.min(100, ps.ischemia + s.tourniquetIschemiaPerMinute * dt / 60.0);
                } else if (ps.ischemia > 0) {
                    ps.ischemia = Math.max(0, ps.ischemia - s.ischemiaRecoveryPerMinute * dt / 60.0);
                }
            }
            if (m.totalExternalBleed(s) + m.totalInternalBleed() < 0.01)
                Physiology.regenerateBlood(m, s.bloodRegenPerHour * dt / 3600.0, s);
            if (m.down == MedicalState.Down.NONE && m.brain < 100)
                m.brain = Math.min(100, m.brain + 100.0 / (s.brainRecoveryHours * 3600.0) * dt);
            m.postClinicalSeconds = Math.max(0, m.postClinicalSeconds - dt);
            Physiology.tickDrugTimers(m, dt, dt * StepInput.REFERENCE_RP_SCALE, s, new Random());
            StepInput in = new StepInput(dt);
            in.healFactor = healFactor;
            in.random = new Random();
            // Болезни проматываются вместе со временем: сон проходит простуду, столбняк без лечения убивает и во сне.
            Diseases.tick(m, in, s);
            Infections.tick(m, in, s, new StepResult());
            Diseases.thermal(m, in, s);
            Limbs.tickNecrosis(m, in, s);
        }
    }
}
