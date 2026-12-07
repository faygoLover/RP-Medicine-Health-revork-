package faygolover.rpmedicine.core;

import com.google.gson.Gson;
import faygolover.rpmedicine.core.BodyPartState.Fracture;
import faygolover.rpmedicine.core.BodyPartState.Prosthesis;
import faygolover.rpmedicine.core.BodyPartState.SurgeryStage;
import faygolover.rpmedicine.core.BodyPartState.Tourniquet;
import faygolover.rpmedicine.core.Examination.Line;
import faygolover.rpmedicine.core.Examination.PartView;
import faygolover.rpmedicine.core.MedicalState.Down;
import faygolover.rpmedicine.core.MedicalState.Pneumo;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.function.Consumer;

import static faygolover.rpmedicine.core.BodyPart.*;
import static faygolover.rpmedicine.core.TestUtil.*;
import static faygolover.rpmedicine.core.WoundType.*;

/**
 * Пациенты для макета панели (docs/panel_mockup/build.py): осмотр и лечение считает тот же код, что в игре.
 * Пишет build/panel_mockup/patients.json, ничего не проверяет. Трупы здесь — то же тело в клинической смерти, из
 * которого не идёт кровь, а строки про смерть дописывает макет: он сделан раньше осмотра трупов ({@link Autopsy}).
 */
class PanelMockupDump {
    private static final int LEVELS = 11, PART_LEVELS = 7, MAX_NODES = 60;

    /** @param wounds раны и прочее на теле; @param vitals что стоит после расчёта физиологии: кровь, сознание, лёгкие */
    private record Case(String group, String name, String who, boolean dead, Consumer<MedicalState> wounds, Consumer<MedicalState> vitals) {}

    private static final List<Case> CASES = new ArrayList<>();

    private static void add(String group, String name, String who, Consumer<MedicalState> wounds, Consumer<MedicalState> vitals) {
        CASES.add(new Case(group, name, who, group.equals("dead"), wounds, vitals));
    }

    /** Труп из макета по имени случая (AutopsyTest). */
    static MedicalState corpse(String name, MedicalSettings s) {
        for (Case c : CASES) {
            if (!c.dead || !c.name.equals(name)) continue;
            MedicalState m = new MedicalState(s);
            c.wounds.accept(m);
            c.vitals.accept(m);
            return m;
        }
        throw new IllegalArgumentException(name);
    }

    private static Wound w(MedicalState m, BodyPart p, WoundType t, double severity) {
        Wound w = new Wound(t, severity);
        m.part(p).wounds.add(w);
        return w;
    }

    /** Попадания в одну рану: сколько вошло и сколько вышло; остальные пули внутри. */
    private static Wound shot(MedicalState m, BodyPart p, double severity, int in, int out) {
        Wound w = w(m, p, GUNSHOT, severity);
        w.entries = in;
        w.exits = out;
        m.part(p).bullets += in - out;
        return w;
    }

    private static void shrapnel(MedicalState m, BodyPart p, double severity, int left) {
        Wound w = w(m, p, SHRAPNEL, severity);
        w.entries = left + 1;
        w.exits = 1;
        m.part(p).fragments += left;
    }

    private static Wound infected(Wound w, double v) {
        w.infectionStage = Wound.Infection.INFECTED;
        w.infection = v;
        return w;
    }

    private static Wound dressed(Wound w, Dressing d, double quality) {
        w.dressing = d;
        w.dressingQuality = quality;
        return w;
    }

    private static void broken(MedicalState m, BodyPart p, Fracture f) {
        m.part(p).fracture = f;
    }

    private static void torn(MedicalState m, BodyPart p, double severity, boolean arterial) {
        Limbs.removePart(m, p);
        w(m, p, CUT, severity);
        m.part(p).arterial = arterial;
    }

    private static void tourniquet(MedicalState m, BodyPart p, double minutes) {
        m.part(p).tourniquet = Tourniquet.CAT;
        m.part(p).tourniquetSeconds = minutes * 60;
    }

    private static void organ(MedicalState m, Organ o, double damage) {
        m.organs[o.ordinal()] = damage;
    }

    private static Consumer<MedicalState> blood(double fraction) {
        return m -> m.bloodVolume = m.normalBlood(settings()) * fraction;
    }

    private static Consumer<MedicalState> down(double fraction) {
        return blood(fraction).andThen(m -> {
            m.down = Down.KNOCKDOWN;
            m.consciousness = 0;
            m.brain = 80;
        });
    }

    private static Consumer<MedicalState> clinical(double fraction) {
        return blood(fraction).andThen(m -> {
            Physiology.enterClinical(m);
            m.spo2 = 0;
            m.pressure = 0;
        });
    }

    static {
        add("light", "Здоров", "Мария Кольцова", m -> { }, m -> { });
        add("light", "После перевязки", "Игорь Савин", m -> {
            dressed(shot(m, LEFT_THIGH, 40, 1, 1), Dressing.BANDAGE, 0.5);
            tourniquet(m, LEFT_THIGH, 16);
            infected(w(m, RIGHT_HAND, BITE, 26), 40);
            w(m, RIGHT_UPPER_ARM, CUT, 22).sutured = true;
            broken(m, LEFT_FOOT, Fracture.CLOSED);
            m.part(LEFT_FOOT).splint = true;
            m.part(CHEST).trauma = 30;
            m.part(CHEST).scars = 2;
        }, blood(0.82).andThen(m -> m.bodyTemp = 38.2));
        add("light", "Упал с крыши", "Анна Ремизова", m -> {
            broken(m, RIGHT_SHIN, Fracture.OPEN);
            w(m, RIGHT_SHIN, CUT, 34);
            broken(m, LEFT_FOREARM, Fracture.CLOSED);
            w(m, LEFT_FOREARM, BRUISE, 22);
            m.part(LEFT_UPPER_ARM).dislocated = true;
            w(m, HEAD, BRUISE, 20);
            w(m, ABDOMEN, BRUISE, 30);
            m.part(ABDOMEN).internalBleed = 25;
            organ(m, Organ.SPLEEN, 45);
            m.concussion = 45;
        }, blood(0.86).andThen(m -> m.consciousness = 50));
        add("light", "Покусали собаки", "Егор Дымов", m -> {
            infected(w(m, RIGHT_FOREARM, BITE, 42), 70);
            infected(w(m, RIGHT_HAND, BITE, 48), 35);
            broken(m, RIGHT_HAND, Fracture.CLOSED);
            w(m, LEFT_SHIN, BITE, 38);
            w(m, LEFT_SHIN, BITE, 16);
            w(m, LEFT_THIGH, BITE, 24);
            w(m, RIGHT_THIGH, CUT, 12);
        }, blood(0.84).andThen(m -> m.bodyTemp = 38.6));

        add("heavy", "Перестрелка", "Виктор Лаптев", m -> {
            shot(m, LEFT_THIGH, 52, 1, 1);
            m.part(LEFT_THIGH).arterial = true;
            shot(m, CHEST, 48, 1, 0);
            broken(m, CHEST, Fracture.CLOSED);
            m.pneumo = Pneumo.OPEN;
            organ(m, Organ.LUNGS, 45);
            w(m, RIGHT_FOREARM, CUT, 12);
        }, down(0.58));
        add("heavy", "Очередь в упор", "Роман Шатов", m -> {
            shot(m, CHEST, 46, 2, 1);
            shot(m, CHEST, 28, 1, 0);
            broken(m, CHEST, Fracture.CLOSED);
            m.part(CHEST).internalBleed = 90;
            m.pneumo = Pneumo.TENSION;
            m.tensionProgress = 0.8;
            shot(m, ABDOMEN, 62, 3, 1);
            m.part(ABDOMEN).internalBleed = 140;
            shot(m, RIGHT_UPPER_ARM, 44, 1, 1);
            broken(m, RIGHT_UPPER_ARM, Fracture.OPEN);
            shot(m, LEFT_HAND, 55, 1, 1);
            organ(m, Organ.LUNGS, 75);
            organ(m, Organ.LIVER, 80);
            organ(m, Organ.INTESTINES, 50);
            organ(m, Organ.KIDNEYS, 20);
        }, down(0.55).andThen(m -> m.spo2 = 74));
        add("heavy", "Подорвался на мине", "Олег Варенцов", m -> {
            torn(m, RIGHT_SHIN, 85, true);
            tourniquet(m, RIGHT_THIGH, 3);
            shrapnel(m, RIGHT_THIGH, 46, 4);
            shrapnel(m, LEFT_SHIN, 58, 5);
            broken(m, LEFT_SHIN, Fracture.OPEN);
            shrapnel(m, LEFT_THIGH, 38, 2);
            w(m, LEFT_FOOT, BURN, 40);
            shrapnel(m, ABDOMEN, 34, 3);
            m.part(ABDOMEN).internalBleed = 60;
            organ(m, Organ.INTESTINES, 60);
            shrapnel(m, RIGHT_HAND, 30, 1);
            w(m, HEAD, BRUISE, 34);
            m.concussion = 80;
        }, down(0.58));
        add("heavy", "Отрубили руку", "Денис Круглов", m -> {
            torn(m, LEFT_FOREARM, 80, true);
            w(m, LEFT_UPPER_ARM, CUT, 36);
            w(m, RIGHT_HAND, CUT, 44);
            w(m, CHEST, CUT, 40);
            w(m, HEAD, CUT, 26);
        }, blood(0.74).andThen(m -> m.consciousness = 45));
        add("heavy", "Сбила машина", "Светлана Юрьева", m -> {
            broken(m, LEFT_THIGH, Fracture.OPEN);
            w(m, LEFT_THIGH, CUT, 40);
            broken(m, RIGHT_SHIN, Fracture.CLOSED);
            w(m, RIGHT_SHIN, BRUISE, 46);
            broken(m, CHEST, Fracture.CLOSED);
            w(m, CHEST, BRUISE, 58);
            m.part(CHEST).internalBleed = 40;
            m.pneumo = Pneumo.OPEN;
            w(m, ABDOMEN, BRUISE, 55);
            m.part(ABDOMEN).internalBleed = 120;
            m.part(RIGHT_UPPER_ARM).dislocated = true;
            w(m, HEAD, CUT, 38);
            w(m, HEAD, BRUISE, 40);
            m.concussion = 90;
            organ(m, Organ.LUNGS, 40);
            organ(m, Organ.HEART, 22);
            organ(m, Organ.SPLEEN, 90);
            organ(m, Organ.LIVER, 35);
        }, down(0.6));
        add("heavy", "Горел в машине", "Пётр Гусев", m -> {
            w(m, CHEST, BURN, 62);
            w(m, ABDOMEN, BURN, 40);
            w(m, HEAD, BURN, 48);
            w(m, RIGHT_UPPER_ARM, BURN, 66);
            w(m, RIGHT_FOREARM, BURN, 80);
            w(m, RIGHT_HAND, BURN, 97);
            w(m, LEFT_FOREARM, BURN, 52);
            w(m, LEFT_HAND, BURN, 70);
            w(m, RIGHT_THIGH, BURN, 30);
            w(m, LEFT_THIGH, BURN, 18);
            organ(m, Organ.LUNGS, 72);
        }, down(0.8).andThen(m -> {
            m.spo2 = 81;
            m.intubated = true;
            m.onOxygen = true;
            m.salineDripRemaining = 400;
        }));
        add("heavy", "Забытый жгут", "Лев Аксёнов", m -> {
            tourniquet(m, LEFT_THIGH, 214);
            m.part(LEFT_THIGH).ischemia = 30;
            infected(dressed(shot(m, LEFT_SHIN, 46, 1, 0), Dressing.BANDAGE, 0.5), 95);
            m.part(LEFT_SHIN).ischemia = 25;
            m.part(LEFT_SHIN).necrosis = 22;
            m.part(LEFT_FOOT).ischemia = 30;
            m.part(LEFT_FOOT).necrosis = 48;
        }, blood(0.8).andThen(m -> {
            m.sepsis = 60;
            m.bodyTemp = 39.6;
            m.consciousness = 50;
        }));
        add("heavy", "Обморозился", "Тимур Северов", m -> {
            for (BodyPart p : new BodyPart[]{RIGHT_FOOT, LEFT_FOOT}) w(m, p, FROSTBITE, 66);
            for (BodyPart p : new BodyPart[]{RIGHT_HAND, LEFT_HAND}) w(m, p, FROSTBITE, 42);
            m.part(LEFT_FOOT).necrosis = 18;
            w(m, RIGHT_SHIN, FROSTBITE, 24);
            w(m, HEAD, FROSTBITE, 16);
        }, m -> {
            m.bodyTemp = 32.8;
            m.consciousness = 48;
        });
        add("heavy", "На операции", "Нина Орлова", m -> {
            m.part(ABDOMEN).surgery = SurgeryStage.RETRACTED;
            m.part(ABDOMEN).surgeryOpenSeconds = 11 * 60;
            shot(m, ABDOMEN, 44, 2, 0);
            m.part(ABDOMEN).internalBleed = 45;
            organ(m, Organ.LIVER, 64);
            organ(m, Organ.INTESTINES, 30);
            dressed(shot(m, RIGHT_THIGH, 30, 1, 1), Dressing.PRESSURE, 1);
            Limbs.removePart(m, LEFT_FOOT);
            m.part(LEFT_FOOT).prosthesis = Prosthesis.FOOT;
        }, down(0.72).andThen(m -> {
            m.knockdownNoTimer = true;
            m.intubated = true;
            m.onOxygen = true;
            m.bloodDripRemaining = 300;
            m.catheterPart = RIGHT_FOREARM.ordinal();
            m.effects.put(DrugEffect.ANESTHESIA, new DrugEffect.Active(1, 0, 900));
        }));
        add("heavy", "Клиническая смерть", "Артём Белов", m -> {
            w(m, ABDOMEN, STAB, 58);
            w(m, ABDOMEN, STAB, 40);
            m.part(ABDOMEN).internalBleed = 130;
            w(m, CHEST, STAB, 36);
            w(m, LEFT_FOREARM, CUT, 40);
            w(m, RIGHT_HAND, CUT, 30);
            m.pneumo = Pneumo.OPEN;
            organ(m, Organ.LIVER, 75);
            organ(m, Organ.SPLEEN, 50);
        }, clinical(0.46));

        add("dead", "Истёк кровью", "Глеб Панин", m -> {
            shot(m, RIGHT_THIGH, 64, 1, 1);
            shot(m, RIGHT_SHIN, 30, 1, 0);
            w(m, LEFT_HAND, CUT, 14);
        }, clinical(0.38));
        add("dead", "Выстрел в голову", "Борис Житков", m -> {
            shot(m, HEAD, 97, 1, 1);
            broken(m, HEAD, Fracture.OPEN);
            w(m, RIGHT_FOREARM, BRUISE, 18);
            w(m, LEFT_FOREARM, BRUISE, 18);
        }, clinical(0.82));
        add("dead", "Расстрелян", "Захар Сотник", m -> {
            shot(m, CHEST, 70, 5, 2);
            shot(m, CHEST, 34, 2, 1);
            broken(m, CHEST, Fracture.CLOSED);
            shot(m, ABDOMEN, 66, 4, 2);
            shot(m, HEAD, 60, 1, 0);
            shot(m, LEFT_UPPER_ARM, 48, 1, 1);
            broken(m, LEFT_UPPER_ARM, Fracture.OPEN);
            shot(m, RIGHT_THIGH, 42, 1, 0);
            organ(m, Organ.HEART, 100);
            organ(m, Organ.LUNGS, 90);
            organ(m, Organ.LIVER, 60);
            organ(m, Organ.KIDNEYS, 45);
        }, clinical(0.52));
        add("dead", "Разорвало взрывом", "Кирилл Мороз", m -> {
            torn(m, RIGHT_THIGH, 95, false);
            torn(m, LEFT_SHIN, 90, false);
            torn(m, RIGHT_FOREARM, 88, false);
            shrapnel(m, CHEST, 74, 8);
            broken(m, CHEST, Fracture.OPEN);
            shrapnel(m, ABDOMEN, 97, 9);
            shrapnel(m, HEAD, 52, 3);
            shrapnel(m, LEFT_THIGH, 60, 4);
            broken(m, LEFT_THIGH, Fracture.OPEN);
            shrapnel(m, LEFT_UPPER_ARM, 38, 2);
            for (Organ o : Organ.VALUES) if (o != Organ.BRAIN) organ(m, o, 85);
        }, clinical(0.3));
        add("dead", "Сгорел", "неизвестный", m -> {
            for (BodyPart p : BodyPart.VALUES) w(m, p, BURN, p == HEAD || p == CHEST ? 88 : p.pos == 2 ? 99 : 94);
            organ(m, Organ.LUNGS, 100);
        }, clinical(0.7));
        add("dead", "Загрызли", "Фёдор Лесовой", m -> {
            w(m, HEAD, BITE, 78);
            w(m, ABDOMEN, BITE, 92);
            w(m, RIGHT_UPPER_ARM, BITE, 50);
            w(m, RIGHT_FOREARM, BITE, 72);
            broken(m, RIGHT_FOREARM, Fracture.OPEN);
            torn(m, LEFT_HAND, 70, false);
            w(m, LEFT_THIGH, BITE, 64);
            w(m, LEFT_SHIN, BITE, 40);
            w(m, RIGHT_SHIN, BITE, 34);
            organ(m, Organ.LIVER, 90);
            m.organsMissing |= Organ.INTESTINES.bit() | Organ.KIDNEYS.bit();
        }, clinical(0.35));
        add("dead", "Вырезали органы", "Яна Верес", m -> {
            m.part(CHEST).surgery = SurgeryStage.RETRACTED;
            m.part(ABDOMEN).surgery = SurgeryStage.RETRACTED;
            m.part(CHEST).surgeryOpenSeconds = m.part(ABDOMEN).surgeryOpenSeconds = 95 * 60;
            w(m, CHEST, CUT, 60);
            w(m, ABDOMEN, CUT, 66);
            w(m, RIGHT_FOREARM, BRUISE, 26);
            w(m, LEFT_FOREARM, BRUISE, 26);
            m.organsMissing |= Organ.HEART.bit() | Organ.LIVER.bit() | Organ.KIDNEYS.bit();
        }, clinical(0.4));
        add("dead", "Замёрз", "Степан Ухов", m -> {
            for (BodyPart p : BodyPart.VALUES) if (p.isLimb()) w(m, p, FROSTBITE, p.pos == 2 ? 86 : p.pos == 1 ? 58 : 30);
            w(m, HEAD, FROSTBITE, 46);
            for (BodyPart p : new BodyPart[]{RIGHT_FOOT, LEFT_FOOT, RIGHT_HAND, LEFT_HAND}) m.part(p).necrosis = 8;
        }, clinical(0.97).andThen(m -> m.bodyTemp = 4));
    }

    // ------------------------------------------------------------------ выгрузка

    private static final Map<String, TreatmentAction> ITEMS = new LinkedHashMap<>();

    static {
        ITEMS.put("bandage", TreatmentAction.BANDAGE);
        ITEMS.put("pressure_dressing", TreatmentAction.PRESSURE_DRESSING);
        ITEMS.put("hemostatic_gauze", TreatmentAction.HEMOSTATIC);
        ITEMS.put("splint", TreatmentAction.SPLINT);
        ITEMS.put("occlusive_dressing", TreatmentAction.OCCLUSIVE);
        ITEMS.put("suture_kit", TreatmentAction.SUTURE);
        ITEMS.put("surgical_tweezers", TreatmentAction.TWEEZERS);
    }

    private static List<Object> lines(List<Line> ls) {
        List<Object> out = new ArrayList<>();
        for (Line l : ls) out.add(List.of(l.key(), l.args()));
        return out;
    }

    private static Map<String, Object> view(MedicalState m, BodyPart p, int lvl, MedicalSettings s) {
        PartView v = Examination.examine(m, lvl, false, s).parts().get(p.ordinal());
        PartView scan = Examination.examine(m, lvl, false, s, 1 << p.ordinal(), PatientTraits.NONE).parts().get(p.ordinal());
        List<int[]> marks = new ArrayList<>();
        for (Examination.Mark k : v.marks()) marks.add(new int[]{k.type(), k.color(), k.bleed(), k.flags()});
        return Map.of("c", v.color(), "f", v.flags(), "fs", scan.flags(), "m", marks, "l", lines(v.lines()));
    }

    /** Жгут: нет, перекрыто выше, как привезли, свежий. */
    private static Map<String, Object> views(MedicalState base, BodyPart p, BodyPartState orig, MedicalSettings s) {
        Map<String, Object> out = new LinkedHashMap<>();
        for (String tq : List.of("n", "u", "o", "t")) {
            if (tq.equals("u") && p.proximal() == null || tq.equals("o") && !orig.hasTourniquet() || tq.equals("t") && !p.acceptsTourniquet()) continue;
            MedicalState m = base.copy();
            for (BodyPartState o : m.parts) o.tourniquet = Tourniquet.NONE;
            if (tq.equals("u")) m.part(p.proximal()).tourniquet = Tourniquet.CAT;
            if (tq.equals("t") || tq.equals("o")) {
                m.part(p).tourniquet = Tourniquet.CAT;
                m.part(p).tourniquetSeconds = tq.equals("t") ? 0 : orig.tourniquetSeconds;
            }
            List<Object> levels = new ArrayList<>();
            for (int lvl = 0; lvl < PART_LEVELS; lvl++) levels.add(view(m, p, lvl, s));
            out.put(tq, levels);
        }
        return out;
    }

    /** Всё, что можно сделать с частью: узел — состояние, переходы — предметы и кнопки, отказ — ключ причины. */
    private static List<Object> graph(MedicalState start, BodyPart p, MedicalSettings s) {
        Gson g = new Gson();
        List<MedicalState> nodes = new ArrayList<>();
        Map<String, Integer> index = new LinkedHashMap<>();
        List<Object> out = new ArrayList<>();
        nodes.add(start);
        index.put(g.toJson(start.part(p)), 0);
        for (int i = 0; i < nodes.size(); i++) {
            MedicalState m = nodes.get(i);
            BodyPartState ps = m.part(p);
            Map<String, Object> go = new LinkedHashMap<>();
            Map<String, MedicalState> next = new LinkedHashMap<>();
            for (var e : ITEMS.entrySet()) {
                String no = Treatments.check(m, p, e.getValue(), s);
                if (no != null) {
                    go.put(e.getKey(), "refuse." + no);
                    continue;
                }
                MedicalState n = m.copy();
                Treatments.Result r = Treatments.apply(n, p, e.getValue(), false, new Random(1), s);
                next.put(e.getKey() + "|treat." + r.key, n);
            }
            for (Treatments.Removal r : Treatments.Removal.values()) {
                if (r == Treatments.Removal.TOURNIQUET) continue;
                MedicalState n = m.copy();
                if (Treatments.remove(n, p, r)) next.put("-" + r.name().toLowerCase(), n);
            }
            if (ps.dislocated) {
                MedicalState n = m.copy();
                n.part(p).dislocated = false;
                next.put("-reduce", n);
            }
            if (ps.prosthesis != Prosthesis.NONE) {
                MedicalState n = m.copy();
                n.part(p).prosthesis = Prosthesis.NONE;
                next.put("-prosthesis", n);
            }
            next.forEach((k, n) -> {
                for (Wound w : n.part(p).wounds) w.dressingAge = 0;
                String key = g.toJson(n.part(p));
                Integer at = index.get(key);
                if (at == null && nodes.size() < MAX_NODES) {
                    at = nodes.size();
                    index.put(key, at);
                    nodes.add(n);
                }
                String[] kk = k.split("\\|");
                if (at != null) go.put(kk[0], kk.length > 1 ? List.of(at, kk[1]) : List.of(at));
            });
            MedicalState alone = new MedicalState(s);
            alone.part(p).copyFrom(ps);
            Map<String, Object> node = new LinkedHashMap<>();
            node.put("go", go);
            node.put("bar", (int) Math.round(ps.integrity() / 5) * 5);
            node.put("max", (int) Math.round(ps.maxIntegrity()));
            node.put("tq", p.acceptsTourniquet() || p.isLimb() ? Treatments.limbNeedsTourniquet(alone, p, s) : false);
            node.put("scan", ps.missing ? List.of() : Diagnostics.scanPart(m, p));
            node.put("v", views(m, p, start.part(p), s));
            out.add(node);
        }
        return out;
    }

    private static int overall(MedicalState m, MedicalSettings s, boolean max) {
        double sum = 0, weight = 0;
        for (Zone z : Zone.VALUES) {
            double k = z == Zone.HEAD || z == Zone.CHEST ? 2 : 1;
            sum += (max ? Limbs.zoneMaxIntegrity(m, z) : Limbs.zoneIntegrity(m, z)) * k;
            weight += k;
        }
        return (int) Math.round(sum / weight * (max ? 1 : Math.min(1, m.bloodFraction(s) / 0.9)));
    }

    private static MedicalSettings dead() {
        MedicalSettings s = settings();
        s.bleedPerSeverity.replaceAll((t, v) -> 0.0);
        s.arterialBleedRate = s.openFractureBleed = s.openPartBleed = s.clampedPartBleed = 0;
        return s;
    }

    @Test
    void dump() throws IOException {
        List<Object> out = new ArrayList<>();
        for (Case c : CASES) {
            MedicalSettings s = c.dead ? dead() : settings();
            MedicalState m = new MedicalState(s);
            c.wounds.accept(m);
            c.vitals.accept(m);
            MedicalState before = m.copy();
            for (int i = 0; i < 20; i++) Physiology.step(m, input(i), s); // боль, давление, пульс по ранам
            for (BodyPart p : BodyPart.VALUES) m.part(p).copyFrom(before.part(p));
            m.down = Down.NONE;
            m.pneumo = before.pneumo;
            System.arraycopy(before.organs, 0, m.organs, 0, m.organs.length);
            c.vitals.accept(m);
            Map<String, Object> o = new LinkedHashMap<>();
            o.put("group", c.group);
            o.put("name", c.name);
            o.put("who", c.who);
            o.put("down", m.down.ordinal());
            o.put("overall", overall(m, s, false));
            o.put("overallMax", overall(m, s, true));
            int kd = -1;
            if (m.down == Down.KNOCKDOWN && !m.knockdownNoTimer && Physiology.lifeThreat(m, s))
                kd = (int) Math.ceil(m.brain / Math.max(1e-6, Physiology.knockdownBrainRate(m, s, PatientTraits.NONE)));
            o.put("kd", kd);
            List<Object> general = new ArrayList<>(), scars = new ArrayList<>(), parts = new ArrayList<>(), organs = new ArrayList<>();
            for (int lvl = 0; lvl < LEVELS; lvl++) general.add(lines(Examination.examine(m, lvl, false, s).general()));
            o.put("general", general);
            Examination.View self = Examination.examine(m, 10, true, s);
            o.put("self", List.of(lines(Examination.examine(m, 0, true, s).general()), lines(self.general())));
            o.put("slow", self.slow());
            o.put("aim", self.aim());
            for (Organ x : Organ.VALUES) organs.add(Examination.organColor(m, x));
            o.put("organs", organs);
            for (BodyPart p : BodyPart.VALUES) {
                scars.add(Scars.mark(m.part(p), s));
                parts.add(graph(m, p, s));
            }
            o.put("scars", scars);
            o.put("parts", parts);
            out.add(o);
        }
        Map<String, Object> root = new LinkedHashMap<>();
        List<Object> parts = new ArrayList<>(), organs = new ArrayList<>();
        for (BodyPart p : BodyPart.VALUES) parts.add(p.id);
        for (Organ x : Organ.VALUES) organs.add(List.of(x.id, x.part.ordinal()));
        root.put("parts", parts);
        root.put("organs", organs);
        root.put("wounds", java.util.Arrays.stream(WoundType.VALUES).map(t -> t.id).toList());
        root.put("patients", out);
        Path file = Path.of("build", "panel_mockup", "patients.json");
        Files.createDirectories(file.getParent());
        Files.writeString(file, new Gson().toJson(root), StandardCharsets.UTF_8);
    }
}
