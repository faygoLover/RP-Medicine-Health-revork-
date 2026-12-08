package faygolover.rpmedicine.core;

import faygolover.rpcore.api.BodyNorms;
import faygolover.rpcore.api.BodyProfile;

/**
 * Телосложение (решения 08.10.2026): рост и вес были и раньше (объём крови, дозы), к ним добавлена доля жира.
 * Полный человек, худой или мускулистый — по нормам RP Core (пол, возраст, с гистерезисом от мода питания) и сухой массе.
 * Ожирение — выше давление, меньше выносливости, тяжелее реанимировать; истощение — хуже заживление и иммунитет.
 * Жир пока выставляет ГМ ({@code /rpmedicine set … fat}); дальше его будет менять мод питания (калории).
 */
public final class Body {
    // ------------------------------------------------------------------ мышцы (тренировки, 0.7.0)

    /** Боль мышц части по ступени; с шиной — меньше, как у перелома. */
    public static double musclePain(BodyPartState ps, MedicalSettings s) {
        double p = switch (ps.muscle) {
            case 1 -> s.muscleSorePain * (ps.muscleWarmed ? s.warmingOintmentPainFactor : 1.0);
            case 2 -> s.muscleStrainPain;
            case 3 -> s.muscleTearPain;
            default -> 0;
        };
        return ps.splint ? p * s.splintPainFactor : p;
    }

    /** Сколько секунд заживает ступень мышц. */
    public static double muscleSeconds(int stage, MedicalSettings s) {
        return 60.0 * switch (stage) {
            case 1 -> s.muscleSoreMinutes;
            case 2 -> s.muscleStrainMinutes;
            default -> s.muscleTearMinutes;
        };
    }

    /**
     * Перегрузка мышц части: ступень не понижается (боль в мышцах после растяжения не «лечит» его), повтор той же
     * ступени продлевает заживление. Нет части или протез — ничего.
     */
    public static boolean strain(BodyPartState ps, int stage, MedicalSettings s) {
        if (ps.missing || ps.prosthesis != BodyPartState.Prosthesis.NONE || stage <= 0) return false;
        stage = Math.min(3, stage);
        if (stage > ps.muscle) {
            ps.muscle = stage;
            ps.muscleSeconds = muscleSeconds(stage, s);
            ps.muscleWarmed = false;
        } else if (stage == ps.muscle) {
            ps.muscleSeconds = Math.max(ps.muscleSeconds, muscleSeconds(stage, s));
            // Перегрузил снова: мазь уже не помогает, нужно растереть ещё раз.
            ps.muscleWarmed = false;
        }
        return true;
    }

    /** Заживление мышц за {@code dt} секунд (уже с множителями заживления). */
    public static void healMuscle(BodyPartState ps, double dt, MedicalSettings s) {
        if (ps.muscle <= 0) return;
        ps.muscleSeconds -= dt * (ps.splint ? s.muscleSplintFactor : 1.0) * (ps.muscleWarmed ? Math.max(1, s.warmingOintmentHealFactor) : 1.0);
        if (ps.muscleSeconds <= 0) {
            ps.muscleWarmed = false;
            ps.muscle--;
            ps.muscleSeconds = ps.muscle > 0 ? muscleSeconds(ps.muscle, s) * 0.5 : 0;
        }
    }

    private Body() {}

    public static double bmi(MedicalState m) {
        double h = Math.max(1.0, m.heightCm / 100.0);
        return m.weightKg / (h * h);
    }

    /**
     * Состояние тела по нормам пола и возраста (RP Core, Вес 2.0): от мода питания (с гистерезисом); без него — по
     * своим росту, весу и жиру с нормой «пол не указан».
     */
    public static BodyNorms.BodyState state(MedicalState m) {
        if (m.bodyState != null) return m.bodyState;
        return BodyNorms.state(new BodyProfile(BodyProfile.Sex.NONE, BodyProfile.DEFAULT_AGE, m.heightCm, true), m.weightKg, m.bodyFat);
    }

    public static boolean obese(MedicalState m) {
        return state(m) == BodyNorms.BodyState.OBESE;
    }

    public static boolean overweight(MedicalState m) {
        return state(m) == BodyNorms.BodyState.OVER;
    }

    /** Ниже нормы или истощение. */
    public static boolean underweight(MedicalState m) {
        BodyNorms.BodyState st = state(m);
        return st == BodyNorms.BodyState.UNDER || st == BodyNorms.BodyState.EXHAUSTED;
    }

    /** Мышцы сильнее нормы пола (сухая масса на рост² ≥ 1,1 нормы), жир не выше нормы. */
    public static boolean muscular(MedicalState m) {
        BodyNorms.BodyState st = state(m);
        return m.leanIndex >= 1.1 && (st == BodyNorms.BodyState.NORMAL || st == BodyNorms.BodyState.UNDER);
    }

    /** Слово для осмотра или null (обычное телосложение). */
    public static String buildWord(MedicalState m) {
        return switch (state(m)) {
            case OBESE -> "build_obese";
            case OVER -> "build_overweight";
            case EXHAUSTED -> "build_exhausted";
            case UNDER -> muscular(m) ? "build_muscular" : "build_thin";
            case NORMAL -> muscular(m) ? "build_muscular" : null;
        };
    }

    /** Баланс энергии (RP Culinary): множитель заживления и иммунитета. */
    public static double balanceFactor(double balance, MedicalSettings s) {
        return balance < 0 ? Math.max(0, 1 + s.balanceHealDeficit * balance) : 1 + s.balanceHealSurplus * balance;
    }

    /** Падение тяжёлого больнее, лёгкого — чуть мягче: множитель урона от веса (Вес 2.0, §8.2). */
    public static double fallFactor(MedicalState m, MedicalSettings s) {
        double h = Math.max(1.0, m.heightCm / 100.0);
        double k = 1 + s.fallWeightPerKg * (m.weightKg - 22 * h * h);
        return Math.max(s.fallWeightMin, Math.min(s.fallWeightMax, k));
    }
}
