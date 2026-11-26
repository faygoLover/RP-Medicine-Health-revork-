package faygolover.rpmedicine.core;

import java.util.Locale;
import java.util.Optional;

/**
 * Эффекты лекарств второго этапа (ТЗ второго этапа, п. 6). Лекарства из датапака {@code drugs} состоят из
 * этих эффектов. Одинаковые эффекты не складываются по силе, а продлеваются по времени.
 * Порядок (ordinal) используется в сохранении — новые добавлять в конец.
 */
public enum DrugEffect {
    /** Обезболивание: сила вычитается из боли. */
    ANALGESIA("analgesia"),
    /** Жаропонижающее: сила 0–1 — доля снятой лихорадки. */
    ANTIPYRETIC("antipyretic"),
    /** Антибиотик: сила — на сколько %/ч замедляется рост инфекции (10 → рост 4 %/ч становится −6 %/ч). */
    ANTIBIOTIC("antibiotic"),
    /** Седация: сила — ограничение сознания сверху (100 − сила), снижает болевой шок и пульс. */
    SEDATION("sedation"),
    /** Давление: сила — прибавка к давлению (может быть отрицательной). */
    PRESSURE("pressure"),
    /** Пульс: сила — прибавка к пульсу (может быть отрицательной). */
    HEART_RATE("heart_rate"),
    /** Угнетение дыхания: сила 0–1 — доля ослабления дыхания. */
    RESP_DEPRESSION("resp_depression"),
    /** Свёртывание (как транексамовая кислота): сила 0–1 — доля снижения кровотечения. */
    COAGULATION("coagulation"),
    /** Быстрее проходит контузия: сила — множитель скорости. */
    CONCUSSION_RELIEF("concussion_relief"),
    /** Яд для печени (передозировка парацетамола): сила — % повреждения печени в час (третий этап). */
    LIVER_TOXICITY("liver_toxicity"),
    /** Общий наркоз: без сознания, боль не чувствуется (третий этап, п. 3). */
    ANESTHESIA("anesthesia"),
    /** Местная анестезия: не общий эффект — ставится на часть тела, куда сделан укол; сила — доля оставшейся боли. */
    LOCAL_ANESTHESIA("local_anesthesia"),
    /** Иммуносупрессия: останавливает отторжение пересаженного органа (третий этап, п. 7.1). */
    IMMUNOSUPPRESSION("immunosuppression"),
    /** Инсулин: снижает сахар крови, ммоль/л в час (третий этап, п. 8). */
    INSULIN("insulin"),
    /** Антипсихотик (галоперидол): сила 0–1 — насколько приглушены галлюцинации RP Psyche; он же понемногу поднимает рассудок. */
    ANTIPSYCHOTIC("antipsychotic"),
    /** Снотворное (нитразепам): действует сразу после приёма, пока в крови; сон — RP Needs через RP Core. */
    HYPNOTIC("hypnotic"),
    /**
     * Антиаритмик (лидокаин): сила 1 — стандартная доза. Лечит ЖТ с пульсом и повышает шанс разряда при фибрилляции
     * (docs/17_resuscitation.md).
     */
    ANTIARRHYTHMIC("antiarrhythmic"),
    // ---- Боевые стимуляторы (docs/14_combat_stims.md, запрос 26.11). Отрицательная сила — обратное действие.
    /** Расход выносливости: доля экономии (0,2 — тратится на 20 % меньше, 1 — не тратится). */
    STAMINA_COST("stamina_cost"),
    /** Потолок выносливости: прибавка долей (0,3 — на 30 % выше). */
    STAMINA_MAX("stamina_max"),
    /** Восстановление выносливости: прибавка долей (1 — вдвое быстрее). */
    STAMINA_REGEN("stamina_regen"),
    /** Сила: урон в ближнем бою и ломание блоков, прибавка долей. */
    STRENGTH("strength"),
    /** Стресс растёт медленнее, доля 0–1 (RP Psyche: ждёт розетку Core, без неё не действует). */
    STRESS_RESIST("stress_resist"),
    /** Новые раны легче: доля 0–1 (отрицательная — тяжелее). */
    WOUND_RESIST("wound_resist"),
    /** Заживление: прибавка долей скорости (отрицательная — медленнее). */
    HEALING("healing"),
    /** Действия с предметами быстрее: доля 0–1. */
    ACTION_SPEED("action_speed"),
    /** Прицел ровнее: доля 0–1, на сколько меньше раскачка. */
    STEADY_AIM("steady_aim"),
    /** Дрожь рук: раскачка прицела 0–1. */
    TREMOR("tremor"),
    /** Туннельное зрение: тёмные края экрана 0–1. */
    TUNNEL_VISION("tunnel_vision"),
    /** Жажда: % воды в минуту. */
    THIRST("thirst"),
    /** Голод: ккал в минуту. */
    HUNGER("hunger"),
    /** Охлаждение: доля 0–1, насколько слабее жара (LSO или свои правила среды). */
    COOLING("cooling"),
    /** Согревание: доля 0–1, насколько слабее холод. */
    WARMING("warming"),
    /** Температура тела: сдвиг, °C (перегрев). */
    BODY_TEMP("body_temp"),
    /** Вес брони и переноска тел легче: доля 0–1. */
    BURDEN("burden"),
    /** Кислород при кровопотере (Перфторан): мозг страдает медленнее, доля 0–1. */
    OXYGEN("oxygen"),
    /** Аритмия: шанс сорваться в ЖТ за минуту (больное сердце — в фибрилляцию). */
    ARRHYTHMIA("arrhythmia"),
    /** Тошнота и рвота (сила больше 0 — тошнит). */
    NAUSEA("nausea"),
    /** Галлюцинации (RP Psyche): минус рассудок в минуту. */
    HALLUCINATION("hallucination");

    public static final DrugEffect[] VALUES = values();

    public final String id;

    DrugEffect(String id) {
        this.id = id;
    }

    public static Optional<DrugEffect> byId(String id) {
        String s = id.toLowerCase(Locale.ROOT);
        for (DrugEffect e : VALUES) if (e.id.equals(s)) return Optional.of(e);
        return Optional.empty();
    }

    public static DrugEffect byOrdinal(int i) {
        return i >= 0 && i < VALUES.length ? VALUES[i] : ANALGESIA;
    }

    /** Действующий эффект: сила, задержка до начала и оставшееся время, секунды. */
    public static final class Active {
        public double strength;
        public double delay;
        public double seconds;

        public Active(double strength, double delay, double seconds) {
            this.strength = strength;
            this.delay = delay;
            this.seconds = seconds;
        }

        public boolean working() {
            return delay <= 0 && seconds > 0;
        }

        public Active copy() {
            return new Active(strength, delay, seconds);
        }
    }
}
