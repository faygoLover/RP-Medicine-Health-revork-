package faygolover.rpmedicine.core;

/**
 * Стойкость организма из перков RP Perks (п. 6.3 ТЗ). Навыков у пациента нет.
 * Собирается слоем Minecraft из перков; здесь только числа.
 */
public final class PatientTraits {
    public static final PatientTraits NONE = new PatientTraits(false, false, false, false, false);

    /** «Крепкий». */
    public final boolean tough;
    /** «Хрупкий». */
    public final boolean fragile;
    /** «Храбрый» (Волевой с RP Perks 2.8.1 храбрости не даёт). */
    public final boolean brave;
    /** «Трусливый». */
    public final boolean coward;
    /** Леворукий: рабочая рука — левая. */
    public final boolean leftHanded;
    /** Хронические состояния (третий этап, п. 8): «Диабетик», «Курильщик», «Закалённый алкоголик». */
    public final boolean diabetic;
    public final boolean smoker;
    public final boolean alcoholic;
    /** «Непьющий» — опьянение вдвое сильнее; «Зависимость от кофеина». */
    public final boolean teetotaler;
    public final boolean caffeineAddict;
    /** Особенности RP Perks 2.0 (0.7.0): Живучий, Нежный, Алкоголик (зависимость; {@link #alcoholic} — «Закалённый»: только переносит), Астматик, Гемофоб. */
    public boolean hardy, delicate, alcoholAddict, asthmatic, hemophobic, amputee;
    /** RP Perks 2.8.1: Чувствительность к солнцу, Удачливый. */
    public boolean sunSensitive, lucky;
    /** RP Perks 2.11.0: «Лицо со шрамом» — следы травм на каждой части с начала (П11). */
    public boolean scarred;

    public PatientTraits(boolean tough, boolean fragile, boolean brave, boolean coward, boolean leftHanded) {
        this(tough, fragile, brave, coward, leftHanded, false, false, false);
    }

    public PatientTraits(boolean tough, boolean fragile, boolean brave, boolean coward, boolean leftHanded,
                         boolean diabetic, boolean smoker, boolean alcoholic) {
        this(tough, fragile, brave, coward, leftHanded, diabetic, smoker, alcoholic, false, false);
    }

    public PatientTraits(boolean tough, boolean fragile, boolean brave, boolean coward, boolean leftHanded,
                         boolean diabetic, boolean smoker, boolean alcoholic, boolean teetotaler, boolean caffeineAddict) {
        this.teetotaler = teetotaler;
        this.caffeineAddict = caffeineAddict;
        this.tough = tough;
        this.fragile = fragile;
        this.brave = brave;
        this.coward = coward;
        this.leftHanded = leftHanded;
        this.diabetic = diabetic;
        this.smoker = smoker;
        this.alcoholic = alcoholic;
    }

    public double shockThreshold(MedicalSettings s) {
        double t = s.painShockThreshold;
        if (tough) t += s.toughShockBonus;
        if (brave) t += s.braveShockBonus;
        if (coward) t -= s.cowardShockPenalty;
        if (fragile) t -= s.fragilePainThresholdPenalty;
        return Math.max(40, Math.min(100, t));
    }

    public double bleedFactor(MedicalSettings s) {
        double f = tough ? s.toughBleedFactor : 1.0;
        if (hardy) f *= s.hardyBleedFactor;
        if (delicate) f *= s.delicateBleedFactor;
        return f;
    }

    /** Живучий чувствует боль слабее, Нежный — сильнее. */
    public double painFactor(MedicalSettings s) {
        double f = 1.0;
        if (hardy) f *= s.hardyPainFactor;
        if (delicate) f *= s.delicatePainFactor;
        return f;
    }

    /** Урон по частям тела: Крепкий — меньше, Хрупкий — больше. */
    public double damageFactor(MedicalSettings s) {
        double f = 1.0;
        if (tough) f *= s.toughDamageFactor;
        if (fragile) f *= s.fragileDamageFactor;
        return f;
    }

    public double knockdownFactor(MedicalSettings s) {
        return tough ? s.toughKnockdownFactor : 1.0;
    }

    public double fractureFactor(MedicalSettings s) {
        return fragile ? s.fragileFractureFactor : 1.0;
    }

    /** Рабочая рука. */
    public BodyPart.Side workingSide() {
        return leftHanded ? BodyPart.Side.LEFT : BodyPart.Side.RIGHT;
    }
}
