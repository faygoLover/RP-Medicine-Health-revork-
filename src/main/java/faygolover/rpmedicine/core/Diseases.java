package faygolover.rpmedicine.core;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.LinkedHashMap;

/**
 * Реестр болезней и общий вход для команды ГМа ({@code /rpmedicine disease}), docs/18_diseases.md.
 * <p>
 * Болезнь устроена по группе: у каждой группы свой движок (этапы 2–7 плана), здесь только общее: id, группа,
 * запись «что идёт у человека» ({@link Case}) и отсчёт времени до начала. Тяжесть 0–100, 0 — здоров.
 * Ядро без Minecraft.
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

    /** Болезнь в реестре. {@code stage} — этап плана, на котором появится движок; 0 — движок уже есть. */
    public record Disease(String id, Group group, int stage) {
        public boolean implemented() {
            return stage == 0;
        }
    }

    /** Что идёт у человека: болезнь, сколько ещё до начала, тяжесть. Сохраняется в {@code MedicalNbt}. */
    public static final class Case {
        public final String id;
        /** Секунд (сети) до начала; 0 — началась. Пока идёт отсчёт, болезни не видно. */
        public double delaySeconds;
        /** Тяжесть 0–100; на 0 запись удаляется. */
        public double level;
        /** Сколько секунд (сети) идёт с начала — для фаз движков. */
        public double elapsedSeconds;

        public Case(String id, double delaySeconds, double level) {
            this.id = id;
            this.delaySeconds = delaySeconds;
            this.level = level;
        }

        public boolean started() {
            return delaySeconds <= 0;
        }

        public Case copy() {
            Case c = new Case(id, delaySeconds, level);
            c.elapsedSeconds = elapsedSeconds;
            return c;
        }
    }

    /** Итог {@link #start}. */
    public enum Result { OK, UNKNOWN, NOT_IMPLEMENTED }

    private static final List<Disease> ALL;
    private static final Map<String, Disease> BY_ID = new LinkedHashMap<>();

    static {
        List<Disease> l = new ArrayList<>();
        // A. Алиментарные (этап 3)
        for (String id : new String[]{"scurvy", "protein_deficiency", "high_pressure", "kidney_stones", "overhydration",
                "stomach_injury", "anemia", "dehydration"}) l.add(new Disease(id, Group.A, 3));
        // B. Инфекции с курсом (этап 5)
        for (String id : new String[]{"cold", "flu", "pneumonia", "hepatitis", "tetanus", "rabies"}) l.add(new Disease(id, Group.B, 5));
        // C. Очаговые (этап 6; инфекция раны и сепсис уже есть в коде, команда-псевдоним — этап 2)
        for (String id : new String[]{"wound_infection", "sepsis"}) l.add(new Disease(id, Group.C, 2));
        for (String id : new String[]{"appendicitis", "peritonitis"}) l.add(new Disease(id, Group.C, 6));
        // D. Токсины (этап 7; уже существующие — псевдонимы этапа 2)
        for (String id : new String[]{"cyanide", "spoiled_blood", "overdose", "intoxication"}) l.add(new Disease(id, Group.D, 2));
        for (String id : new String[]{"food_poisoning", "radiation"}) l.add(new Disease(id, Group.D, 7));
        // E. Зависимости (этап 2)
        for (String id : new String[]{"addiction_opioid", "addiction_benzo", "addiction_alcohol", "addiction_nicotine",
                "addiction_caffeine", "addiction_stimulant"}) l.add(new Disease(id, Group.E, 2));
        // F. Приступы (этап 4; существующие — псевдонимы этапа 2)
        for (String id : new String[]{"seizure", "asthma_attack", "kidney_colic", "transfusion_reaction", "fibrillation", "faint"})
            l.add(new Disease(id, Group.F, 2));
        for (String id : new String[]{"migraine", "anaphylaxis"}) l.add(new Disease(id, Group.F, 4));
        // G. Вычисляемые (этап 2)
        for (String id : new String[]{"hypothermia", "heatstroke", "fever", "hypoxia", "glycemia", "concussion", "pain_shock"})
            l.add(new Disease(id, Group.G, 2));
        ALL = Collections.unmodifiableList(l);
        for (Disease d : l) BY_ID.put(d.id(), d);
    }

    public static List<Disease> all() {
        return ALL;
    }

    public static Disease find(String id) {
        return id == null ? null : BY_ID.get(id);
    }

    /** Поставить болезнь: запись с временем до начала и тяжестью. Повторная команда обновляет запись. */
    public static Result start(MedicalState m, String id, double delaySeconds, double level) {
        Disease d = find(id);
        if (d == null) return Result.UNKNOWN;
        if (!d.implemented()) return Result.NOT_IMPLEMENTED;
        double lv = Math.max(0, Math.min(100, level));
        if (lv <= 0) {
            m.diseases.remove(id);
            return Result.OK;
        }
        m.diseases.put(id, new Case(id, Math.max(0, delaySeconds), lv));
        return Result.OK;
    }

    /** Снять болезнь досрочно; true — была. */
    public static boolean clear(MedicalState m, String id) {
        return m.diseases.remove(id) != null;
    }

    public static int clearAll(MedicalState m) {
        int n = m.diseases.size();
        m.diseases.clear();
        return n;
    }

    /** Отсчёт времени до начала и учёт длительности; запись с нулевой тяжестью убирается. Каждый шаг, секунды сети. */
    public static void tick(MedicalState m, double dt) {
        if (m.diseases.isEmpty()) return;
        m.diseases.values().removeIf(c -> {
            if (c.delaySeconds > 0) c.delaySeconds = Math.max(0, c.delaySeconds - dt);
            else c.elapsedSeconds += dt;
            return c.level <= 0;
        });
    }
}
