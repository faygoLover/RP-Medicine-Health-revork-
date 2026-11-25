package faygolover.rpmedicine.core;

import java.util.random.RandomGenerator;
import java.util.SplittableRandom;

/** Что слой Minecraft сообщает физиологии за шаг пересчёта. */
public final class StepInput {
    /** Длительность шага, секунды. */
    public double dt = 0.5;
    public PatientTraits traits = PatientTraits.NONE;
    /** Игрок в сети (у заглушки false: заживление и восстановление не идут). */
    public boolean online = true;
    /**
     * Идёт ли время RP ({@code /rptime} RP Core). Стоит — замирает медленное: заживление, инфекции и сепсис, некроз,
     * время жгута, возраст повязок, порча органов, нехватка нутриентов; кровотечение, дыхание, боль, лекарства идут.
     */
    public boolean rpTime = true;
    /**
     * Сколько RP-секунд за реальную секунду идущего времени (RP Core {@code rpPerReal}: сутки ÷ длина суток × скорость).
     * Долгое (вещества) идёт по нему. По умолчанию — как при 3-часовых сутках.
     */
    public double rpScale = 8.0;

    /** Время тела по нынешним числам: при 3-часовых сутках = dt, при длинных сутках или ×0,5 — медленнее (слои 06.11). */
    // То же число, что RpCoreAPI.BODY_REFERENCE: ядро от RP Core не зависит, равенство держит тест bodyReferenceMatchesCore.
    public static final double REFERENCE_RP_SCALE = 8.0;
    /** RP-секунд в реальной секунде по длине суток без {@code /time speed}: так на паузе идут окна доз. */
    public double pauseRpScale = REFERENCE_RP_SCALE;

    /** Шаг долгих процессов (заживление, инфекции, органы, сахар, кровь, мозг, некроз), секунды «по нынешним числам». */
    public double bodyDt() {
        return dt * rpScale / REFERENCE_RP_SCALE;
    }

    /** Идёт ли «медленное время тела»: игрок в сети и время RP не стоит. */
    public boolean slow() {
        return online && rpTime;
    }
    /** Секунд бега за шаг и число прыжков. */
    public double sprintSeconds;
    public int jumps;
    /** Пройдено блоков по земле за шаг. */
    public double distance;
    /** Нечем дышать: под водой без воздуха, в стене. */
    public boolean suffocating;
    /** Стоит на месте или лежит (капельница идёт только так). */
    public boolean still = true;
    /** Во сколько раз быстрее идёт капельница и переливание (стойка, койка). */
    public double dripFactor = 1.0;
    /** Действует иссушение (ванильный эффект): некроз (третий этап, п. 5). */
    public boolean withering;
    /** Множители условий (больничная койка и т.п.): заживление, восстановление крови, восстановление мозга. */
    public double healFactor = 1.0;
    public double bloodRegenFactor = 1.0;
    public double brainRecoveryFactor = 1.0;
    /** Множители условий для инфекции: шанс заражения ран и сила иммунитета (койка). */
    public double infectionRiskFactor = 1.0;
    public double immunityFactor = 1.0;
    /** Сдвиг температуры тела от среды (переохлаждение, перегрев из LSO), °C. */
    public double ambientTempShift;
    /** Дышит кислородом (койка рядом с источником кислорода). */
    public boolean oxygen;
    /** Аппарат ИВЛ рядом (операционный стол): интубированного вентилирует полностью. */
    public boolean ventilator;
    /** Вода 0–1 (своя жажда или LSO) и сытость 0–1 (ванильная еда). */
    public double hydration = 1.0;
    public double satiety = 1.0;
    /** Баланс энергии от мода питания −1 (сильный недобор) … +1 (избыток); 0 — нет мода или баланс (Вес 2.0). */
    public double energyBalance;
    public RandomGenerator random = new SplittableRandom();

    public StepInput() {}

    public StepInput(double dt) {
        this.dt = dt;
    }
}
