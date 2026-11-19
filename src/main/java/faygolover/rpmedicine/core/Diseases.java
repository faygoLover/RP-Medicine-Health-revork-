package faygolover.rpmedicine.core;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Реестр болезней и общий вход для команды ГМа ({@code /rpmedicine disease}), docs/18_diseases.md.
 * <p>
 * Болезнь устроена по группе: движок по {@link Mode} (см. {@link DiseaseEngine}). Здесь — id, группа, запись «что идёт
 * у человека» ({@link Case}), постановка, снятие и шаг. Тяжесть 0–100, 0 — здоров. Ядро без Minecraft.
 */
public final class Diseases {
    private Diseases() {}

    /** Группы по механизму. Порядок хранится в сохранении — новые значения только в конец. */
    public enum Group {
        /** Алиментарные: запас в теле. */ A,
        /** Инфекции с курсом. */ B,
        /** Очаговые. */ C,
        /** Токсины и излучение. */ D,
        /** Зависимости. */ E,
        /** Приступы и эпизоды. */ F,
        /** Вычисляемые состояния. */ G;

        public static Group byOrdinal(int i) {
            return i >= 0 && i < values().length ? values()[i] : A;
        }
    }

    /**
     * Как идёт болезнь. ALIAS — команда один раз ставит уже существующее состояние тела (сепсис, зависимость, судороги…),
     * дальше им управляют прежние механизмы; RAMP — «время» команды это рост до заданной тяжести, затем курс по группе;
     * COURSE — «время» это скрытая инкубация, затем фазы роста, пика и спада по таблице; EPISODE — «время» это задержка,
     * затем приступ заданной силы.
     */
    public enum Mode { ALIAS, RAMP, COURSE, EPISODE }

    public record Disease(String id, Group group, Mode mode) {}

    /** Что идёт у человека. Сохраняется в {@code MedicalNbt}. */
    public static final class Case {
        public final String id;
        /** Секунд (сети) до начала; 0 — началась. Пока идёт отсчёт, болезни не видно. */
        public double delaySeconds;
        /** Тяжесть 0–100 сейчас; для ALIAS — значение, которое будет поставлено при начале. */
        public double level;
        /** До какой тяжести растёт (RAMP) или пик (COURSE, EPISODE). */
        public double target;
        /** Сколько секунд (сети) ещё растёт до {@link #target}. */
        public double rampSeconds;
        /** RP-секунд с начала (COURSE) или с выхода на цель (RAMP): для фаз движка. */
        public double elapsedSeconds;

        public Case(String id, double delaySeconds, double level) {
            this.id = id;
            this.delaySeconds = delaySeconds;
            this.level = level;
            this.target = level;
        }

        public boolean started() {
            return delaySeconds <= 0;
        }

        public Case copy() {
            Case c = new Case(id, delaySeconds, level);
            c.target = target;
            c.rampSeconds = rampSeconds;
            c.elapsedSeconds = elapsedSeconds;
            return c;
        }
    }

    /** Итог {@link #start}. */
    public enum Result { OK, UNKNOWN }

    private static final List<Disease> ALL;
    private static final Map<String, Disease> BY_ID = new LinkedHashMap<>();

    private static void add(List<Disease> l, Group g, Mode mode, String... ids) {
        for (String id : ids) l.add(new Disease(id, g, mode));
    }

    static {
        List<Disease> l = new ArrayList<>();
        add(l, Group.A, Mode.RAMP, "scurvy", "protein_deficiency", "high_pressure", "kidney_stones", "overhydration",
                "stomach_injury", "anemia", "dehydration");
        add(l, Group.B, Mode.COURSE, "cold", "flu", "pneumonia", "tetanus");
        add(l, Group.C, Mode.ALIAS, "wound_infection", "sepsis");
        add(l, Group.C, Mode.COURSE, "appendicitis", "peritonitis");
        add(l, Group.D, Mode.ALIAS, "cyanide", "spoiled_blood", "overdose", "intoxication");
        add(l, Group.D, Mode.RAMP, "food_poisoning");
        add(l, Group.E, Mode.ALIAS, "addiction_opioid", "addiction_benzo", "addiction_alcohol", "addiction_nicotine",
                "addiction_caffeine", "addiction_stimulant");
        add(l, Group.F, Mode.ALIAS, "seizure", "asthma_attack", "kidney_colic", "transfusion_reaction", "fibrillation", "faint");
        add(l, Group.F, Mode.EPISODE, "migraine", "anaphylaxis");
        add(l, Group.G, Mode.RAMP, "hypothermia", "heatstroke", "fever", "hypoxia", "glycemia", "hypoglycemia");
        add(l, Group.G, Mode.ALIAS, "concussion", "pain_shock");
        ALL = Collections.unmodifiableList(l);
        for (Disease d : l) BY_ID.put(d.id(), d);
    }

    public static List<Disease> all() {
        return ALL;
    }

    public static Disease find(String id) {
        return id == null ? null : BY_ID.get(id);
    }

    /**
     * Поставить болезнь. {@code time} — секунды (сети): задержка или рост по режиму болезни; {@code level} — тяжесть
     * 0–100 (у инфекций с курсом не используется: пик по таблице). Повторная команда заменяет запись.
     */
    public static Result start(MedicalState m, String id, double time, double level, MedicalSettings s) {
        Disease d = find(id);
        if (d == null) return Result.UNKNOWN;
        double lv = Math.max(0, Math.min(100, level));
        double t = Math.max(0, time);
        switch (d.mode()) {
            case ALIAS -> {
                if (t <= 0) DiseaseEngine.apply(m, id, lv, s);
                else m.diseases.put(id, new Case(id, t, lv));
            }
            case RAMP -> {
                if (lv <= 0) {
                    DiseaseEngine.ended(m, id);
                    m.diseases.remove(id);
                    break;
                }
                Case c = new Case(id, 0, t <= 0 ? lv : 0);
                c.target = lv;
                c.rampSeconds = t;
                m.diseases.put(id, c);
            }
            case COURSE -> {
                Case c = new Case(id, t, 0);
                c.target = DiseaseEngine.spec(id).peak();
                m.diseases.put(id, c);
            }
            case EPISODE -> {
                if (lv <= 0) {
                    m.diseases.remove(id);
                    break;
                }
                Case old = m.diseases.get(id);
                Case c = new Case(id, t, old != null && old.started() ? Math.max(lv, old.level) : lv);
                m.diseases.put(id, c);
            }
        }
        return Result.OK;
    }

    /**
     * Снять болезнь досрочно: запись убирается, а состояние псевдонима (сепсис, зависимость, судороги…) лечится.
     * true — что-то было.
     */
    public static boolean clear(MedicalState m, String id) {
        Disease d = find(id);
        boolean had = m.diseases.remove(id) != null;
        if (had) DiseaseEngine.ended(m, id);
        if (d != null && d.mode() == Mode.ALIAS && DiseaseEngine.activeLevel(m, id) > 0) {
            DiseaseEngine.cure(m, id);
            had = true;
        }
        return had;
    }

    /** Снять всё: записи и состояния псевдонимов. Возвращает, сколько болезней снято. */
    public static int clearAll(MedicalState m) {
        int n = 0;
        for (String id : new ArrayList<>(m.diseases.keySet())) if (clear(m, id)) n++;
        for (String id : DiseaseEngine.activeAliases(m)) if (clear(m, id)) n++;
        return n;
    }

    /** Состояния псевдонимов, которые идут сейчас (для {@code disease list}): id болезней. */
    public static List<String> activeAliases(MedicalState m) {
        return DiseaseEngine.activeAliases(m);
    }

    /** Тяжесть идущего состояния псевдонима, 0–100. */
    public static double activeLevel(MedicalState m, String id) {
        return DiseaseEngine.activeLevel(m, id);
    }

    /** Предельная температура тела: сердце и мозг (LSO «опасные эффекты» выключены в сборке). Каждый шаг. */
    public static void thermal(MedicalState m, StepInput in, MedicalSettings s) {
        DiseaseEngine.thermalExtremes(m, in, s);
    }

    /** Естественные триггеры: холод, аппендицит, заражённая рана, мигрень. Вызывается и у «спящего» здорового. */
    public static void natural(MedicalState m, StepInput in, MedicalSettings s) {
        if (s.diseaseNaturalEnabled && in.slow()) DiseaseEngine.natural(m, in, s);
    }

    /** Шаг: сначала сбрасываются сдвиги, потом каждая запись двигает свою болезнь и добавляет свои сдвиги. */
    public static void tick(MedicalState m, StepInput in, MedicalSettings s) {
        m.dsTemp = m.dsSpo2Drop = m.dsPressure = m.dsHr = m.dsRr = 0;
        m.dsHeal = 1;
        Arrays.fill(m.condFloor, 0);
        // Вышедший игрок (тело-заглушка): болезни стоят, как и заживление; исход не наступает за спиной у человека.
        if (m.diseases.isEmpty() || !in.online) return;
        for (Case c : new ArrayList<>(m.diseases.values())) {
            if (c.delaySeconds > 0) {
                c.delaySeconds = Math.max(0, c.delaySeconds - in.dt);
                if (c.delaySeconds > 0) continue;
            }
            Disease d = find(c.id);
            if (d != null && d.mode() == Mode.ALIAS) {
                DiseaseEngine.apply(m, c.id, c.level, s);
                m.diseases.remove(c.id);
                continue;
            }
            if (!DiseaseEngine.step(m, c, in, s)) {
                m.diseases.remove(c.id);
                DiseaseEngine.ended(m, c.id);
            }
        }
        // Несколько болезней складываются, но не бесконечно.
        m.dsTemp = Math.max(-8, Math.min(5, m.dsTemp));
        m.dsSpo2Drop = Math.min(70, m.dsSpo2Drop);
        m.dsPressure = Math.max(-60, m.dsPressure);
        m.dsHr = Math.min(120, m.dsHr);
        m.dsRr = Math.min(30, m.dsRr);
        m.dsHeal = Math.max(0.2, m.dsHeal);
        // Последняя болезнь кончилась в этом шаге — её сдвиги не должны висеть до следующего шага.
        if (m.diseases.isEmpty()) {
            m.dsTemp = m.dsSpo2Drop = m.dsPressure = m.dsHr = m.dsRr = 0;
            m.dsHeal = 1;
        }
    }
}
