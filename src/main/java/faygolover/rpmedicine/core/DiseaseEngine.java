package faygolover.rpmedicine.core;

import java.util.Optional;
import java.util.random.RandomGenerator;

/**
 * Движки болезней по группам (docs/18_diseases.md). Болезнь не пишет значения тела напрямую, а добавляет сдвиги
 * ({@link MedicalState#dsTemp} и др.) — физиология подтягивает остальные параметры к ним сама. Исключения —
 * одноразовые команды-псевдонимы (ALIAS) к уже существующим состояниям.
 */
final class DiseaseEngine {
    private DiseaseEngine() {}

    /** Курс инфекции: пик тяжести и часы RP на рост, пик и спад. */
    record Spec(double peak, double growH, double plateauH, double declineH) {}

    static Spec spec(String id) {
        return switch (id) {
            case "cold" -> new Spec(40, 8, 12, 16);
            case "flu" -> new Spec(70, 16, 28, 36);
            case "pneumonia" -> new Spec(80, 24, 36, 48);
            case "tetanus" -> new Spec(95, 24, 48, 48);
            case "appendicitis" -> new Spec(100, 6, 0, 0);
            case "peritonitis" -> new Spec(100, 4, 0, 0);
            default -> new Spec(50, 8, 12, 16);
        };
    }

    // ------------------------------------------------------------------ псевдонимы (ALIAS)

    /** Одноразово поставить существующее состояние тела. {@code level} 0–100. */
    static void apply(MedicalState m, String id, double level, MedicalSettings s) {
        double l = level / 100.0;
        if (id.startsWith("addiction_")) {
            Optional<Substance> x = Substance.byId(id.substring("addiction_".length()));
            if (x.isPresent()) {
                int i = x.get().ordinal();
                m.dependence |= x.get().bit();
                m.tolerance[i] = Math.max(m.tolerance[i], level);
                m.sinceDose[i] = 0;
            }
            return;
        }
        switch (id) {
            case "sepsis" -> m.sepsis = level;
            case "wound_infection" -> infectWorstWound(m, level, s);
            case "cyanide" -> m.cyanideSeconds = Math.max(m.cyanideSeconds, 0);
            case "spoiled_blood" -> Infections.spoiledBlood(m, s);
            case "overdose" -> m.morphineOverdoseSeconds = Math.max(m.morphineOverdoseSeconds, 60 + 240 * l);
            case "intoxication" -> m.intoxication = level;
            case "seizure" -> m.seizureSeconds = Math.max(m.seizureSeconds, s.seizureSeconds * Math.max(0.2, l));
            case "asthma_attack" -> m.asthmaAttackSeconds = Math.max(m.asthmaAttackSeconds, 30 + 150 * l);
            case "kidney_colic" -> {
                m.painSpike(s.kidneyAttackPain * Math.max(0.3, l), 40);
                m.hematuriaSeconds = Math.max(m.hematuriaSeconds, 1800);
            }
            case "transfusion_reaction" -> m.transfusionReactionSeconds = Math.max(m.transfusionReactionSeconds, 60 + 240 * l);
            case "fibrillation" -> {
                m.heart = MedicalState.Heart.FIBRILLATION;
                m.fibrillationSeconds = 0;
            }
            case "faint" -> m.faintSeconds = Math.max(m.faintSeconds, 10 + 50 * l);
            case "concussion" -> m.concussion = level;
            case "pain_shock" -> {
                m.painShock = true;
                m.acutePain = Math.max(m.acutePain, 95);
                m.acutePainSeconds = Math.max(m.acutePainSeconds, 30);
            }
            default -> { }
        }
    }

    /** Заражение самой тяжёлой раны; без ран — небольшой порез на животе, иначе заражать нечего. */
    private static void infectWorstWound(MedicalState m, double level, MedicalSettings s) {
        Wound worst = null;
        for (BodyPartState ps : m.parts)
            for (Wound w : ps.wounds) if (worst == null || w.severity > worst.severity) worst = w;
        if (worst == null) {
            worst = new Wound(WoundType.CUT, 15);
            m.part(BodyPart.ABDOMEN).wounds.add(worst);
        }
        worst.infectionStage = Wound.Infection.INFECTED;
        worst.wasInfected = true;
        worst.infection = Math.max(worst.infection, level);
    }

    /** Болезнь закончилась или снята: убрать то, что она держала в других полях. */
    static void ended(MedicalState m, String id) {
        int i = NutritionConditions.index(id);
        if (i >= 0) {
            m.condFloor[i] = 0;
            // Мода питания нет — некому пересчитать последствие, снимаем сами; с модом оно пересчитается за секунду.
            if (!m.nutritionKnown) m.cond[i] = 0;
        }
    }

    // ------------------------------------------------------------------ шаг записи

    /** Один шаг записи. false — болезнь закончилась, запись убрать. */
    static boolean step(MedicalState m, Diseases.Case c, StepInput in, MedicalSettings s) {
        Diseases.Disease d = Diseases.find(c.id);
        if (d == null) return false;
        return switch (d.mode()) {
            case RAMP -> stepRamp(m, c, in, s, d);
            case COURSE -> switch (c.id) {
                case "appendicitis" -> stepAppendicitis(m, c, in, s);
                case "peritonitis" -> stepPeritonitis(m, c, in, s);
                default -> stepInfection(m, c, in, s);
            };
            case EPISODE -> c.id.equals("anaphylaxis") ? stepAnaphylaxis(m, c, in, s) : stepMigraine(m, c, in, s);
            case ALIAS -> false;
        };
    }

    private static double hours(double seconds) {
        return seconds / 3600.0;
    }

    private static boolean has(MedicalState m, DrugEffect e) {
        return m.effect(e) > 0;
    }

    // ---- A, D (еда), G: рост до цели, затем держится и проходит

    /** Часы RP, которые держится цель, прежде чем болезнь пойдёт на спад. */
    private static double holdHours(String id, MedicalSettings s) {
        return switch (id) {
            case "hypothermia", "heatstroke" -> 2;
            case "fever", "glycemia", "hypoglycemia" -> 1;
            case "hypoxia" -> 0.5;
            case "food_poisoning" -> 0;
            default -> 0; // A: спад сразу по diseaseAlimentaryHours
        };
    }

    private static boolean stepRamp(MedicalState m, Diseases.Case c, StepInput in, MedicalSettings s, Diseases.Disease d) {
        if (c.rampSeconds > 0) {
            c.rampSeconds = Math.max(0, c.rampSeconds - in.dt);
            c.level = c.rampSeconds <= 0 ? c.target : Math.min(c.target, c.level + c.target * in.dt / (c.rampSeconds + in.dt));
        } else {
            double dtRp = in.bodyDt();
            c.elapsedSeconds += dtRp;
            double hold = holdHours(c.id, s) * 3600.0;
            if (c.elapsedSeconds > hold) c.level -= declinePerSecond(m, c, s) * dtRp;
        }
        if (c.level <= 0) return false;
        effectsRamp(m, c, in, s);
        return true;
    }

    /** Скорость спада, пунктов тяжести в RP-секунду. Лечение (кислород, капельница, кровь, антибиотик) ускоряет. */
    private static double declinePerSecond(MedicalState m, Diseases.Case c, MedicalSettings s) {
        double hours = switch (d(c.id)) {
            case A -> s.diseaseAlimentaryHours;
            case D -> 5;
            default -> 3;
        };
        double rate = c.target / (hours * 3600.0);
        boolean relief = switch (c.id) {
            case "hypoxia" -> m.onOxygen || m.intubated;
            case "dehydration", "food_poisoning" -> m.salineDripRemaining > 0 || m.saline > 0;
            case "anemia" -> m.bloodDripRemaining > 0;
            default -> false;
        };
        return relief ? rate * 4 : rate;
    }

    private static Diseases.Group d(String id) {
        Diseases.Disease x = Diseases.find(id);
        return x == null ? Diseases.Group.A : x.group();
    }

    private static void effectsRamp(MedicalState m, Diseases.Case c, StepInput in, MedicalSettings s) {
        double l = c.level / 100.0;
        double dt = in.dt;
        RandomGenerator rnd = in.random;
        int cond = NutritionConditions.index(c.id);
        if (cond >= 0) {
            m.condFloor[cond] = Math.max(m.condFloor[cond], l);
            NutritionConditions.set(m, cond, Math.max(m.cond[cond], l), s);
            return;
        }
        switch (c.id) {
            case "anemia" -> {
                m.dsSpo2Drop += 10 * l;
                m.dsHr += 25 * l;
                m.dsHeal *= 1 - 0.3 * l;
                if (l > 0.8 && rnd != null && rnd.nextDouble() < dt / 600.0) m.faintSeconds = Math.max(m.faintSeconds, 15);
            }
            case "dehydration" -> {
                m.dsPressure -= 25 * l;
                m.dsHr += 30 * l;
                m.thirst = Math.min(m.thirst, 100 - c.level);
                if (l > 0.85 && rnd != null && rnd.nextDouble() < dt / 300.0) m.faintSeconds = Math.max(m.faintSeconds, 20);
            }
            case "food_poisoning" -> {
                double cleared = clearance(m, s) * (m.salineDripRemaining > 0 || m.saline > 0 ? 2 : 1);
                c.level -= 100.0 / (6 * 3600.0) * cleared * in.bodyDt();
                if (l > 0.1) m.nauseaSeconds = Math.max(m.nauseaSeconds, 10);
                m.dsTemp += 0.8 * l;
                m.thirst = Math.min(m.thirst, 100 - 60 * l);
                m.dsPressure -= 8 * l;
            }
            case "hypothermia" -> {
                m.dsTemp -= 6 * l;
                if (l > 0.5) m.dizzySeconds = Math.max(m.dizzySeconds, 5);
            }
            case "heatstroke" -> {
                m.dsTemp += 4.5 * l;
                if (l > 0.5) m.dizzySeconds = Math.max(m.dizzySeconds, 5);
                if (l > 0.85 && rnd != null && rnd.nextDouble() < dt / 120.0) m.faintSeconds = Math.max(m.faintSeconds, 20);
            }
            case "fever" -> m.dsTemp += 3 * l;
            case "hypoxia" -> m.dsSpo2Drop += 60 * l;
            case "glycemia" -> m.bloodSugar = Math.max(m.bloodSugar, Metabolism.NORMAL_SUGAR + (35 - Metabolism.NORMAL_SUGAR) * l);
            case "hypoglycemia" -> m.bloodSugar = Math.min(m.bloodSugar, Metabolism.NORMAL_SUGAR - (Metabolism.NORMAL_SUGAR - 1.5) * l);
            default -> { }
        }
    }

    /** Как хорошо печень и почки выводят яд: 1 — здоровые, не меньше 0,1. */
    private static double clearance(MedicalState m, MedicalSettings s) {
        double worst = Math.max(m.organ(Organ.LIVER), m.organ(Organ.KIDNEYS));
        return Math.max(0.1, 1 - worst / 100.0);
    }

    // ---- B: инфекции с курсом

    private static boolean stepInfection(MedicalState m, Diseases.Case c, StepInput in, MedicalSettings s) {
        Spec sp = spec(c.id);
        double scale = Math.max(0.01, s.diseaseCourseScale);
        boolean lethal = c.id.equals("tetanus");
        double antibiotic = m.effect(DrugEffect.ANTIBIOTIC);
        double growS = sp.growH() * 3600 * scale, plateauS = sp.plateauH() * 3600 * scale, declineS = sp.declineH() * 3600 * scale;
        double before = c.elapsedSeconds;
        double speed = 1;
        // Антибиотик ускоряет курс пневмонии и столбняка; при столбняке до пика (окно лечения) — сразу к спаду.
        if (c.id.equals("pneumonia") || lethal) speed += Math.min(3, antibiotic / 10.0);
        if (lethal && antibiotic > 0 && before < growS) c.elapsedSeconds = growS + plateauS;
        c.elapsedSeconds += in.bodyDt() * speed;
        double t = c.elapsedSeconds;
        // Осложнение: на выходе на пик простуда и грипп могут перейти в пневмонию.
        if (before < growS && t >= growS && (c.id.equals("cold") || c.id.equals("flu")) && in.random != null
                && !m.diseases.containsKey("pneumonia") && in.random.nextDouble() < s.diseaseComplicationChance) {
            m.diseases.put("pneumonia", newCourse("pneumonia", 0));
        }
        if (t >= growS + plateauS + declineS) return false;
        if (t < growS) c.level = sp.peak() * t / growS;
        else if (t < growS + plateauS) c.level = sp.peak();
        else c.level = sp.peak() * (1 - (t - growS - plateauS) / declineS);
        double l = c.level / 100.0;
        switch (c.id) {
            case "cold" -> {
                m.dsTemp += 2.0 * l;
                m.dsHeal *= 1 - 0.1 * l;
            }
            case "flu" -> {
                m.dsTemp += 2.7 * l;
                m.dsHr += 15 * l;
                m.dsHeal *= 1 - 0.25 * l;
            }
            case "pneumonia" -> {
                m.dsSpo2Drop += 18 * l;
                m.dsTemp += 2.0 * l;
                m.dsRr += 10 * l;
                m.dsHr += 20 * l;
            }
            case "tetanus" -> {
                m.dsRr += 4 * l;
                m.dsTemp += 0.6 * l;
                if (l > 0.5 && m.seizureSeconds <= 0 && in.random != null && in.random.nextDouble() < l * 6.0 * in.bodyDt() / 3600.0)
                    m.seizureSeconds = s.seizureSeconds;
                // Окно лечения закрыто, на пике без лечения — мозг гибнет до смерти.
                if (t >= growS && t < growS + plateauS) {
                    m.dsSpo2Drop += 20 * l;
                    m.brain = Math.max(0, m.brain - l * s.diseaseLethalBrainPerHour * in.bodyDt() / 3600.0);
                }
            }
            default -> { }
        }
        return true;
    }

    private static Diseases.Case newCourse(String id, double delay) {
        Diseases.Case c = new Diseases.Case(id, delay, 0);
        c.target = spec(id).peak();
        return c;
    }

    // ---- C: очаговые

    /** Живот вскрыт на операции — очаг убран (аппендикс удалён, брюшная полость промыта). */
    private static boolean abdomenOperated(MedicalState m) {
        return m.part(BodyPart.ABDOMEN).surgery != BodyPartState.SurgeryStage.NONE;
    }

    private static boolean stepAppendicitis(MedicalState m, Diseases.Case c, StepInput in, MedicalSettings s) {
        if (abdomenOperated(m)) return false;
        Spec sp = spec(c.id);
        double scale = Math.max(0.01, s.diseaseCourseScale);
        double slow = 1 + Math.min(3, m.effect(DrugEffect.ANTIBIOTIC) / 10.0);
        double dtRp = in.bodyDt() / slow;
        c.elapsedSeconds += dtRp;
        double growS = sp.growH() * 3600 * scale;
        c.level = Math.min(100, 100 * c.elapsedSeconds / growS);
        double l = c.level / 100.0;
        m.painSpike(15 + 45 * l, 3);
        m.dsTemp += 1.5 * l;
        if (l > 0.3) m.nauseaSeconds = Math.max(m.nauseaSeconds, 5);
        if (c.elapsedSeconds >= growS + s.appendicitisRuptureHours * 3600 * scale) {
            m.diseases.put("peritonitis", newCourse("peritonitis", 0));
            return false;
        }
        return true;
    }

    private static boolean stepPeritonitis(MedicalState m, Diseases.Case c, StepInput in, MedicalSettings s) {
        if (abdomenOperated(m)) return false;
        double scale = Math.max(0.01, s.diseaseCourseScale);
        double dtRp = in.bodyDt();
        c.elapsedSeconds += dtRp;
        c.level = Math.min(100, 100 * c.elapsedSeconds / (spec(c.id).growH() * 3600 * scale));
        double l = c.level / 100.0;
        m.painSpike(30 + 50 * l, 3);
        m.dsTemp += 2.0 * l;
        m.dsPressure -= 15 * l;
        m.dsHr += 25 * l;
        // Заражение крови: сепсис растёт, антибиотик сдерживает; дальше — обычный сепсис, лечится как сейчас.
        double hold = Math.max(0, 1 - m.effect(DrugEffect.ANTIBIOTIC) / 10.0);
        m.sepsis = Math.min(100, m.sepsis + 25 * l * hold * dtRp / 3600.0);
        return true;
    }

    // ---- F: приступы

    private static boolean stepMigraine(MedicalState m, Diseases.Case c, StepInput in, MedicalSettings s) {
        double l = c.level / 100.0;
        double relief = has(m, DrugEffect.ANALGESIA) || m.painkillerSeconds > 0 ? 4 : 1;
        c.level -= c.target / (3 * 3600.0 * Math.max(0.01, s.diseaseCourseScale)) * in.bodyDt() * relief;
        if (c.level <= 0) return false;
        m.painSpike(10 + 40 * l, 3);
        if (l > 0.5) m.nauseaSeconds = Math.max(m.nauseaSeconds, 5);
        return true;
    }

    private static boolean stepAnaphylaxis(MedicalState m, Diseases.Case c, StepInput in, MedicalSettings s) {
        boolean adrenaline = m.adrenalineSeconds > 0 || m.adrenalineInjectionSeconds > 0;
        if (adrenaline) c.level -= 100.0 / 120.0 * in.dt;
        else c.level = Math.min(100, c.level + 100.0 / 600.0 * in.dt);
        if (c.level <= 0) return false;
        double l = c.level / 100.0;
        m.dsPressure -= 40 * l;
        m.dsSpo2Drop += 25 * l;
        m.dsRr += 10 * l;
        m.dsHr += 40 * l;
        if (l > 0.7) m.faintSeconds = Math.max(m.faintSeconds, 5);
        if (c.level >= 100 && !adrenaline) {
            c.elapsedSeconds += in.dt;
            if (c.elapsedSeconds > 300) m.brain = Math.max(0, m.brain - s.diseaseLethalBrainPerHour * in.dt / 3600.0 * 4);
        }
        return true;
    }

    // ------------------------------------------------------------------ естественные триггеры

    /** Редкие естественные начала болезней. Шансы — в настройках, на RP-часы; не больше одного запуска за шаг. */
    static void natural(MedicalState m, StepInput in, MedicalSettings s) {
        RandomGenerator r = in.random;
        if (r == null || m.down == MedicalState.Down.CLINICAL) return;
        double k = s.diseaseNaturalScale * in.bodyDt() / 3600.0;
        if (k <= 0) return;
        // Простуда: сильный холод от LSO (сдвиг температуры среды ниже −2 °C).
        if (in.ambientTempShift <= -2 && !m.diseases.containsKey("cold") && !m.diseases.containsKey("flu")
                && r.nextDouble() < s.naturalColdPerHour * k * Math.min(3, -in.ambientTempShift / 2.0)) {
            m.diseases.put("cold", newCourse("cold", 600 + r.nextInt(1200)));
            return;
        }
        if (!m.diseases.containsKey("appendicitis") && !m.diseases.containsKey("peritonitis") && !abdomenOperated(m)
                && r.nextDouble() < s.naturalAppendicitisPerHour * k) {
            m.diseases.put("appendicitis", newCourse("appendicitis", 0));
            return;
        }
        if (!m.diseases.containsKey("tetanus") && r.nextDouble() < s.naturalTetanusPerHour * k && dirtyInfectedWound(m)) {
            m.diseases.put("tetanus", newCourse("tetanus", 3600 + r.nextInt(3600)));
            return;
        }
        boolean stressed = m.stressHeartRate > 10 || m.cond[NutritionConditions.PRESSURE] > 0;
        if (stressed && !m.diseases.containsKey("migraine") && r.nextDouble() < s.naturalMigrainePerHour * k) {
            Diseases.Case c = new Diseases.Case("migraine", 0, 60 + r.nextInt(40));
            m.diseases.put("migraine", c);
        }
    }

    /** Заражённая колотая, резаная или огнестрельная рана — вход для столбняка. */
    private static boolean dirtyInfectedWound(MedicalState m) {
        for (BodyPartState ps : m.parts)
            for (Wound w : ps.wounds)
                if (w.infectionStage == Wound.Infection.INFECTED
                        && (w.type == WoundType.STAB || w.type == WoundType.CUT || w.type == WoundType.GUNSHOT || w.type == WoundType.SHRAPNEL))
                    return true;
        return false;
    }
}
