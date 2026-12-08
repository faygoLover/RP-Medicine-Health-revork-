package faygolover.rpmedicine.core;

import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * Препарат из датапака {@code drugs} (ТЗ второго этапа, п. 6): форма, эффекты дозы, предел доз за
 * окно времени и эффекты передозировки. Без Minecraft — описание читает слой датапака.
 *
 * @param doseLimit         сколько доз можно за окно (0 — без предела)
 * @param doseWindowSeconds окно, секунды в сети
 * @param overdoseArrestChance шанс остановки дыхания при передозировке
 * @param opioid            опиат: вместе с седацией угнетает дыхание, снимается налоксоном
 */
public record Drug(String id, Form form, List<Dose> effects, int doseLimit, double doseWindowSeconds, List<Dose> overdose,
                   double overdoseArrestChance, boolean opioid, Special special, Substance substance, double substanceAmount,
                   Kinetics kinetics, Stim stim) implements Treatments.Extra {

    public Drug(String id, Form form, List<Dose> effects, int doseLimit, double doseWindowSeconds, List<Dose> overdose,
                double overdoseArrestChance, boolean opioid, Special special, Substance substance, double substanceAmount,
                Kinetics kinetics) {
        this(id, form, effects, doseLimit, doseWindowSeconds, overdose, overdoseArrestChance, opioid, special, substance, substanceAmount,
                kinetics, null);
    }

    public Drug(String id, Form form, List<Dose> effects, int doseLimit, double doseWindowSeconds, List<Dose> overdose,
                double overdoseArrestChance, boolean opioid, Special special, Substance substance, double substanceAmount) {
        this(id, form, effects, doseLimit, doseWindowSeconds, overdose, overdoseArrestChance, opioid, special, substance, substanceAmount,
                Kinetics.AUTO);
    }

    public Drug(String id, Form form, List<Dose> effects, int doseLimit, double doseWindowSeconds, List<Dose> overdose,
                double overdoseArrestChance, boolean opioid, Special special) {
        this(id, form, effects, doseLimit, doseWindowSeconds, overdose, overdoseArrestChance, opioid, special,
                opioid ? Substance.OPIOID : null, opioid ? 1.0 : 0);
    }


    /** Форма: таблетки (только в сознании), укол, капельница (пациент на месте), наружно (на часть тела). */
    public enum Form {
        PILL, INJECTION, DRIP, TOPICAL;

        public static Optional<Form> byId(String id) {
            String s = id.toLowerCase(Locale.ROOT);
            for (Form f : values()) if (f.name().toLowerCase(Locale.ROOT).equals(s)) return Optional.of(f);
            return Optional.empty();
        }
    }

    /** Особое действие, кроме эффектов. */
    public enum Special {
        NONE, OPIOID_ANTIDOTE, ANTISEPTIC, ANTIBIOTIC_OINTMENT,
        /** Глюкоза: сахар крови сразу выше (третий этап, п. 8). */
        GLUCOSE,
        /** Регенератин (П11): снимает долю следов травм с той части, куда укол. */
        REGENERINE,
        /** Холодный пакет: ушибы части болят меньше и проходят быстрее (запрос 08.12). */
        COLD_PACK,
        /** Разогревающая мазь: то же для забитых мышц. Растяжение и надрыв не лечит. */
        WARMING_OINTMENT;

        public static Optional<Special> byId(String id) {
            String s = id.toLowerCase(Locale.ROOT);
            for (Special f : values()) if (f.name().toLowerCase(Locale.ROOT).equals(s)) return Optional.of(f);
            return Optional.empty();
        }
    }

    /**
     * Препарат в крови (решения, п. 1.16): полувыведение (с; 0 — по самому долгому эффекту), ниже какого уровня
     * (в стандартных дозах) уже не действует, с какого — передозировка, сколько мг в дозе и единица для ГМа.
     */
    public record Kinetics(double halfLife, double minLevel, double overdoseLevel, double mgPerDose, String unit) {
        public static final Kinetics AUTO = new Kinetics(0, 0.2, 0, 0, "mg");
    }

    /** Полувыведение, секунды в сети. */
    public double halfLife() {
        if (kinetics.halfLife() > 0) return kinetics.halfLife();
        double longest = 60;
        for (Dose d : effects) longest = Math.max(longest, d.delay() + d.seconds());
        // От 1 дозы до порога действия 0,2 — около 2,3 полувыведения: держится примерно как раньше.
        return longest / 2.3;
    }

    /** С какого уровня в крови — передозировка (в стандартных дозах). */
    public double overdoseLevel() {
        if (kinetics.overdoseLevel() > 0) return kinetics.overdoseLevel();
        return doseLimit > 0 ? doseLimit + 0.5 : 2.5;
    }

    /** Эффект дозы: сила, задержка до начала и длительность, секунды. */
    public record Dose(DrugEffect effect, double strength, double delay, double seconds) {}

    /** Боевой стимулятор: одноразовая ручка без выбора дозы и мини-игры, действие по времени, а не по уровню в крови. */
    public boolean combat() {
        return stim != null;
    }

    /**
     * Боевой стимулятор (docs/14_combat_stims.md, запрос 26.11). Основное действие — {@link #effects()} (задержка и
     * длительность от укола), свой откат — {@code after} (задержка от укола, сдвигается продлением), общий откат
     * «отходняк» — доля {@code comedown} от настроек, нагрузка на сердце — {@code heartLoad}. Предел доз, окно и
     * передозировка — обычные поля препарата. {@code lottery} — исходы Обдолбоса (null — нет).
     *
     * @param seconds обычная длительность действия, с: повторная доза продлевает на её долю
     */
    public record Stim(double seconds, List<Dose> after, double comedown, double heartLoad, Lottery lottery) {}

    /** Исходы Обдолбоса: таблица шансов и свои списки хороших и плохих эффектов (каждый — набор доз). */
    public record Lottery(List<Outcome> outcomes, List<List<Dose>> good, List<List<Dose>> bad) {}

    /** Исход: вес в таблице, сколько хороших и плохих, или смерть. */
    public record Outcome(double weight, int good, int bad, boolean death) {}
}
