package faygolover.rpmedicine.core;

import faygolover.rpmedicine.core.BodyPartState.Fracture;
import faygolover.rpmedicine.core.MedicalState.Down;
import faygolover.rpmedicine.core.MedicalState.Heart;
import faygolover.rpmedicine.core.MedicalState.Pneumo;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Arrays;
import java.util.Locale;

/**
 * Что видно при осмотре (п. 6.3 и 7 ТЗ). Цифр нет: только строки-ключи перевода с детализацией по
 * уровню медицины осматривающего. Результат уходит клиенту — поэтому здесь отсекается всё, что
 * осматривающему знать не положено.
 */
public final class Examination {
    private Examination() {}

    /** Строка осмотра: ключ перевода {@code rpmedicine.exam.<key>} и целые аргументы. */
    public record Line(String key, int[] args) {
        public Line(String key) {
            this(key, new int[0]);
        }

        @Override
        public boolean equals(Object o) {
            return o instanceof Line l && l.key.equals(key) && Arrays.equals(l.args, args);
        }

        @Override
        public int hashCode() {
            return key.hashCode() * 31 + Arrays.hashCode(args);
        }
    }

    /** Осмотр части: цвет 0–4 (норма … критично) и строки. */
    public record PartView(BodyPart part, int color, List<Line> lines) {}

    public record View(List<PartView> parts, List<Line> general, int level) {
        @Override
        public boolean equals(Object o) {
            return o instanceof View v && v.level == level && v.parts.equals(parts) && v.general.equals(general);
        }

        @Override
        public int hashCode() {
            return Objects.hash(parts, general, level);
        }
    }

    public static int bleedClass(double mlPerMin, MedicalSettings s) {
        if (mlPerMin <= 1) return 0;
        if (mlPerMin <= s.slightBleedMax) return 1;
        if (mlPerMin <= s.moderateBleedMax) return 2;
        if (mlPerMin <= s.heavyBleedMax) return 3;
        return 4;
    }

    /** Цвет части 0–4 по тому, что видно глазами: целостность, кровь, перелом. */
    public static int partColor(MedicalState m, BodyPartState ps, MedicalSettings s) {
        // 5 — часть разрушена или её нет (серая).
        if (ps.isDestroyed(s) || ps.missing && Limbs.stumpHealed(ps)) return 5;
        int c = 0;
        // От максимума части: зажившая часть со шрамами — зелёная (П11).
        double integ = ps.relativeIntegrity();
        if (integ < 95) c = 1;
        if (integ < 70) c = 2;
        if (integ < 45) c = 3;
        if (integ < 20) c = 4;
        int b = bleedClass(Physiology.partExternalBleed(m, ps, s), s);
        if (b >= 4) c = Math.max(c, 4);
        else if (b == 3) c = Math.max(c, 3);
        else if (b == 2) c = Math.max(c, 2);
        else if (b == 1) c = Math.max(c, 1);
        if (ps.hasFracture()) c = Math.max(c, ps.fracture == Fracture.OPEN ? 3 : 2);
        if (ps.dislocated) c = Math.max(c, 2);
        // Мышцы (тренировки): боль — слегка подсвечена, растяжение и надрыв — заметно.
        if (ps.muscle == 1) c = Math.max(c, 1);
        else if (ps.muscle >= 2) c = Math.max(c, ps.muscle == 3 ? 3 : 2);
        return c;
    }

    /**
     * @param level уровень медицины осматривающего
     * @param self  осмотр себя: детализация не выше {@code selfViewMaxLevel}
     */
    public static View examine(MedicalState m, int level, boolean self, MedicalSettings s) {
        int lvl = self ? Math.min(level, s.selfViewMaxLevel) : level;
        List<PartView> parts = new ArrayList<>();
        for (BodyPartState ps : m.parts) parts.add(new PartView(ps.part, partColor(m, ps, s), partLines(m, ps, lvl, self, s)));
        return new View(parts, general(m, lvl, self, s), lvl);
    }

    /** Следующий шаг операции на раскрытой части: зажим, ретрактор, затем то, что внутри, и закрыть. */
    public static String nextSurgeryStep(MedicalState m, BodyPartState ps) {
        boolean head = ps.part == BodyPart.HEAD;
        return switch (ps.surgery) {
            case OPEN -> "clamp";
            case CLAMPED -> head ? (ps.skullClosed ? "close" : "trepan") : "retract";
            default -> {
                if (ps.arterial) yield "vessel";
                if (ps.hasForeignBodies()) yield "tweezers";
                if (ps.hasFracture() && !ps.fixated && ps.part.isLimb()) yield "osteosynthesis";
                if (ps.internalBleed > 0) yield "bleed_suture";
                if (ps.part == BodyPart.CHEST && m.pneumo != MedicalState.Pneumo.NONE) yield "drain";
                for (Organ o : Organ.VALUES) if (o.part == ps.part && m.organs[o.ordinal()] > 0) yield "organ_suture";
                yield head ? "skull_back" : "close";
            }
        };
    }

    static List<Line> partLines(MedicalState m, BodyPartState ps, int lvl, boolean self, MedicalSettings s) {
        List<Line> out = new ArrayList<>();
        // Операция — первой строкой, следующий шаг сразу под ней: в конце длинного списка его не находили (замечание живого теста 20).
        if (ps.surgery != BodyPartState.SurgeryStage.NONE) {
            String stage = ps.part == BodyPart.HEAD && ps.surgery == BodyPartState.SurgeryStage.RETRACTED ? "skull_open"
                    : ps.surgery.name().toLowerCase(Locale.ROOT);
            out.add(new Line("surgery_" + stage, new int[]{(int) (ps.surgeryOpenSeconds / 60)}));
            // Опытный медик видит, какой шаг операции следующий (замечание 74).
            if (lvl >= 6) out.add(new Line("next_step_" + nextSurgeryStep(m, ps)));
        }
        if (ps.missing) {
            out.add(new Line(Limbs.stumpHealed(ps) ? "stump_healed" : "stump"));
            if (ps.prosthesis != BodyPartState.Prosthesis.NONE)
                out.add(new Line("prosthesis_" + ps.prosthesis.name().toLowerCase(Locale.ROOT)));
        }
        if (ps.necrosis > 0 && !ps.missing) {
            if (lvl >= 4) out.add(new Line(Limbs.irreversible(ps, s) ? "necrosis_irreversible" : "necrosis_reversible", new int[]{(int) ps.necrosis}));
            else if (lvl >= 2) out.add(new Line("necrosis"));
            else out.add(new Line("skin_black"));
        }
        for (Wound w : ps.wounds) {
            if (lvl <= 0) {
                out.add(new Line(noviceWound(w)));
            } else if (lvl == 1) {
                out.add(new Line("wound_type", new int[]{w.type.ordinal()}));
            } else {
                out.add(new Line("wound_typed_severity", new int[]{w.type.ordinal(), severityWord(w.severity)}));
            }
            channelLines(out, ps, w, lvl);
            if (w.type == WoundType.BURN && lvl >= 1) out.add(new Line("burn_degree", new int[]{w.burnDegree(s)}));
            if (w.type == WoundType.FROSTBITE && lvl >= 1) out.add(new Line("frostbite_degree", new int[]{w.burnDegree(s)}));
            // Признаки инфекции раны — с уровня 4 (второй этап, п. 3).
            if (w.isInfected() && lvl >= 4) out.add(new Line(w.infection >= 60 ? "wound_pus" : "wound_inflamed"));
            if (w.isDressed()) {
                // Качество повязки видно с уровня 2; промокает ли — видно всем.
                int q = lvl >= 2 ? (w.dressingQuality >= 0.85 ? 0 : w.dressingQuality >= 0.6 ? 1 : 2) : 0;
                out.add(new Line("dressing_" + w.dressing.id + (q > 0 ? "_q" : ""), new int[]{q}));
                double under = Physiology.isUnderTourniquet(m, ps.part) ? 0 : w.bleed(s);
                int uc = bleedClass(under, s);
                if (uc > 0) out.add(lvl <= 0 ? new Line("dressing_soaking") : new Line("dressing_seeping", new int[]{uc}));
            }
            if (w.sutured) out.add(new Line(w.weakSuture() && lvl >= 3 ? "suture_weak" : "sutured"));
        }
        double bleed = Physiology.partExternalBleed(m, ps, s);
        int bc = bleedClass(bleed, s);
        boolean arterial = ps.arterial && !Physiology.isUnderTourniquet(m, ps.part);
        if (arterial) bc = 4;
        if (bc > 0) {
            // Детализация по уровню: 0 — «кровит», 1–2 — сила, 3 — ещё и вид, 4+ — и мл/мин.
            if (lvl <= 0) out.add(new Line(bc >= 3 ? "bleeding_heavy" : "bleeding"));
            else if (lvl <= 2) out.add(new Line("bleeding_class_" + bc));
            else {
                int kind = arterial ? 2 : bc >= 2 ? 1 : 0;
                out.add(new Line("bleeding_kind", new int[]{bc, kind}));
                if (lvl >= 4) out.add(new Line("bleeding_rate", new int[]{(int) Math.round(bleed)}));
            }
        }
        if (ps.hasFracture()) {
            if (lvl <= 0) out.add(new Line("broken"));
            else if (ps.part == BodyPart.CHEST) out.add(new Line(lvl >= 2 ? "fracture_ribs" : "chest_pain_breathing"));
            else out.add(new Line(ps.fracture == Fracture.OPEN ? "fracture_open" : "fracture_closed"));
            if (ps.splint) out.add(new Line("splint"));
        }
        if (ps.hasTourniquet()) {
            out.add(new Line(ps.tourniquet == BodyPartState.Tourniquet.ESMARCH ? "esmarch" : "tourniquet",
                    new int[]{(int) (ps.tourniquetSeconds / 60)}));
        }
        if (ps.part == BodyPart.HEAD && m.neckTourniquet != BodyPartState.Tourniquet.NONE)
            out.add(new Line("neck_tourniquet", new int[]{(int) (m.neckTourniquetSeconds / 60)}));
        if (ps.ischemia > 20 && lvl >= 1) out.add(new Line("ischemia"));
        // Вывих видно с уровня 4; ниже — просто «сустав деформирован».
        if (ps.dislocated) {
            if (lvl >= 4) out.add(new Line("dislocation_" + ps.part.kind.name().toLowerCase(Locale.ROOT)));
            else if (lvl >= 1) out.add(new Line("joint_deformed"));
            else out.add(new Line("broken"));
        }
        // Мышцы: что именно — чем опытнее медик, тем точнее.
        if (ps.muscle > 0) {
            if (ps.muscle == 1) out.add(new Line(lvl >= 1 ? "muscle_sore" : "muscle_hurts"));
            else if (lvl >= (ps.muscle == 3 ? 5 : 3)) out.add(new Line(ps.muscle == 3 ? "muscle_tear" : "muscle_strain"));
            else out.add(new Line(lvl >= 1 ? "muscle_injured" : "muscle_hurts"));
        }
        // Отторжение пересаженного органа видно анализами и врачу опытному.
        if (lvl >= 6) for (Organ o : Organ.VALUES)
            if (o.part == ps.part && (m.organRejection & o.bit()) != 0) out.add(new Line("organ_rejection", new int[]{o.ordinal()}));
        if (ps.fixated && ps.hasFracture() && lvl >= 1) out.add(new Line("fixated"));
        if (ps.occlusive) out.add(new Line("occlusive"));
        if (ps.localAnesthesiaSeconds > 0 && lvl >= 1) out.add(new Line("local_anesthesia"));
        if (lvl >= 2 && ps.internalBleed > 0) out.add(new Line("suspect_internal"));
        if (lvl >= 2 && ps.part == BodyPart.CHEST && m.pneumo != Pneumo.NONE) out.add(new Line("suspect_pneumothorax"));
        // С уровня 3 — точно, сколько пуль и осколков (запрос 26.11).
        if (lvl >= 3 && ps.hasForeignBodies()) {
            if (ps.bullets > 0) out.add(new Line("bullet_inside", new int[]{ps.bullets}));
            if (ps.fragments > 0) out.add(new Line("fragments_inside", new int[]{ps.fragments}));
        }
        // Шрамы и следы травм (П11): видно всем; опытный медик понимает, что было.
        int mark = Scars.mark(ps, s);
        if (mark > 0) {
            out.add(new Line(lvl >= 2 ? (mark == 3 ? "scars_heavy" : mark == 2 ? "scars_many" : "scars_few") : "scars"));
            if (lvl >= 4 && ps.fracturesHealed > 0) out.add(new Line("old_fracture", new int[]{ps.fracturesHealed}));
            if (lvl >= 4 && ps.dislocations > 0) out.add(new Line("old_dislocation", new int[]{ps.dislocations}));
        }
        return out;
    }

    /**
     * Новичок видит отверстия, а не тип раны (запрос 26.11): огнестрел — «одна рана» или «две раны», осколки —
     * «посечён осколками». Рана без данных об отверстиях (до 0.15.1) — просто «рана».
     */
    static String noviceWound(Wound w) {
        if (w.type == WoundType.SHRAPNEL) return "wound_shrapnel";
        if (w.type != WoundType.GUNSHOT || w.entries <= 0) return "wound";
        int h = w.holes();
        return h <= 1 ? "wound_holes_1" : h == 2 ? "wound_holes_2" : "wound_holes_many";
    }

    /**
     * Навылет или слепое (запрос 26.11). Огнестрел: с уровня 1 — «прошла навылет» или «выходного нет, пуля, похоже,
     * внутри» (пулю достали — не пишется); осколки: с уровня 2 — «осколки, похоже, остались» или «поверхностно».
     * С уровня 3 точное число — строкой части ({@code bullet_inside}, {@code fragments_inside}).
     */
    static void channelLines(List<Line> out, BodyPartState ps, Wound w, int lvl) {
        if (w.entries <= 0 || lvl <= 0) return;
        if (w.type == WoundType.GUNSHOT) {
            if (w.exits > 0) out.add(new Line("shot_through"));
            if (w.exits < w.entries && ps.bullets > 0 && lvl < 3) out.add(new Line("shot_blind"));
        } else if (w.type == WoundType.SHRAPNEL && lvl == 2) {
            out.add(new Line(ps.fragments > 0 ? "fragments_likely" : "fragments_superficial"));
        }
    }

    /** Тяжесть словами 0–3: лёгкая, средняя, тяжёлая, критическая. */
    public static int severityWord(double severity) {
        if (severity < 15) return 0;
        if (severity < 35) return 1;
        if (severity < 60) return 2;
        return 3;
    }

    static List<Line> general(MedicalState m, int lvl, boolean self, MedicalSettings s) {
        List<Line> out = new ArrayList<>();
        if (Nutrition.poorAppetite(m, s) && lvl >= 1) out.add(new Line("poor_appetite"));
        // Питание: истощение видно.
        if (Nutrition.anyLow(m, s) && lvl >= 1) out.add(new Line(Nutrition.low(m, Nutrition.PROTEIN, s) ? "malnourished" : "undernourished"));
        // Алкоголь и ломка (п. 9).
        if (m.intoxication > 10) out.add(new Line(m.intoxication > 40 ? "drunk" : "smells_alcohol"));
        for (Substance x : Substance.VALUES) {
            if (!Substances.withdrawal(m, x, s)) continue;
            out.add(lvl >= 3 ? new Line("withdrawal", new int[]{x.ordinal()})
                    : new Line(s.withdrawalTremor[x.ordinal()] > 0 ? "withdrawal_signs" : "withdrawal_signs_mild"));
            break;
        }
        if (m.seizureSeconds > 0) out.add(new Line("seizure"));
        if (m.panicSeconds > 0) out.add(new Line("panicking"));
        // Последствия питания (RP Culinary): чем опытнее медик, тем точнее.
        double over = m.cond[NutritionConditions.OVERFILL];
        if (over > 0 && lvl >= 3) out.add(new Line(lvl >= 5 ? (over >= 0.6 ? "overfilled_vomit" : "overfilled") : "bloated"));
        double water = m.cond[NutritionConditions.OVERHYDRATION];
        if (water > 0 && lvl >= 5) out.add(new Line(water >= 0.5 && lvl >= 7 ? "brain_edema_risk" : "overhydrated"));
        if (m.cond[NutritionConditions.SCURVY] > 0 && lvl >= 4) out.add(new Line(lvl >= 7 ? "scurvy" : "gums_bleeding"));
        if (m.cond[NutritionConditions.KIDNEY] > 0 && lvl >= 6) out.add(new Line("kidney_stones"));
        if (m.hematuriaSeconds > 0 && lvl >= 4) out.add(new Line("hematuria"));
        if (m.cond[NutritionConditions.PROTEIN] > 0 && lvl >= 5) out.add(new Line("protein_exhausted"));
        // Приступ астмы: хрипы и одышка видно всем, что это астма — с уровня 3.
        if (m.asthmaAttackSeconds > 0) out.add(new Line(lvl >= 3 ? "asthma_attack" : "wheezing"));
        // Сахар (диабет): холодный пот при низком, запах ацетона при высоком.
        if (m.bloodSugar < s.sugarLow) out.add(new Line("cold_sweat"));
        if (m.bloodSugar > s.sugarHigh && lvl >= 3) out.add(new Line("acetone_breath"));
        // Сознание
        if (!self) {
            int cons = m.down == Down.CLINICAL ? 3 : m.down != Down.NONE ? 2 : m.consciousness < s.dazedConsciousness ? 1 : 0;
            out.add(new Line("consciousness", new int[]{cons}));
        }
        // Цвет кожи: бледность от кровопотери, синюшность от гипоксии.
        double loss = 1 - m.bloodFraction(s);
        int skin = 0;
        if (loss >= 0.15) skin = 1;
        if (loss >= 0.30) skin = 2;
        if (m.spo2 < 85 || m.pulseless()) skin = 3;
        if (!self) out.add(new Line("skin", new int[]{skin}));
        // Кровопотеря отдельной строкой, синюшность её не перекрывает; точность — по навыку (новичок видит только кожу).
        if (!self) {
            Line bl = bloodLossLine(m, lvl, s);
            if (bl != null) out.add(bl);
        }
        // Дыхание: есть/нет видно всем, частоту — на ощупь с уровня 3.
        boolean breathing = !m.respiratoryArrest && m.beating() && m.respRate > 0;
        if (!self) {
            if (!breathing) out.add(new Line("breathing_none"));
            else if (lvl >= 3) out.add(new Line("breathing_rate", new int[]{rateWord(m.respRate, 10, 22)}));
            else out.add(new Line("breathing_present"));
        }
        // Пульс на ощупь — с уровня 3.
        if (!self && lvl >= 3) {
            if (m.pulseless() || m.pressure < 50) out.add(new Line("pulse_none"));
            else out.add(new Line("pulse", new int[]{rateWord(m.heartRate, 55, 100), m.pressure < 85 ? 1 : 0}));
        }
        // Капельница видна всем; жар на ощупь — с уровня 4 (второй этап).
        if (m.intubated) out.add(new Line("intubated"));
        if (m.onOxygen) out.add(new Line("on_oxygen"));
        // Телосложение видно всем (полный, худой, мускулистый); цифры ИМТ — с уровня 4.
        String build = Body.buildWord(m);
        if (build != null) out.add(new Line(build));
        if (lvl >= 4 && !self) out.add(new Line("bmi", new int[]{(int) Math.round(Body.bmi(m)), (int) Math.round(m.bodyFat)}));
        if (!self && lvl >= 4 && m.effect(DrugEffect.ANESTHESIA) > 0) out.add(new Line("anesthesia"));
        // Болезни (docs/18): врач видит начавшиеся; инкубация скрыта. Строка на болезнь — ключ disease_<id>.
        // Болезни (docs/18): диагноз в осмотре не пишется (27.11) — видны только признаки и жалобы, диагноз — по анализу
        // крови (LabService.bloodDiseases).
        if (m.bloodDripRemaining > 0) out.add(new Line("drip_blood"));
        if (m.salineDripRemaining > 0) out.add(new Line("drip_saline"));
        if (m.catheterPart >= 0) out.add(new Line(BodyPart.values()[m.catheterPart] == BodyPart.LEFT_ARM ? "catheter_left" : "catheter_right"));
        if (!self && lvl >= 4) {
            if (m.bodyTemp >= 37.8) out.add(new Line("feels_hot"));
            else if (m.bodyTemp <= 35.5) out.add(new Line("feels_cold"));
            // Органы (третий этап): желтуха, отёки, напряжённый живот.
            if (m.organ(Organ.LIVER) >= 80) out.add(new Line("jaundice"));
            if (m.organ(Organ.HEART) >= 80 || m.organ(Organ.KIDNEYS) >= 80) out.add(new Line("edema"));
            if (m.organ(Organ.INTESTINES) >= 30) out.add(new Line("abdomen_tense"));
        }
        // Жалобы — только от того, кто в сознании (и свои ощущения).
        if (m.down == Down.NONE) {
            for (String k : complaints(m, s)) out.add(new Line("complaint_" + k));
        }
        if (lvl >= 2 && !self && m.down == Down.KNOCKDOWN && Physiology.lifeThreat(m, s)) out.add(new Line("dying"));
        return out;
    }

    /** Диетолог при осмотре: по каждому нутриенту — мало, маловато, многовато, много; всё в норме — одной строкой. */
    public static List<Line> dietitian(MedicalState m, MedicalSettings s) {
        List<Line> out = new ArrayList<>();
        if (!s.nutritionEnabled || !m.nutritionKnown) return out;
        String[] ids = {"protein", "fat", "carbs", "vitamins"};
        String[] zones = {"low", "edge_low", "ok", "edge_high", "high"};
        for (int i = 0; i < Nutrition.COUNT; i++) {
            double v = m.nutrients[i];
            int z = v < s.nutrientLow ? 0 : v < s.balancedMin ? 1 : v <= s.balancedMax ? 2 : v <= s.nutrientHigh ? 3 : 4;
            if (z != 2) out.add(new Line("diet_" + ids[i] + "_" + zones[z]));
        }
        if (out.isEmpty()) out.add(new Line("diet_ok"));
        return out;
    }

    /**
     * Кровопотеря по уровню медицины (docs/17, раздел 10): со {@code bloodLossWordLevel} — степень словами,
     * с {@code bloodLossApproxLevel} — «около литра», с {@code bloodLossNumberLevel} — число до 500 мл,
     * с {@code bloodLossExactLevel} — до 100 мл и доля объёма. Ниже — ничего (только кожа).
     */
    static Line bloodLossLine(MedicalState m, int lvl, MedicalSettings s) {
        double normal = m.normalBlood(s);
        double lostMl = Math.max(0, normal - m.bloodVolume);
        double loss = lostMl / Math.max(1, normal);
        if (lvl >= s.bloodLossExactLevel) {
            if (lostMl < 100) return null;
            int ml = (int) (Math.round(lostMl / 100.0) * 100);
            int pct = (int) Math.round(loss * 100);
            return new Line("blood_loss_exact", new int[]{ml, pct});
        }
        if (lvl >= s.bloodLossNumberLevel) {
            if (lostMl < 250) return null;
            int ml = (int) (Math.max(1, Math.round(lostMl / 500.0)) * 500);
            return new Line("blood_loss_number", new int[]{ml});
        }
        if (lvl >= s.bloodLossApproxLevel) {
            if (lostMl < 300) return null;
            return new Line("blood_loss_approx_" + (lostMl < 750 ? 0 : lostMl < 1500 ? 1 : lostMl < 2500 ? 2 : 3));
        }
        if (lvl >= s.bloodLossWordLevel) {
            if (loss < 0.10) return null;
            return new Line("blood_loss_" + (loss < 0.20 ? 1 : loss < 0.35 ? 2 : 3));
        }
        return null;
    }

    /** 0 — редкий, 1 — норма, 2 — частый. */
    static int rateWord(double v, double low, double high) {
        return v < low ? 0 : v > high ? 2 : 1;
    }

    /** Жалобы и ощущения (п. 7.2 ТЗ). Ключи: {@code rpmedicine.exam.complaint_<k>}. */
    public static List<String> complaints(MedicalState m, MedicalSettings s) {
        List<String> c = new ArrayList<>();
        double loss = 1 - m.bloodFraction(s);
        if (m.pressure < 95 || loss >= 0.2 || m.concussion > 40 || m.dizzySeconds > 0) c.add("dizzy");
        if (m.spo2 < 92 || m.pneumo != Pneumo.NONE || m.respRate > 24) c.add("hard_to_breathe");
        if (loss >= 0.15) c.add("cold_fingers");
        for (BodyPart arm : new BodyPart[]{BodyPart.RIGHT_ARM, BodyPart.LEFT_ARM}) {
            BodyPartState ps = m.part(arm);
            if (ps.hasFracture() || ps.integrity() < s.limbIntegrityThreshold || ps.ischemia > 20) {
                c.add(arm == BodyPart.RIGHT_ARM ? "right_arm_numb" : "left_arm_numb");
            }
        }
        BodyPart worst = null;
        double worstPain = 0;
        for (BodyPartState ps : m.parts) {
            double p = Physiology.partPain(m, ps, s);
            if (p > worstPain) {
                worstPain = p;
                worst = ps.part;
            }
        }
        if (worst != null && m.pain >= 15) c.add("pain_" + worst.id);
        if (m.concussion > 30 || m.part(BodyPart.ABDOMEN).internalBleed > 0 || m.nauseaSeconds > 0) c.add("nausea");
        if (m.concussion > 20) c.add("ringing");
        if (m.heartRate > 115 || m.panicSeconds > 0) c.add("heart_pounding");
        if (m.panicSeconds > 0) c.add("panic");
        if (m.cond[NutritionConditions.OVERFILL] >= 0.6) c.add("belly_pain");
        else if (m.cond[NutritionConditions.OVERFILL] > 0) c.add("belly_heavy");
        if (m.cond[NutritionConditions.OVERHYDRATION] > 0 || m.headacheSeconds > 0) c.add("headache");
        // Старые раны ноют (П11): перелом — отдельной строкой.
        if (m.acheSeconds > 0 && Scars.anyMarked(m, s)) {
            boolean fracture = false;
            for (BodyPartState ps : m.parts) if (Scars.level(ps, s) > 0 && ps.fracturesHealed > 0) fracture = true;
            c.add(fracture ? "old_fracture_aches" : "old_wounds_ache");
        }
        if (m.cond[NutritionConditions.SCURVY] > 0) c.add("gums");
        if (m.cond[NutritionConditions.KIDNEY] > 0 && !c.contains("side_pain")) c.add("side_pain");
        if (m.postClinicalSeconds > 0 || loss >= 0.3 || m.sepsis >= 30) c.add("weak");
        if (m.bodyTemp >= 37.8) c.add("fever");
        if (m.transfusionReactionSeconds > 0) c.add("back_pain");
        // Голод, жажда, среда (второй этап, п. 12). Своя жажда — только без LSO, у LSO своя полоска.
        if (m.thirst < s.dehydrationThreshold * 100 + 10) c.add("thirsty");
        if (m.bodyTemp < 35.5) c.add("freezing");
        if (m.deafSeconds > 0) c.add("deaf");
        // Органы (третий этап).
        if (m.organ(Organ.LUNGS) >= 50 || m.organ(Organ.HEART) >= 50) c.add("cough");
        if (m.organ(Organ.LIVER) >= 50) c.add("side_pain");
        if (m.organ(Organ.KIDNEYS) >= 50 && !c.contains("nausea")) c.add("nausea");
        return c;
    }
}
