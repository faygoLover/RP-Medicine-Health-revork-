package faygolover.rpmedicine.core;

import faygolover.rpmedicine.core.BodyPartState.SurgeryStage;
import faygolover.rpmedicine.core.Examination.Line;
import faygolover.rpmedicine.core.Examination.Mark;
import faygolover.rpmedicine.core.Examination.PartView;
import faygolover.rpmedicine.core.Examination.View;

import java.util.ArrayList;
import java.util.List;

/**
 * Осмотр мёртвого тела (макет 07.12.2026): от чего умер, давно ли, что видно при каком уровне медицины. Мёртвым тело
 * делает запись {@link Death} рядом с состоянием, а не поле в нём: живой игрок «мёртвым» оказаться не может.
 */
public final class Autopsy {
    private Autopsy() {}

    /**
     * @param cause причина ({@code rpmedicine.exam.forensic_cause_<ключ>})
     * @param at    когда умер, RP-секунды часов мира
     */
    public record Death(String cause, double at) {}

    /** Что подсказал последний урон: сами раны этого могут не показать. */
    public enum Hint { NONE, FIRE, COLD, BLAST, ASPHYXIA, HUNGER }

    /** Готовит копию состояния для трупа: сердце стоит, капельниц и фиксации нет. */
    public static void die(MedicalState m) {
        Physiology.enterClinical(m);
        m.bloodDripRemaining = m.bloodDripRate = 0;
        m.bloodDripType = null;
        m.bloodDripSpoiled = false;
        m.salineDripRemaining = m.salineDripRate = 0;
        m.onOxygen = false;
        m.restrained = false;
    }

    /** Отчего умер: сначала то, с чем не живут, потом кровь, яды и болезни. */
    public static String cause(MedicalState m, Hint hint, MedicalSettings s) {
        for (Organ o : new Organ[]{Organ.HEART, Organ.BRAIN, Organ.LUNGS}) if (!m.hasOrgan(o)) return "removed_" + o.id;
        double head = 0, blast = 0, burn = 0, frost = 0, total = 0;
        int fractures = 0;
        for (BodyPartState ps : m.parts) {
            if (ps.hasFracture()) fractures++;
            for (Wound w : ps.wounds) {
                total += w.severity;
                if (w.type == WoundType.SHRAPNEL) blast += w.severity;
                if (w.type == WoundType.BURN) burn += w.severity;
                if (w.type == WoundType.FROSTBITE) frost += w.severity;
                if (ps.part == BodyPart.HEAD && !w.type.isThermal()) head = Math.max(head, w.severity);
            }
        }
        double loss = 1 - m.bloodFraction(s);
        if (m.organ(Organ.HEART) >= 90) return "heart";
        if (head >= 80) return "head";
        if (blast >= 150 || hint == Hint.BLAST) return "blast";
        if (burn >= 40 * BodyPart.VALUES.length || hint == Hint.FIRE && burn > 0) return m.organ(Organ.LUNGS) >= 60 ? "burns_smoke" : "burns";
        if (frozen(m) || frost >= 40 * BodyPart.VALUES.length || hint == Hint.COLD) return "cold";
        if (loss >= 0.4) return "blood";
        for (Organ o : new Organ[]{Organ.LIVER, Organ.KIDNEYS, Organ.INTESTINES}) if (!m.hasOrgan(o)) return "removed_" + o.id;
        if (m.cyanideSeconds >= 0 || m.doomSeconds >= 0 || m.morphineOverdoseSeconds > 0) return "overdose";
        if (m.pneumo == MedicalState.Pneumo.TENSION) return "pneumo";
        if (hint == Hint.ASPHYXIA) return "asphyxia";
        if (m.sepsis >= 50) return "sepsis";
        for (Organ o : Organ.VALUES) if (m.hasOrgan(o) && m.organ(o) >= 90) return "organs";
        if (m.concussion >= 60) return "head";
        if (loss >= 0.3) return "blood";
        if (total >= 200 || fractures >= 3) return "trauma";
        return hint == Hint.HUNGER ? "hunger" : "unknown";
    }

    /** Лица не узнать: сильно обгорела голова. */
    public static boolean faceless(MedicalState m) {
        for (Wound w : m.part(BodyPart.HEAD).wounds) if (w.type == WoundType.BURN && w.severity >= 80) return true;
        return false;
    }

    // ------------------------------------------------------------------ разбор свежего трупа (кровь, органы, конечности)

    /** Действия, которые вообще имеют смысл на трупе (осмотр, забор, вскрытие, изъятие, ампутация). */
    public static boolean allowedOnDead(TreatmentAction a) {
        return a == TreatmentAction.SCANNER || a == TreatmentAction.TWEEZERS
                || a == TreatmentAction.BLOOD_SAMPLE || a == TreatmentAction.BLOOD_COLLECT
                || a == TreatmentAction.INCISE || a == TreatmentAction.CLAMP || a == TreatmentAction.RETRACT
                || a == TreatmentAction.OSTEOSYNTHESIS || a == TreatmentAction.ORGAN_REMOVE || a == TreatmentAction.AMPUTATE;
    }

    /**
     * Проверка действия на трупе: null — можно, иначе ключ отказа ({@code rpmedicine.refuse.<ключ>}).
     * На холоде ({@code bodyTemp < 28}) окна свежести крови и органов вчетверо длиннее.
     */
    public static String harvestCheck(MedicalState m, BodyPart part, TreatmentAction a, double hours, MedicalSettings s) {
        if (!allowedOnDead(a)) return "dead";
        if (a == TreatmentAction.SCANNER || a == TreatmentAction.TWEEZERS) return null;
        if (a == TreatmentAction.OSTEOSYNTHESIS && part != BodyPart.HEAD) return "dead";
        double cold = frozen(m) ? 4.0 : 1.0;
        return switch (a) {
            case BLOOD_COLLECT -> hours > 0.5 * cold ? "corpse_blood_clotted"
                    : m.bloodVolume < s.bloodBagVolume ? "corpse_no_blood" : null;
            case BLOOD_SAMPLE -> hours > 6.0 * cold ? "corpse_blood_clotted" : null;
            case ORGAN_REMOVE -> {
                if (part == BodyPart.HEAD && faceless(m)) yield "corpse_ruined";
                yield hours >= 24.0 * cold ? "corpse_too_old" : null;
            }
            case AMPUTATE, INCISE, CLAMP, RETRACT, OSTEOSYNTHESIS -> hours >= 72.0 ? "corpse_too_old" : null;
            default -> "dead";
        };
    }

    /** Орган из трупа уже мёртв (не для пересадки): старше 2 ч (6 ч на холоде), сепсис или яд. */
    public static boolean organSpoiled(MedicalState m, double hours) {
        return hours > (frozen(m) ? 6.0 : 2.0) || m.sepsis >= 50 || m.cyanideSeconds >= 0 || m.doomSeconds >= 0;
    }

    /** Конечность из трупа уже не пришить: старше 4 ч (12 ч на холоде) или тяжёлый сепсис. */
    public static boolean limbSpoiled(MedicalState m, double hours) {
        return hours > (frozen(m) ? 12.0 : 4.0) || m.sepsis >= 50;
    }

    private static boolean frozen(MedicalState m) {
        return m.bodyTemp < 28;
    }

    /** Защищался: заметные ушибы, порезы или укусы на предплечьях и кистях. */
    private static boolean defended(MedicalState m) {
        double sum = 0;
        for (BodyPartState ps : m.parts) {
            if (!ps.part.isArm() || ps.part.pos == 0) continue;
            for (Wound w : ps.wounds)
                if (w.type == WoundType.BRUISE || w.type == WoundType.CUT || w.type == WoundType.BITE) sum += w.severity;
        }
        return sum >= 25;
    }

    /** Орган вынут через операционный доступ. */
    private static boolean skilledCut(MedicalState m) {
        for (Organ o : Organ.VALUES) if (!m.hasOrgan(o) && m.part(o.part).surgery == SurgeryStage.RETRACTED) return true;
        return false;
    }

    /**
     * Осмотр трупа: раны и органы — как у живого, но без крови, без советов по лечению и без «Мешает».
     *
     * @param hours сколько RP-часов назад умер
     */
    public static View examine(MedicalState m, int lvl, MedicalSettings s, int scanned, boolean gm, Death death, double hours) {
        return examine(m, lvl, s, scanned, -1, gm, death, hours);
    }

    public static View examine(MedicalState m, int lvl, MedicalSettings s, int scanned, int palpated, boolean gm, Death death, double hours) {
        View v = Examination.examine(m, lvl, false, s, scanned, palpated, PatientTraits.NONE, gm);
        List<PartView> parts = new ArrayList<>();
        for (PartView p : v.parts()) {
            List<Line> lines = new ArrayList<>();
            for (Line l : p.lines()) if (!living(l.key())) lines.add(l);
            List<Mark> marks = new ArrayList<>();
            for (Mark k : p.marks()) marks.add(new Mark(k.type(), k.color(), 0, k.flags() & ~Mark.SOAKED));
            parts.add(new PartView(p.part(), Examination.partColor(m, m.part(p.part()), s, true, p.has(PartView.PALPATED)), lines, marks, p.flags()));
        }
        return new View(parts, general(m, lvl, s, death, hours), lvl, v.organs(), List.of(), List.of());
    }

    /** Строки, которые бывают только у живого. */
    private static boolean living(String key) {
        return key.startsWith("bleeding") || key.startsWith("next_step") || key.equals("dressing_soaking") || key.equals("dressing_seeping")
                || key.equals("chest_pain_breathing") || key.equals("necrosis_reversible") || key.equals("muscle_hurts") || key.equals("muscle_sore");
    }

    static List<Line> general(MedicalState m, int lvl, MedicalSettings s, Death death, double hours) {
        List<Line> out = new ArrayList<>();
        out.add(new Line("dead"));
        boolean charred = faceless(m), frozen = frozen(m), old = hours >= 72 && !charred && !frozen;
        if (charred) out.add(new Line("dead_charred"));
        else if (frozen) out.add(new Line("dead_frost"));
        else if (old) out.add(new Line("dead_rot"));
        else if (death.cause().equals("blood")) out.add(new Line("dead_pale"));
        if (lvl >= 2 && !charred && !old)
            out.add(new Line(frozen ? "dead_frozen" : hours < 1 ? "dead_warm" : hours < 4 ? "dead_cooling" : hours < 10 ? "dead_cold" : hours < 36 ? "dead_stiff" : "dead_limp"));
        if (lvl >= 4) out.add(charred || frozen ? new Line("dead_time_unknown") : time(hours));
        if (lvl >= 5) {
            if (skilledCut(m)) out.add(new Line("dead_skilled"));
            else if (defended(m)) out.add(new Line("dead_defended"));
        }
        if (lvl >= 6) out.add(new Line("forensic_cause_" + death.cause()));
        if (lvl >= 7 && death.cause().equals("burns_smoke")) out.add(new Line("dead_soot"));
        Line loss = Examination.bloodLossLine(m, lvl, s);
        if (loss != null) out.add(loss);
        if (m.intubated) out.add(new Line("intubated"));
        if (m.catheterPart >= 0) out.add(new Line(BodyPart.byOrdinal(m.catheterPart).side == BodyPart.Side.LEFT ? "catheter_left" : "catheter_right"));
        if (lvl >= 4) out.add(new Line("bmi", new int[]{(int) Math.round(Body.bmi(m)), (int) Math.round(m.bodyFat)}));
        return out;
    }

    /** «Около N»: до 12 часов по часу, дальше по 4, с двух суток днями. */
    static Line time(double hours) {
        if (hours < 1) return new Line("dead_time_0");
        long h = Math.round(hours);
        if (h == 1) return new Line("dead_time_1");
        if (h >= 12) h = Math.round(hours / 4) * 4;
        if (h < 48) return new Line("dead_time_hours", new int[]{(int) h});
        long d = Math.round(hours / 24);
        return d <= 14 ? new Line("dead_time_days", new int[]{(int) d}) : new Line("dead_time_long");
    }
}
