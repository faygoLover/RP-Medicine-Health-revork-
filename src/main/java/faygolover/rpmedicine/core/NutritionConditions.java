package faygolover.rpmedicine.core;

/**
 * Долгие последствия питания (0.7.0): их считает RP Culinary и шлёт через розетку тела Core
 * ({@code BodyProvider.condition}, тяжесть 0–1, 0 — прошло), а Medicine решает, что человек чувствует и что видно при
 * осмотре (RP Stamina Sports, docs/08). Здесь — только числа и физиология, без Minecraft.
 */
public final class NutritionConditions {
    private NutritionConditions() {}

    /** Порядок — индекс в {@link MedicalState#cond}; сохраняется по имени, порядок можно менять. */
    public static final int OVERFILL = 0, STOMACH = 1, OVERHYDRATION = 2, SCURVY = 3, KIDNEY = 4, PROTEIN = 5, PRESSURE = 6, COUNT = 7;
    public static final String[] NAMES = {"overfill", "stomach_injury", "overhydration", "scurvy", "kidney_stones",
            "protein_deficiency", "high_pressure"};

    /** Новое значение состояния. Травма желудка — разовый удар по ЖКТ (кишечник) при появлении. */
    public static void set(MedicalState m, int i, double severity, MedicalSettings s) {
        double sev = Math.max(m.condFloor[i], Math.max(0, Math.min(1, severity)));
        double prev = m.cond[i];
        m.cond[i] = sev;
        if (i == STOMACH && sev > 0 && prev <= 0 && m.hasOrgan(Organ.INTESTINES)) {
            int o = Organ.INTESTINES.ordinal();
            m.organs[o] = Math.min(100, m.organs[o] + s.stomachInjuryOrganDamage * sev);
            m.painSpike(s.stomachInjuryPain, 30);
            m.nauseaSeconds = Math.max(m.nauseaSeconds, 30);
        }
    }

    /** Боль части от состояний: живот — переполнение и камни, голова — перепой воды и давление. */
    static double pain(MedicalState m, BodyPart part, MedicalSettings s) {
        if (part == BodyPart.ABDOMEN) return m.cond[OVERFILL] * s.overfillPain + m.cond[KIDNEY] * s.kidneyStonePain;
        if (part == BodyPart.HEAD) {
            double h = m.cond[OVERHYDRATION];
            return (h >= 0.5 ? s.brainEdemaHeadache : h > 0 ? s.overhydrationHeadache : 0) + m.cond[PRESSURE] * s.highPressureHeadache;
        }
        return 0;
    }

    /** Шаг: отёк мозга, приступы камней, цинга открывает старые раны. */
    static void tick(MedicalState m, StepInput in, MedicalSettings s) {
        double dt = in.dt;
        double edema = m.cond[OVERHYDRATION];
        if (edema >= 0.5) {
            // Отёк мозга: мозг гибнет понемногу, иногда судороги.
            m.brain = Math.max(1, m.brain - (edema - 0.4) * s.brainEdemaLossPerSecond * dt);
            m.nauseaSeconds = Math.max(m.nauseaSeconds, 10);
            if (m.seizureSeconds <= 0 && in.random.nextDouble() < s.brainEdemaSeizurePerHour * dt / 3600.0) m.seizureSeconds = s.seizureSeconds;
        } else if (edema > 0) {
            m.nauseaSeconds = Math.max(m.nauseaSeconds, 5);
        }
        double kidney = m.cond[KIDNEY];
        if (kidney > 0 && in.random.nextDouble() < kidney * s.kidneyAttackPerHour * dt / 3600.0) {
            m.painSpike(s.kidneyAttackPain, 40);
            m.hematuriaSeconds = Math.max(m.hematuriaSeconds, 1800);
        }
        if (m.hematuriaSeconds > 0) m.hematuriaSeconds = Math.max(0, m.hematuriaSeconds - dt);
        // Тяжёлая цинга: зажившие раны открываются — свежая небольшая рана на руке или ноге.
        if (m.cond[SCURVY] >= 1 && in.random.nextDouble() < s.scurvyReopenPerHour * dt / 3600.0) {
            BodyPart.Zone[] limbs = {BodyPart.Zone.LEFT_ARM, BodyPart.Zone.RIGHT_ARM, BodyPart.Zone.LEFT_LEG, BodyPart.Zone.RIGHT_LEG};
            BodyPartState ps = m.part(Limbs.pick(limbs[in.random.nextInt(limbs.length)], in.random));
            if (!ps.missing) ps.wounds.add(new Wound(WoundType.CUT, s.scurvyReopenSeverity));
        }
    }

    /** Заживление: цинга — вдвое медленнее при полной тяжести, нехватка белка — ×0,7. */
    public static double healFactor(MedicalState m, MedicalSettings s) {
        double f = 1 - (1 - s.scurvyHealFactor) * m.cond[SCURVY];
        if (m.cond[PROTEIN] > 0) f *= s.proteinDeficiencyHealFactor;
        return f;
    }

    /** Цинга: синяки от слабых ударов — ушибы тяжелее. */
    public static double bruiseFactor(MedicalState m, MedicalSettings s) {
        return 1 + s.scurvyBruiseFactor * m.cond[SCURVY];
    }

    /** Давление выше, мм рт. ст. */
    public static double pressureShift(MedicalState m, MedicalSettings s) {
        return m.cond[PRESSURE] * s.highPressureShift;
    }

    public static int index(String name) {
        for (int i = 0; i < COUNT; i++) if (NAMES[i].equals(name)) return i;
        return -1;
    }
}
