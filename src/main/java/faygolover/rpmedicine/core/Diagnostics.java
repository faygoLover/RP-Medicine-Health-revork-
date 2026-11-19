package faygolover.rpmedicine.core;

import faygolover.rpmedicine.core.BodyPartState.Fracture;
import faygolover.rpmedicine.core.MedicalState.Heart;
import faygolover.rpmedicine.core.MedicalState.Pneumo;

import java.util.ArrayList;
import java.util.List;

/**
 * Диагностика второго этапа (ТЗ, п. 3): что показывают приборы. Словами — стетоскоп, сканер,
 * гемоанализатор; цифрами — термометр и лаборатория. Ключи слов: {@code rpmedicine.word.<k>}.
 */
public final class Diagnostics {
    private Diagnostics() {}

    /** Дыхание в стетоскоп. */
    public static String breathSound(MedicalState m) {
        if (m.respiratoryArrest || m.pulseless() || m.respRate <= 0) return "breath_none";
        if (m.pneumo != Pneumo.NONE) return "breath_one_side_weak";
        BodyPartState chest = m.part(BodyPart.CHEST);
        if (chest.internalBleed > 0 || chest.hasFracture() || m.organ(Organ.LUNGS) >= 50) return "breath_crackles";
        if (m.respRate < 10) return "breath_shallow";
        if (m.respRate > 24) return "breath_fast";
        return "breath_normal";
    }

    /** Сердце в стетоскоп. */
    public static String heartSound(MedicalState m) {
        return switch (m.heart) {
            case ARREST, PEA -> "heart_none";
            case FIBRILLATION -> "heart_irregular";
            case VT -> "heart_fast";
            case NORMAL -> m.organ(Organ.HEART) >= 30 ? "heart_uneven"
                    : m.heartRate > 100 ? "heart_fast" : m.heartRate < 55 ? "heart_slow" : "heart_normal";
        };
    }

    /** Термометр: температура с точностью 0,1 °C. */
    public static double temperature(MedicalState m) {
        return Math.round(m.bodyTemp * 10) / 10.0;
    }

    /** Портативный сканер по части тела: внутреннее кровотечение, инородные тела, перелом. */
    public static List<String> scanPart(MedicalState m, BodyPart part) {
        BodyPartState ps = m.part(part);
        List<String> out = new ArrayList<>();
        out.add(ps.internalBleed > 0 ? "scan_internal_bleeding" : "scan_no_internal");
        if (ps.bullets > 0) out.add("scan_bullets_" + Math.min(ps.bullets, 5));
        if (ps.fragments > 0) out.add("scan_fragments_" + Math.min(ps.fragments, 5));
        if (!ps.hasForeignBodies()) out.add("scan_no_foreign");
        if (ps.hasFracture()) out.add(part == BodyPart.CHEST ? "scan_rib_fracture" : ps.fracture == Fracture.OPEN ? "scan_fracture_open" : "scan_fracture_closed");
        else out.add("scan_no_fracture");
        if (ps.dislocated) out.add("scan_dislocation");
        if (ps.muscle == 3) out.add("scan_muscle_tear");
        // Органы части (третий этап): ушиб, повреждение, тяжёлое, нет органа.
        if (part.isTorso()) {
            boolean any = false;
            for (Organ o : Organ.VALUES) {
                if (o.part != part) continue;
                String w = organWord(m, o);
                if (w != null) {
                    out.add("scan_" + o.id + "_" + w);
                    any = true;
                }
            }
            if (!any) out.add("scan_organs_ok");
        }
        return out;
    }

    /** Состояние органа словом для сканера: null — цел. */
    static String organWord(MedicalState m, Organ o) {
        if (!m.hasOrgan(o)) return "missing";
        double v = m.organ(o);
        if (v <= 0.5) return null;
        if (v < 30) return "bruise";
        if (v < 70) return "damage";
        return "severe";
    }

    /** Гемоглобин словами по кислородной ёмкости крови. */
    public static String hemoglobinWord(MedicalState m, MedicalSettings s) {
        double cap = m.oxygenCapacity(s);
        if (cap >= 0.85) return "hb_normal";
        if (cap >= 0.6) return "hb_low";
        return "hb_very_low";
    }

    /** Признаки инфекции в крови: нет, местная, системная (сепсис). */
    public static String infectionWord(MedicalState m) {
        if (m.sepsis >= 10) return "infection_systemic";
        for (BodyPartState ps : m.parts) for (Wound w : ps.wounds) if (w.isInfected() && w.infection >= 20) return "infection_local";
        return "infection_none";
    }

    /** Полный анализ крови в лаборатории (цифрами). */
    /**
     * Лаборатория. Питание видно только здесь (как в Health & Disease): альбумин (белок, г/л, норма 35–50),
     * триглицериды (жиры, ммоль/л, норма 0,5–1,7), глюкоза (углеводы, у диабетика — сахар, ммоль/л, норма 3,9–6,1),
     * витамин B12 (витамины, пг/мл, норма 200–900).
     */
    public record Lab(BloodType bloodType, double hemoglobin, double leukocytes, boolean sepsis, double oxygenCapacity,
                      double alt, double creatinine, double troponin, double albumin, double triglycerides, double glucose, double b12) {}

    public static Lab lab(MedicalState m, MedicalSettings s) {
        double cap = m.oxygenCapacity(s);
        double hb = Math.round(140 * Math.min(1.1, cap));
        double maxInf = 0;
        for (BodyPartState ps : m.parts) for (Wound w : ps.wounds) if (w.isInfected()) maxInf = Math.max(maxInf, w.infection);
        double wbc = 6.5 + maxInf * 0.08 + m.sepsis * 0.15;
        // Органы (третий этап): печёночные пробы (АЛТ, ед/л), креатинин (мкмоль/л), тропонин (нг/л).
        double alt = Math.round(25 + m.organ(Organ.LIVER) * 15);
        double creat = Math.round(80 + m.organ(Organ.KIDNEYS) * 8);
        double trop = Math.round(5 + m.organ(Organ.HEART) * 20);
        double albumin = Math.round(Physiology.clamp(26 + m.nutrients[Nutrition.PROTEIN] * 0.27, 15, 60));
        double tg = Math.round(Physiology.clamp(0.3 + m.nutrients[Nutrition.FAT] * 0.022, 0.2, 5) * 10) / 10.0;
        // Сахар диабетика отличается от нормы — он и есть глюкоза; иначе глюкоза — по запасу углеводов.
        double glucose = Math.abs(m.bloodSugar - Metabolism.NORMAL_SUGAR) > 0.05 ? m.bloodSugar
                : Physiology.clamp(3.4 + m.nutrients[Nutrition.CARBS] * 0.03, 2.5, 8);
        glucose = Math.round(glucose * 10) / 10.0;
        double b12 = Math.round(Physiology.clamp(110 + m.nutrients[Nutrition.VITAMINS] * 7, 60, 1200));
        return new Lab(m.bloodType, hb, Math.round(wbc * 10) / 10.0, m.sepsis >= 10, cap, alt, creat, trop, albumin, tg, glucose, b12);
    }
}
