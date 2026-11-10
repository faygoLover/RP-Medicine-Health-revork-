package faygolover.rpmedicine.core;

import java.util.random.RandomGenerator;

/**
 * Толерантность, зависимость, ломка и опьянение (ТЗ третьего этапа, п. 9; по [RW] и [NT]; слои персонажа 06.11 —
 * {@code RP Core/docs/05_layers_and_time_plan_2026-11-06.md}).
 * <ul>
 * <li>Долгое — по времени тела (RP-секунды, {@link StepInput#rpScale}): толерантность, время с дозы, начало и фазы
 * ломки. Вне сети и на паузе стоит. Быстрое — по реальному: опьянение, судороги, боль.</li>
 * <li>Толерантность 0–100: каждая доза прибавляет, сама спадает; лекарства с веществом действуют короче.</li>
 * <li>Зависимость: шанс за дозу = база × (1 + 4 × толерантность) × след; пропадает, когда толерантность ниже порога —
 * остаётся след (шанс ×2 навсегда).</li>
 * <li>Перк (Алкоголик, Курильщик, Кофеин) один раз ставит толерантность и зависимость, дальше не держит: трезвость
 * лечит. После излечения перк навсегда даёт шанс ×5, а срыв сразу возвращает толерантность.</li>
 * <li>Ломка: острая фаза (своя у каждого вещества: боль, дрожь, тошнота, судороги), потом только тяга — до излечения.
 * Седация снижает шанс судорог. На паузе RP-времени ломка стоит целиком.</li>
 * <li>«Стойкий организм» (черта {@code rpcore:alcoholic}): постоянный множитель действия всех веществ и лекарств.</li>
 * <li>Опьянение (алкоголь) 0–100: прицел качает, речь невнятная, сильное — сознание ниже, рвота; запои вредят печени.</li>
 * </ul>
 */
public final class Substances {
    private Substances() {}

    public static double tolerance(MedicalState m, Substance x) {
        return m.tolerance[x.ordinal()];
    }

    public static boolean dependent(MedicalState m, Substance x) {
        return (m.dependence & x.bit()) != 0;
    }

    /** Через сколько RP-секунд без вещества начинается ломка. */
    public static double onsetSeconds(Substance x, MedicalSettings s) {
        return s.withdrawalOnsetRpHours[x.ordinal()] * 3600.0;
    }

    /** Острая ломка сейчас: зависимость, вещества не было дольше порога, острая фаза не прошла, время не на паузе. */
    public static boolean withdrawal(MedicalState m, Substance x, MedicalSettings s) {
        if (!dependent(m, x) || m.timePaused) return false;
        double t = m.sinceDose[x.ordinal()] - onsetSeconds(x, s);
        return t >= 0 && t < s.withdrawalAcuteRpHours * 3600.0;
    }

    /** Тяга: острая фаза прошла, зависимость ещё не ушла. Без телесных эффектов — повод для отыгрыша. */
    public static boolean craving(MedicalState m, Substance x, MedicalSettings s) {
        if (!dependent(m, x) || m.timePaused) return false;
        return m.sinceDose[x.ordinal()] - onsetSeconds(x, s) >= s.withdrawalAcuteRpHours * 3600.0;
    }

    public static boolean anyWithdrawal(MedicalState m, MedicalSettings s) {
        for (Substance x : Substance.VALUES) if (withdrawal(m, x, s)) return true;
        return false;
    }

    /** Есть ли острая ломка с дрожью рук (по умолчанию алкоголь и бензодиазепины). */
    public static boolean tremor(MedicalState m, MedicalSettings s) {
        for (Substance x : Substance.VALUES) if (s.withdrawalTremor[x.ordinal()] > 0 && withdrawal(m, x, s)) return true;
        return false;
    }

    /** Бывший зависимый: не зависим сейчас, но перк или след остались (тяга при стрессе — Psyche). */
    public static boolean formerAddict(MedicalState m, Substance x) {
        return !dependent(m, x) && ((m.substancePerk | m.substanceTrace) & x.bit()) != 0;
    }

    /** Множитель длительности действия лекарства с веществом: ×(1 − 0,5 × толерантность). */
    public static double durationFactor(MedicalState m, Substance x) {
        return x == null ? 1 : 1 - 0.5 * tolerance(m, x) / 100.0;
    }

    /** Сила действия лекарства у «Стойкого организма». */
    public static double resistance(MedicalState m, MedicalSettings s) {
        return m.resistant ? s.resistantDrugFactor : 1.0;
    }

    /**
     * Перки: один раз поставить стартовую толерантность и зависимость (как вес у Жирного) и отметить вещество
     * «применён» — отметка переживает смерть. Дальше перк их не держит. Звать каждый шаг (дёшево), в том числе у
     * «тихого» здорового: у нового персонажа вещества ещё пустые. Заодно — флаги «Стойкого организма» и паузы.
     */
    public static void applyPerks(MedicalState m, PatientTraits traits, boolean rpTime, MedicalSettings s) {
        m.resistant = traits.alcoholic;
        m.timePaused = !rpTime;
        m.substanceTraits = (traits.alcoholAddict ? Substance.ALCOHOL.bit() : 0) | (traits.smoker ? Substance.NICOTINE.bit() : 0)
                | (traits.caffeineAddict ? Substance.CAFFEINE.bit() : 0);
        if (!s.substancesEnabled) return;
        if (traits.alcoholAddict) applyOnce(m, Substance.ALCOHOL, s.alcoholicTolerance);
        if (traits.smoker) applyOnce(m, Substance.NICOTINE, s.smokerNicotineTolerance);
        if (traits.caffeineAddict) applyOnce(m, Substance.CAFFEINE, s.caffeineAddictTolerance);
    }

    private static void applyOnce(MedicalState m, Substance x, double tol) {
        if ((m.substancePerk & x.bit()) != 0) return;
        int i = x.ordinal();
        // Старые сохранения (до 0.10.0 перк держал их сам) — ничего не меняется, только отметка.
        if (m.tolerance[i] < tol) m.tolerance[i] = tol;
        // Новый перк: ломка отсчитывается от выдачи, а не от начала жизни персонажа.
        if (!dependent(m, x)) m.sinceDose[i] = 0;
        m.dependence |= x.bit();
        m.substancePerk |= x.bit();
    }

    /**
     * Доза вещества ({@code amount} — в «стандартных дозах»). {@code traits} — для «Непьющего».
     */
    public static void dose(MedicalState m, Substance x, double amount, PatientTraits traits, RandomGenerator rnd, MedicalSettings s) {
        if (amount <= 0 || !s.substancesEnabled) return;
        int i = x.ordinal();
        double tol = m.tolerance[i] / 100.0;
        double gain = x.toleranceGain * s.toleranceGainFactor * amount;
        // Зависимость — до прироста толерантности. Перк после излечения — ×5 и срыв сразу; след без перка — ×2.
        // Перк считается, пока черта есть; ниже порога излечения зависимость не появляется — она сошла бы за шаг, оставив след.
        boolean perk = (m.substancePerk & m.substanceTraits & x.bit()) != 0;
        if (!dependent(m, x) && (perk || m.tolerance[i] + gain >= s.dependenceLossTolerance)) {
            double trace = perk ? s.perkRelapseFactor : (m.substanceTrace & x.bit()) != 0 ? s.traceDependenceFactor : 1.0;
            if (rnd.nextDouble() < x.dependenceBase * s.dependenceFactor * (1 + 4 * tol) * trace * amount) {
                m.dependence |= x.bit();
                if (perk) m.tolerance[i] = Math.max(m.tolerance[i], s.relapseTolerance);
            }
        }
        m.tolerance[i] = Math.min(100, m.tolerance[i] + gain);
        m.sinceDose[i] = 0;
        double res = m.resistant ? s.resistantSubstanceFactor : 1.0;
        switch (x) {
            case ALCOHOL -> {
                double k = (1 - 0.6 * tol) * (traits.teetotaler ? 2.0 : 1.0) * (m.resistant ? s.resistantAlcoholFactor : 1.0);
                m.intoxication = Math.min(100, m.intoxication + s.alcoholIntoxicationPerDose * amount * k);
            }
            case NICOTINE -> {
                m.addEffect(DrugEffect.ANALGESIA, s.nicotineAnalgesia * amount * res, 0, 600 * (1 - 0.5 * tol));
                // Курение (Tobacconist и др., замечание 09.10, М7): пульс чуть чаще, дым раздражает лёгкие —
                // повреждение небольшое и проходит само.
                m.addEffect(DrugEffect.HEART_RATE, s.nicotineHeartRate * amount * res, 30, 600 * (1 - 0.5 * tol));
                if (m.hasOrgan(Organ.LUNGS))
                    m.organs[Organ.LUNGS.ordinal()] = Math.min(100, m.organs[Organ.LUNGS.ordinal()] + s.smokeLungDamage * amount);
            }
            case CAFFEINE -> m.addEffect(DrugEffect.HEART_RATE, 6 * amount * res, 60, 1800 * (1 - 0.5 * tol));
            case STIMULANT -> {
                m.stimulantSeconds = Math.max(m.stimulantSeconds, 1200 * (1 - 0.5 * tol));
                m.addEffect(DrugEffect.HEART_RATE, 15 * amount * res, 30, 1200 * (1 - 0.5 * tol));
                m.addEffect(DrugEffect.ANALGESIA, 10 * amount * res, 30, 1200 * (1 - 0.5 * tol));
                // Стимулятор — силы появляются (RP Stamina через розетку Core; привычный — слабее).
                m.pendingStamina += s.stimulantStamina * amount * (1 - 0.5 * tol) * res;
            }
            default -> { }
        }
    }

    /** Налоксон при опиатной зависимости — сразу ломка. */
    public static void precipitateOpioidWithdrawal(MedicalState m, MedicalSettings s) {
        if (!dependent(m, Substance.OPIOID)) return;
        int i = Substance.OPIOID.ordinal();
        m.sinceDose[i] = Math.max(m.sinceDose[i], onsetSeconds(Substance.OPIOID, s));
        m.painSpike(60, 120);
    }

    public static void tick(MedicalState m, StepInput in, MedicalSettings s) {
        double dt = in.dt;
        double hours = dt / 3600.0;
        applyPerks(m, in.traits, in.rpTime, s);
        // Опьянение уходит и в сети, и вне её (организм работает). Запой понемногу бьёт по печени — по времени тела.
        if (m.intoxication > 0) {
            if (in.slow() && m.intoxication >= s.alcoholLiverIntoxication && m.hasOrgan(Organ.LIVER))
                m.organs[Organ.LIVER.ordinal()] = Math.min(100, m.organs[Organ.LIVER.ordinal()]
                        + s.alcoholLiverDamagePerHour * in.bodyDt() / 3600.0 * (m.resistant ? s.resistantLiverFactor : 1.0));
            m.intoxication = Math.max(0, m.intoxication - s.alcoholDecayPerHour * hours);
        }
        if (m.seizureSeconds > 0) m.seizureSeconds = Math.max(0, m.seizureSeconds - dt);
        if (!in.slow()) return;
        double rp = dt * in.rpScale;
        double rpHours = rp / 3600.0;
        boolean sedated = m.effect(DrugEffect.SEDATION) > 0;
        for (Substance x : Substance.VALUES) {
            int i = x.ordinal();
            m.sinceDose[i] += rp;
            if (m.tolerance[i] > 0) m.tolerance[i] = Math.max(0, m.tolerance[i] - s.toleranceDecayPerRpDay * rp / 86400.0);
            if (dependent(m, x) && m.tolerance[i] < s.dependenceLossTolerance) {
                m.dependence &= ~x.bit();
                m.substanceTrace |= x.bit();
            }
            if (!withdrawal(m, x, s)) continue;
            // Острая ломка по профилю вещества.
            double pain = s.withdrawalPain[i];
            if (pain > 0) {
                m.acutePain = Math.max(m.acutePain, pain);
                m.acutePainSeconds = Math.max(m.acutePainSeconds, 5);
            }
            if (s.withdrawalNauseaPerRpHour[i] > 0 && in.random.nextDouble() < s.withdrawalNauseaPerRpHour[i] * rpHours)
                m.nauseaSeconds = Math.max(m.nauseaSeconds, 10);
            double seizure = s.withdrawalSeizurePerRpHour[i] * (sedated ? s.sedationSeizureFactor : 1.0);
            if (seizure > 0 && m.seizureSeconds <= 0 && in.random.nextDouble() < seizure * rpHours)
                m.seizureSeconds = s.seizureSeconds;
        }
        // Сильное опьянение — рвота (сервер играет по флагу тошноты).
        if (m.intoxication >= s.intoxicationVomit) m.nauseaSeconds = Math.max(m.nauseaSeconds, 10);
    }

    /** Ограничение сознания: сильное опьянение, судороги. */
    public static double consciousnessCap(MedicalState m, MedicalSettings s) {
        if (m.seizureSeconds > 0) return 5;
        if (m.intoxication >= s.intoxicationPassOut) return 10;
        if (m.intoxication >= s.intoxicationHeavy) return 50;
        return 100;
    }

    /**
     * Время, прокрученное {@code /rptime}: толерантность, время с дозы, опьянение. {@code seconds} — реальные секунды
     * прокрутки, {@code rpPerReal} — RP-секунд в реальной (сутки ÷ длина суток).
     */
    public static void advance(MedicalState m, double seconds, double rpPerReal, MedicalSettings s) {
        double rp = seconds * rpPerReal;
        m.intoxication = Math.max(0, m.intoxication - s.alcoholDecayPerHour * seconds / 3600.0);
        for (Substance x : Substance.VALUES) {
            int i = x.ordinal();
            m.sinceDose[i] += rp;
            m.tolerance[i] = Math.max(0, m.tolerance[i] - s.toleranceDecayPerRpDay * rp / 86400.0);
            if (dependent(m, x) && m.tolerance[i] < s.dependenceLossTolerance) {
                m.dependence &= ~x.bit();
                m.substanceTrace |= x.bit();
            }
        }
    }

    /** Невнятная речь пьяного: буквы двоятся и проглатываются. */
    public static String slur(String text, double intoxication, RandomGenerator rnd) {
        if (intoxication < 30) return text;
        double p = Math.min(0.35, (intoxication - 30) / 150.0);
        StringBuilder out = new StringBuilder();
        for (char c : text.toCharArray()) {
            if (Character.isLetter(c) && rnd.nextDouble() < p) {
                if (rnd.nextBoolean()) out.append(c).append(c);
                else if ("сшзжчщ".indexOf(Character.toLowerCase(c)) >= 0 || "szc".indexOf(Character.toLowerCase(c)) >= 0) out.append("ш");
            } else {
                out.append(c);
            }
        }
        return out.toString();
    }
}
