package faygolover.rpmedicine.core;

/**
 * Телосложение (решения 08.10.2026): рост и вес были и раньше (объём крови, дозы), к ним добавлена доля жира.
 * ИМТ = вес / рост²; по ИМТ, жиру и Силе (RP Perks) видно, полный человек, худой или мускулистый.
 * Ожирение — выше давление, меньше выносливости, тяжелее реанимировать; истощение — хуже заживление и иммунитет.
 * Жир пока выставляет ГМ ({@code /rpmedicine set … fat}); дальше его будет менять мод питания (калории).
 */
public final class Body {
    // ------------------------------------------------------------------ мышцы (тренировки, 0.7.0)

    /** Боль мышц части по ступени; с шиной — меньше, как у перелома. */
    public static double musclePain(BodyPartState ps, MedicalSettings s) {
        double p = switch (ps.muscle) {
            case 1 -> s.muscleSorePain;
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
        } else if (stage == ps.muscle) {
            ps.muscleSeconds = Math.max(ps.muscleSeconds, muscleSeconds(stage, s));
        }
        return true;
    }

    /** Заживление мышц за {@code dt} секунд (уже с множителями заживления). */
    public static void healMuscle(BodyPartState ps, double dt, MedicalSettings s) {
        if (ps.muscle <= 0) return;
        ps.muscleSeconds -= dt * (ps.splint ? s.muscleSplintFactor : 1.0);
        if (ps.muscleSeconds <= 0) {
            ps.muscle--;
            ps.muscleSeconds = ps.muscle > 0 ? muscleSeconds(ps.muscle, s) * 0.5 : 0;
        }
    }

    private Body() {}

    public static double bmi(MedicalState m) {
        double h = Math.max(1.0, m.heightCm / 100.0);
        return m.weightKg / (h * h);
    }

    public static boolean obese(MedicalState m) {
        return m.bodyFat >= MedicalSettings.get().obeseFatPercent;
    }

    public static boolean overweight(MedicalState m) {
        return !obese(m) && m.bodyFat >= MedicalSettings.get().overweightFatPercent;
    }

    public static boolean underweight(MedicalState m) {
        return bmi(m) < MedicalSettings.get().underweightBmi || m.bodyFat < 5;
    }

    /** Тяжёлый, но не от жира — мышцы (Сила 7+). */
    public static boolean muscular(MedicalState m) {
        return m.strength >= 7 && m.bodyFat < 20 && bmi(m) >= 24;
    }

    /** Слово для осмотра или null (обычное телосложение). */
    public static String buildWord(MedicalState m) {
        if (obese(m)) return "build_obese";
        if (overweight(m)) return "build_overweight";
        if (muscular(m)) return "build_muscular";
        if (bmi(m) < 16) return "build_exhausted";
        if (underweight(m)) return "build_thin";
        return null;
    }
}
