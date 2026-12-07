package faygolover.rpmedicine.core;

import java.util.function.Consumer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Полное медицинское состояние человека: части тела и физиология. Хранится на сервере у игрока
 * (capability) и у заглушки. Время — секунды в сети.
 */
public final class MedicalState {
    /**
     * Ритм сердца. Порядок (ordinal) хранится в сохранении — новые значения только в конец.
     * {@code ARREST} — асистолия (старые сохранения читаются так же); {@code PEA} — электрическая активность без
     * пульса; {@code VT} — желудочковая тахикардия с пульсом (docs/17_resuscitation.md).
     */
    public enum Heart {
        NORMAL, FIBRILLATION, ARREST, PEA, VT;

        /** Сердце качает кровь: синус или ЖТ с пульсом. */
        public boolean beating() {
            return this == NORMAL || this == VT;
        }

        public static Heart byOrdinal(int i) {
            return i >= 0 && i < values().length ? values()[i] : NORMAL;
        }
    }

    public enum Pneumo {
        NONE, OPEN, TENSION;

        public static Pneumo byOrdinal(int i) {
            return i >= 0 && i < values().length ? values()[i] : NONE;
        }
    }

    /** Лежачий: обморок (без таймера), нокдаун (таймер — мозг), клиническая смерть. */
    public enum Down {
        NONE, FAINT, KNOCKDOWN, CLINICAL;

        public static Down byOrdinal(int i) {
            return i >= 0 && i < values().length ? values()[i] : NONE;
        }
    }

    public final BodyPartState[] parts = new BodyPartState[BodyPart.VALUES.length];

    // Кровь
    public double weightKg;
    public double heightCm;
    /** Доля жира, % (телосложение, ИМТ). */
    public double bodyFat = 20;
    /** Сила 0–10 (RP Perks через Core; без него — 4): не сохраняется, ставится каждый шаг. */
    public int strength = 4;
    /** Объём в сосудах, мл, включая физраствор. */
    public double bloodVolume;
    /** Сколько из объёма — физраствор, мл. */
    public double saline;
    /** Осталось влить физраствора, мл, и скорость, мл/с. */
    public double salineDripRemaining;
    public double salineDripRate;

    // Сердце и давление
    public Heart heart = Heart.NORMAL;
    public double fibrillationSeconds;
    public double lowPressureSeconds;
    public double pressure;
    public double heartRate;

    // Дыхание
    public double respRate;
    public double spo2;
    public boolean respiratoryArrest;
    /** Воздуховод установлен (держится, пока человек без сознания). */
    public boolean airway;
    /** Интубирован (третий этап, п. 3): дыхательные пути открыты, мешок или стол вентилируют полностью. */
    public boolean intubated;
    /** Дышит кислородом (койка у баллона, операционный стол): не сохраняется, ставится каждый шаг — для осмотра (замечание живого теста 30). */
    public boolean onOxygen;
    /** Зафиксирован на столе с фиксацией: не встаёт, руки не действуют, можно то, что требует пациента без сознания. */
    public boolean restrained;
    /** Осталось секунд вентиляции мешком Амбу и СЛР (продлеваются, пока медик удерживает действие). */
    public double ambuSeconds;
    public double cprSeconds;
    /** Секунд после последней компрессии: разряд дефибриллятора — после цикла СЛР, не одновременно (замечание 15). */
    public double cprRecentSeconds;
    /** Накоплено секунд СЛР для броска на запуск сердца. */
    public double cprAccum;
    /** Остановка сердца: лёгкие «заряжены» вдохами Амбу ещё столько секунд (чередование 30:2 в одиночку). Не в NBT. */
    public double ventChargeSeconds;
    /** Точность последнего нажатия СЛР 0–1 с учётом силы и ошибки; -1 — неизвестна (берётся по остатку СЛР). Не в NBT. */
    public double cprQuality = -1;
    /** Уровень медицины того, кто реанимирует (СЛР, разряд); -1 — неизвестен (множитель 1). Не в NBT. */
    public int resusLevel = -1;
    /** Прострел боли: ещё столько секунд не бежит, прицел дёргается (docs/19_pain.md). Не в NBT. */
    public double flinchSeconds;
    /**
     * До какого времени (мс настоящего времени) внешнее кровотечение ран остановлено: «Свернуть кровь» Гемокинеза
     * RP Paranormal через {@code RpCoreAPI.stanchBleeding} (Core 0.17.7). Раны не заживают, внутреннее не трогается.
     */
    public long stanchedUntil;
    public double hypoxiaSeconds;

    // Боль
    /** Боль после обезболивания и адреналина, 0–100. */
    public double pain;
    /** Боль без учёта обезболивания. */
    public double rawPain;
    public double adrenalineSeconds;
    public double adrenalineInjectionSeconds;
    public double painkillerSeconds;
    public double painkillerDelay;
    public double morphineSeconds;
    public double morphineDelay;
    public double morphineOverdoseSeconds;
    public double txaSeconds;
    /** Набор стабилизации: сколько ещё действует; применён ли в этом нокдауне. */
    public double stabilizedSeconds;
    public boolean stabilizationUsed;
    public double shockAccum;
    public double shockLimit;
    public boolean painShock;

    // Сознание и мозг
    public double consciousness;
    public double brain;
    public double concussion;
    public double concussionKoSeconds;
    public double postClinicalSeconds;

    // Грудь
    public Pneumo pneumo = Pneumo.NONE;
    /** Секунд до перехода открытого пневмоторакса в напряжённый. */
    public double pneumoTimer;
    /** Развитие напряжённого пневмоторакса 0–1 (1 — остановка сердца). */
    public double tensionProgress;

    // Лежачий
    public Down down = Down.NONE;
    /** Таймер пробуждения, секунды; отрицательный — не запущен. */
    public double wakeSeconds = -1;
    /** Нокдаун после клинической смерти идёт без таймера (п. 5.4 ТЗ), пока сердце снова не встанет. */
    public boolean knockdownNoTimer;
    /** Сколько секунд в сети человек лежит (обморок, нокдаун, клиническая смерть) — для судмед-осмотра. */
    public double downSeconds;
    /** Чужое лечение (зелья, другие моды): секунды ускоренного заживления. */
    public double healBoostSeconds;

    // Второй этап: инфекция, температура, лекарства
    /** Сепсис 0–100. */
    public double sepsis;
    /** Температура тела, °C. */
    public double bodyTemp;
    /** Испорченная кровь: сколько ещё секунд она питает сепсис. */
    public double spoiledBloodSeconds;
    /** Группа крови (null — не задана). Как рост и вес, переживает смерть. */
    public BloodType bloodType;
    /** Переливание крови: осталось влить, мл, и скорость, мл/с; группа и годность пакета. */
    public double bloodDripRemaining;
    public double bloodDripRate;
    public BloodType bloodDripType;
    public boolean bloodDripSpoiled;
    /** Венозный катетер (замечание 35): часть тела (ordinal BodyPart) или -1. Через него капает со стойки. */
    public int catheterPart = -1;
    /** Реакция на несовместимую кровь: осталось секунд. */
    public double transfusionReactionSeconds;
    /** Вода 0–100: копия из мода питания (RP Culinary) или LSO; без них — 100. */
    public double thirst = 100;
    /** {@code /rptime} для вышедших игроков: сколько часов голода и жажды прокрутить при входе. */
    public double pendingFoodHours;
    /** Повреждение органов 0–100 (третий этап, п. 2), по {@link Organ#ordinal()}. */
    public final double[] organs = new double[Organ.COUNT];
    /** Изъятые органы: биты {@link Organ#bit()}. */
    public int organsMissing;
    /** Пересаженные органы с несовместимой кровью: отторжение (биты {@link Organ#bit()}). */
    public int organRejection;
    /** Сахар крови, ммоль/л (имеет значение у диабетика; третий этап, п. 8). */
    public double bloodSugar = Metabolism.NORMAL_SUGAR;
    /** Вещества (третий этап, п. 9): толерантность 0–100, зависимость (биты), RP-секунд в сети с последней дозы. */
    public final double[] tolerance = new double[Substance.VALUES.length];
    public int dependence;
    public final double[] sinceDose = new double[Substance.VALUES.length];
    /** Биты веществ: перк уже поставил стартовую зависимость (один раз); след прошедшей зависимости. Переживают смерть. */
    public int substancePerk, substanceTrace;
    /** Не сохраняются, ставятся каждый шаг: «Стойкий организм», RP-время на паузе (ломка стоит). */
    public boolean resistant, timePaused;
    /** Какие вещества сейчас поддержаны чертой (Алкоголик, Курильщик, Кофеин). Обновляется каждый шаг, в NBT не пишется. */
    public int substanceTraits;
    /** Опьянение 0–100; судороги (ломка алкоголя), секунд. */
    public double intoxication;
    /** Сколько ещё секунд действует стимулятор (уснуть нельзя). */
    public double stimulantSeconds;
    /** Прибавка к пульсу от стресса (RP Psyche); ставит сервер на каждом шаге, не сохраняется. */
    public double stressHeartRate;
    public double seizureSeconds;
    /** Капсула с цианидом (замечание 9): секунд с момента, как раскусил; меньше 0 — не было. */
    public double cyanideSeconds = -1;
    /** Обдолбос, исход «смерть» (запрос 26.11): секунд с укола (меньше 0 — нет) и когда начнётся тошнота. Не лечится. */
    public double doomSeconds = -1;
    public double doomOnset;
    /** Правила тела от других модов (RP Boss через RP Core): маска {@link BodyRules}, ставит сервер, не сохраняется. */
    public transient int forbidden;
    /** Жажда от стимуляторов без RP Culinary: накопленные доли очка воды LSO (не сохраняется). */
    public transient double stimThirstAcc;
    /** Свой множитель живучести игрока (запрос 26.11, команда {@code toughness}): урон делится на конфиг × этот. Переживает смерть. */
    public double toughness = 1;
    /** Жгут на шее (замечание 35): какой (NONE — нет) и сколько секунд затянут. */
    public BodyPartState.Tourniquet neckTourniquet = BodyPartState.Tourniquet.NONE;
    public double neckTourniquetSeconds;
    /**
     * Питание: запасы белков, жиров, углеводов, витаминов 0–120 — копия из мода питания (RP Culinary) перед каждым
     * шагом. {@link #nutritionKnown} — копия есть (без мода питания нехватки и баланса нет); плохой аппетит — оттуда же.
     */
    public final double[] nutrients = {60, 60, 60, 60};
    public boolean nutritionKnown;
    public boolean poorAppetite;
    /** Обморок по вызову (голодный, от жажды — RP Culinary через RP Core): ещё секунд без сознания. */
    public double faintSeconds;
    /** Астма (особенность «Астматик», 0.7.0): нагрузка 0–100 (бег), идёт ли приступ, сколько ещё действует ингалятор. */
    public double asthmaLoad, asthmaAttackSeconds, inhalerSeconds;
    /** Последствия питания от RP Culinary, тяжесть 0–1 ({@link NutritionConditions}); сохраняется. */
    public final double[] cond = new double[NutritionConditions.COUNT];
    /** Кровь в моче после приступа камней (видно медику), секунды. */
    public double hematuriaSeconds;
    /** Гемофоб видит кровь — паника, секунды. */
    public double panicSeconds;
    /** Удачливый: сколько секунд ещё ждать следующего везения с раной (не сохраняется). */
    public double luckCooldown;
    /** Ампутант уже выбрал, какой конечности нет (сохраняется). */
    public boolean amputeeDone;
    /** Какой конечности нет у Ампутанта (id части); пусто — не выбрал или сохранение до 0.9.5.1. */
    public String amputeePart = "";
    /** Тошнота от отравления и до следующей рвоты, секунд (не сохраняется: короткое). */
    public double nauseaSeconds;
    public double vomitTimer;
    /** Кружение (как в MGS3): голова кружится ещё секунд; через сколько стошнит (0 — нет); перерыв до следующей рвоты. Не сохраняется. */
    public double dizzySeconds;
    public double spinVomitIn;
    public double spinVomitCooldown;
    /** Глухота после взрыва (баротравма), секунд. */
    public double deafSeconds;
    // Следы травм (П11): сколько RP-секунд ещё «свежее» прошлое сотрясение; сколько ещё ноют старые раны;
    // накопленная нагрузка бегом; применён ли стартовый набор перка «Лицо со шрамом».
    public double concussionRecent;
    public double acheSeconds;
    public double sprintLoad;
    public boolean scarredApplied;
    /** Головная боль от следов на голове, секунд осталось (для жалобы). Не сохраняется. */
    public double headacheSeconds;
    /**
     * Состояние тела по нормам RP Core (с гистерезисом) от мода питания; null — вес никто не ведёт, считается по
     * своим росту, весу и жиру. Не сохраняется.
     */
    public faygolover.rpcore.api.BodyNorms.BodyState bodyState;
    /** Сухая масса на квадрат роста против нормы пола (1 — норма, ≥ 1,1 — «мускулистый»). Не сохраняется. */
    public double leanIndex = 1;
    /** Сытость 0–1 с прошлого шага (для эффектов следов на животе). Не сохраняется. */
    public double satiety = 1.0;
    /** Болезни, которые накинул ГМ или которые начались сами (docs/18_diseases.md): id → запись. Сохраняется. */
    public final LinkedHashMap<String, Diseases.Case> diseases = new LinkedHashMap<>();
    /**
     * Сдвиги от болезней: считаются каждый шаг в {@link Diseases#tick}, не сохраняются. Температура °C, SpO₂ (потолок вниз),
     * давление мм рт. ст., пульс и дыхание в минуту, множитель заживления; нижняя граница последствий питания 0–1.
     */
    public transient double dsTemp, dsSpo2Drop, dsPressure, dsHr, dsRr;
    public transient double dsHeal = 1;
    public final transient double[] condFloor = new double[NutritionConditions.COUNT];
    /** Острая боль от манипуляций (вправление, пинцет) и сколько ещё секунд. */
    public double acutePain;
    public double acutePainSeconds;
    /** Опиаты из датапака (трамадол и т.п.): сколько ещё действуют — для налоксона и угнетения дыхания с седацией. */
    public double opioidSeconds;
    /** Дозы препаратов в окне: id препарата → сколько секунд в сети осталось каждой дозе до выхода из окна. */
    public final Map<String, List<Double>> doses = new HashMap<>();
    /** Действующие эффекты лекарств из датапака. */
    public final EnumMap<DrugEffect, DrugEffect.Active> effects = new EnumMap<>(DrugEffect.class);
    /** Препараты в крови (решения, п. 1.16). */
    public final LinkedHashMap<String, DrugLevels.Level> drugLevels = new LinkedHashMap<>();
    /** Эффекты от препаратов в крови — пересчитываются каждый шаг. */
    public final EnumMap<DrugEffect, Double> pkEffects = new EnumMap<>(DrugEffect.class);
    /** Действующие боевые стимуляторы (запрос 26.11): id препарата → время с укола, продление, передозировка. */
    public final LinkedHashMap<String, Stims.Active> stims = new LinkedHashMap<>();
    /** Непрерывный урон одного правила (Жарка, Иней): какое правило, когда начался и когда был последний удар, секунды. Не сохраняется. */
    public String exposureRule;
    public double exposureStart;
    public double exposureLast;

    public MedicalState() {
        for (BodyPart p : BodyPart.VALUES) parts[p.ordinal()] = new BodyPartState(p);
        reset(MedicalSettings.get());
    }

    public MedicalState(MedicalSettings s) {
        for (BodyPart p : BodyPart.VALUES) parts[p.ordinal()] = new BodyPartState(p);
        reset(s);
    }

    public BodyPartState part(BodyPart p) {
        return parts[p.ordinal()];
    }

    /** Объём крови по анкете тела RP Core (Надлер: пол, рост, вес), мл; 0 — анкеты нет, по весу как раньше. Не сохраняется. */
    public double profileBloodMl;
    /** Выносливость, которую ещё надо отдать моду выносливости (стимуляторы, адреналин); не сохраняется. */
    public double pendingStamina;

    public double normalBlood(MedicalSettings s) {
        return profileBloodMl > 0 ? profileBloodMl : s.normalBlood(weightKg);
    }

    /** Доля объёма от нормы. */
    public double bloodFraction(MedicalSettings s) {
        return bloodVolume / normalBlood(s);
    }

    /** Доля крови, переносящей кислород (физраствор кислород не несёт). */
    public double oxygenCapacity(MedicalSettings s) {
        return Math.max(0, bloodVolume - saline) / normalBlood(s);
    }

    /** Полный сброс к здоровому состоянию (после смерти и по команде ГМа). Рост и вес сохраняются. */
    /** Лечение ГМа: всё как при {@link #reset}, но отметки применённого перка и след остаются — иначе зависимость вернётся. */
    public void resetKeepingHistory(MedicalSettings s) {
        int perk = substancePerk, trace = substanceTrace;
        reset(s);
        substancePerk = perk;
        substanceTrace = trace;
    }

    public void reset(MedicalSettings s) {
        if (weightKg <= 0) weightKg = s.defaultWeightKg;
        if (heightCm <= 0) heightCm = s.defaultHeightCm;
        for (BodyPartState ps : parts) ps.clear();
        bloodVolume = normalBlood(s);
        saline = 0;
        salineDripRemaining = 0;
        salineDripRate = 0;
        heart = Heart.NORMAL;
        fibrillationSeconds = 0;
        lowPressureSeconds = 0;
        pressure = s.normalPressure;
        heartRate = s.normalHeartRate;
        respRate = s.normalRespRate;
        spo2 = s.spo2Normal;
        respiratoryArrest = false;
        airway = false;
        intubated = false;
        restrained = false;
        ambuSeconds = 0;
        cprSeconds = 0;
        cprAccum = 0;
        ventChargeSeconds = 0;
        cprQuality = -1;
        resusLevel = -1;
        flinchSeconds = 0;
        stanchedUntil = 0;
        hypoxiaSeconds = 0;
        pain = 0;
        rawPain = 0;
        adrenalineSeconds = 0;
        adrenalineInjectionSeconds = 0;
        painkillerSeconds = 0;
        painkillerDelay = 0;
        morphineSeconds = 0;
        morphineDelay = 0;
        morphineOverdoseSeconds = 0;
        txaSeconds = 0;
        stabilizedSeconds = 0;
        stabilizationUsed = false;
        shockAccum = 0;
        shockLimit = 0;
        painShock = false;
        asthmaLoad = 0;
        asthmaAttackSeconds = 0;
        inhalerSeconds = 0;
        panicSeconds = 0;
        Arrays.fill(cond, 0);
        hematuriaSeconds = 0;
        consciousness = 100;
        brain = 100;
        concussion = 0;
        concussionKoSeconds = 0;
        postClinicalSeconds = 0;
        pneumo = Pneumo.NONE;
        pneumoTimer = 0;
        tensionProgress = 0;
        down = Down.NONE;
        wakeSeconds = -1;
        knockdownNoTimer = false;
        downSeconds = 0;
        healBoostSeconds = 0;
        sepsis = 0;
        bodyTemp = s.normalBodyTemp;
        spoiledBloodSeconds = 0;
        bloodDripRemaining = 0;
        bloodDripRate = 0;
        bloodDripType = null;
        bloodDripSpoiled = false;
        catheterPart = -1;
        transfusionReactionSeconds = 0;
        opioidSeconds = 0;
        acutePain = 0;
        acutePainSeconds = 0;
        thirst = 100;
        nauseaSeconds = 0;
        vomitTimer = 0;
        dizzySeconds = 0;
        spinVomitIn = 0;
        spinVomitCooldown = 0;
        deafSeconds = 0;
        Arrays.fill(organs, 0);
        organsMissing = 0;
        organRejection = 0;
        bloodSugar = Metabolism.NORMAL_SUGAR;
        Arrays.fill(tolerance, 0);
        Arrays.fill(sinceDose, 0);
        dependence = 0;
        substancePerk = 0;
        substanceTrace = 0;
        intoxication = 0;
        stimulantSeconds = 0;
        seizureSeconds = 0;
        cyanideSeconds = -1;
        doomSeconds = -1;
        doomOnset = 0;
        neckTourniquet = BodyPartState.Tourniquet.NONE;
        neckTourniquetSeconds = 0;
        Arrays.fill(nutrients, 60);
        faintSeconds = 0;
        concussionRecent = 0;
        acheSeconds = 0;
        sprintLoad = 0;
        doses.clear();
        effects.clear();
        drugLevels.clear();
        pkEffects.clear();
        stims.clear();
        diseases.clear();
    }

    /** Лечение части или всего тела командой ГМа: убирает травмы, но не сбрасывает лекарства. */
    public void healPart(BodyPart p) {
        BodyPartState ps = part(p);
        ps.clear();
        for (Organ o : Organ.VALUES) {
            if (o.part == p) {
                organs[o.ordinal()] = 0;
                organsMissing &= ~o.bit();
                organRejection &= ~o.bit();
            }
        }
        if (p == BodyPart.CHEST) {
            pneumo = Pneumo.NONE;
            pneumoTimer = 0;
            tensionProgress = 0;
        }
    }

    public boolean isDown() {
        return down != Down.NONE;
    }

    public boolean isUnconscious() {
        return down != Down.NONE;
    }

    /**
     * «Спящий режим»: здоровый человек без ран и отклонений, физиологию считать не нужно.
     * Проверка дешёвая — вызывается каждый шаг.
     */
    public boolean isQuiet(MedicalSettings s) {
        if (down != Down.NONE || heart != Heart.NORMAL || pneumo != Pneumo.NONE || respiratoryArrest) return false;
        if (asthmaLoad > 0 || asthmaAttackSeconds > 0 || inhalerSeconds > 0 || panicSeconds > 0 || hematuriaSeconds > 0) return false;
        for (double c : cond) if (c > 0) return false;
        for (BodyPartState ps : parts) if (!ps.isHealthy()) return false;
        if (bloodVolume < normalBlood(s) - 0.5 || saline > 0 || salineDripRemaining > 0) return false;
        if (brain < 100 || concussion > 0 || concussionKoSeconds > 0 || postClinicalSeconds > 0) return false;
        // Следы травм: ноют, болит голова, «свежее» сотрясение — шаг нужен (П11).
        if (acheSeconds > 0 || concussionRecent > 0 || Scars.anyMarked(this, s)) return false;
        if (adrenalineSeconds > 0 || adrenalineInjectionSeconds > 0 || painkillerSeconds > 0 || morphineSeconds > 0
                || morphineOverdoseSeconds > 0 || txaSeconds > 0 || stabilizedSeconds > 0 || ambuSeconds > 0 || cprSeconds > 0 || ventChargeSeconds > 0) return false;
        if (pain > 0 || shockAccum > 0 || painShock || healBoostSeconds > 0) return false;
        if (bloodDripRemaining > 0 || transfusionReactionSeconds > 0) return false;
        if (opioidSeconds > 0 || !doses.isEmpty() || acutePainSeconds > 0) return false;
        if (!stims.isEmpty() || doomSeconds >= 0) return false;
        if (nauseaSeconds > 0 || deafSeconds > 0 || dizzySeconds > 0 || spinVomitCooldown > 0) return false;
        if (organsMissing != 0 || intubated || !diseases.isEmpty()) return false;
        // Вещества идут шагом (А7): трезвеет, толерантность спадает, ломка.
        if (dependence != 0 || intoxication > 0 || seizureSeconds > 0) return false;
        for (double v : tolerance) if (v > 0) return false;
        for (double d : organs) if (d > 0) return false;
        if (thirst < s.dehydrationThreshold * 100) return false;
        if (sepsis > 0 || spoiledBloodSeconds > 0 || !effects.isEmpty() || Math.abs(bodyTemp - s.normalBodyTemp) > 0.05) return false;
        return Math.abs(pressure - s.normalPressure) < 0.5 && Math.abs(heartRate - s.normalHeartRate) < 0.5
                && Math.abs(respRate - s.normalRespRate) < 0.5 && Math.abs(spo2 - s.spo2Normal) < 0.5
                && consciousness >= 99.5;
    }

    public double totalExternalBleed(MedicalSettings s) {
        double sum = 0;
        for (BodyPartState ps : parts) sum += Physiology.partExternalBleed(this, ps, s);
        return sum;
    }

    public double totalInternalBleed() {
        double sum = 0;
        for (BodyPartState ps : parts) sum += ps.internalBleed;
        return sum;
    }

    public void forEachWound(Consumer<Wound> c) {
        for (BodyPartState ps : parts) ps.wounds.forEach(c);
    }

    public MedicalState copy() {
        MedicalState m = new MedicalState(MedicalSettings.get());
        m.copyFrom(this);
        return m;
    }

    public void copyFrom(MedicalState o) {
        for (int i = 0; i < parts.length; i++) parts[i].copyFrom(o.parts[i]);
        weightKg = o.weightKg;
        heightCm = o.heightCm;
        bodyFat = o.bodyFat;
        strength = o.strength;
        bloodVolume = o.bloodVolume;
        saline = o.saline;
        salineDripRemaining = o.salineDripRemaining;
        salineDripRate = o.salineDripRate;
        heart = o.heart;
        fibrillationSeconds = o.fibrillationSeconds;
        lowPressureSeconds = o.lowPressureSeconds;
        pressure = o.pressure;
        heartRate = o.heartRate;
        respRate = o.respRate;
        spo2 = o.spo2;
        respiratoryArrest = o.respiratoryArrest;
        airway = o.airway;
        intubated = o.intubated;
        onOxygen = o.onOxygen;
        restrained = o.restrained;
        ambuSeconds = o.ambuSeconds;
        cprSeconds = o.cprSeconds;
        cprAccum = o.cprAccum;
        ventChargeSeconds = o.ventChargeSeconds;
        cprQuality = o.cprQuality;
        resusLevel = o.resusLevel;
        flinchSeconds = o.flinchSeconds;
        stanchedUntil = o.stanchedUntil;
        hypoxiaSeconds = o.hypoxiaSeconds;
        pain = o.pain;
        rawPain = o.rawPain;
        adrenalineSeconds = o.adrenalineSeconds;
        adrenalineInjectionSeconds = o.adrenalineInjectionSeconds;
        painkillerSeconds = o.painkillerSeconds;
        painkillerDelay = o.painkillerDelay;
        morphineSeconds = o.morphineSeconds;
        morphineDelay = o.morphineDelay;
        morphineOverdoseSeconds = o.morphineOverdoseSeconds;
        txaSeconds = o.txaSeconds;
        stabilizedSeconds = o.stabilizedSeconds;
        stabilizationUsed = o.stabilizationUsed;
        shockAccum = o.shockAccum;
        shockLimit = o.shockLimit;
        painShock = o.painShock;
        asthmaLoad = o.asthmaLoad;
        asthmaAttackSeconds = o.asthmaAttackSeconds;
        inhalerSeconds = o.inhalerSeconds;
        panicSeconds = o.panicSeconds;
        amputeeDone = o.amputeeDone;
        amputeePart = o.amputeePart;
        System.arraycopy(o.cond, 0, cond, 0, cond.length);
        hematuriaSeconds = o.hematuriaSeconds;
        profileBloodMl = o.profileBloodMl;
        consciousness = o.consciousness;
        brain = o.brain;
        concussion = o.concussion;
        concussionKoSeconds = o.concussionKoSeconds;
        postClinicalSeconds = o.postClinicalSeconds;
        pneumo = o.pneumo;
        pneumoTimer = o.pneumoTimer;
        tensionProgress = o.tensionProgress;
        down = o.down;
        wakeSeconds = o.wakeSeconds;
        knockdownNoTimer = o.knockdownNoTimer;
        downSeconds = o.downSeconds;
        healBoostSeconds = o.healBoostSeconds;
        sepsis = o.sepsis;
        bodyTemp = o.bodyTemp;
        spoiledBloodSeconds = o.spoiledBloodSeconds;
        bloodType = o.bloodType;
        bloodDripRemaining = o.bloodDripRemaining;
        bloodDripRate = o.bloodDripRate;
        bloodDripType = o.bloodDripType;
        bloodDripSpoiled = o.bloodDripSpoiled;
        catheterPart = o.catheterPart;
        transfusionReactionSeconds = o.transfusionReactionSeconds;
        opioidSeconds = o.opioidSeconds;
        acutePain = o.acutePain;
        acutePainSeconds = o.acutePainSeconds;
        nauseaSeconds = o.nauseaSeconds;
        vomitTimer = o.vomitTimer;
        deafSeconds = o.deafSeconds;
        System.arraycopy(o.organs, 0, organs, 0, Organ.COUNT);
        organsMissing = o.organsMissing;
        organRejection = o.organRejection;
        bloodSugar = o.bloodSugar;
        System.arraycopy(o.tolerance, 0, tolerance, 0, tolerance.length);
        System.arraycopy(o.sinceDose, 0, sinceDose, 0, sinceDose.length);
        dependence = o.dependence;
        substancePerk = o.substancePerk;
        substanceTrace = o.substanceTrace;
        resistant = o.resistant;
        substanceTraits = o.substanceTraits;
        timePaused = o.timePaused;
        intoxication = o.intoxication;
        stimulantSeconds = o.stimulantSeconds;
        seizureSeconds = o.seizureSeconds;
        cyanideSeconds = o.cyanideSeconds;
        doomSeconds = o.doomSeconds;
        doomOnset = o.doomOnset;
        toughness = o.toughness;
        neckTourniquet = o.neckTourniquet;
        neckTourniquetSeconds = o.neckTourniquetSeconds;
        System.arraycopy(o.nutrients, 0, nutrients, 0, nutrients.length);
        nutritionKnown = o.nutritionKnown;
        poorAppetite = o.poorAppetite;
        faintSeconds = o.faintSeconds;
        concussionRecent = o.concussionRecent;
        acheSeconds = o.acheSeconds;
        sprintLoad = o.sprintLoad;
        scarredApplied = o.scarredApplied;
        thirst = o.thirst;
        pendingFoodHours = o.pendingFoodHours;
        doses.clear();
        for (var e : o.doses.entrySet()) doses.put(e.getKey(), new ArrayList<>(e.getValue()));
        effects.clear();
        for (var e : o.effects.entrySet()) effects.put(e.getKey(), e.getValue().copy());
        drugLevels.clear();
        for (var e : o.drugLevels.entrySet()) drugLevels.put(e.getKey(), e.getValue().copy());
        pkEffects.clear();
        pkEffects.putAll(o.pkEffects);
        stims.clear();
        for (var e : o.stims.entrySet()) stims.put(e.getKey(), e.getValue().copy());
        diseases.clear();
        for (var e : o.diseases.entrySet()) diseases.put(e.getKey(), e.getValue().copy());
    }

    /** Острая боль от манипуляции: сильнее предыдущей — заменяет, дольше — продлевает. */
    public void painSpike(double pain, double seconds) {
        acutePain = Math.max(acutePainSeconds > 0 ? acutePain : 0, pain);
        acutePainSeconds = Math.max(acutePainSeconds, seconds);
    }

    /** Есть пульс: синус или ЖТ с пульсом. */
    public boolean beating() {
        return heart.beating();
    }

    /** Пульса нет: фибрилляция, асистолия, ПЭА. */
    public boolean pulseless() {
        return !heart.beating();
    }

    // ------------------------------------------------------------------ лекарства

    /** Действующая сила эффекта (0, если не действует или ещё не начал). */
    public double effect(DrugEffect e) {
        DrugEffect.Active a = effects.get(e);
        return (a != null && a.working() ? a.strength : 0) + pkEffects.getOrDefault(e, 0.0);
    }

    public boolean hasEffect(DrugEffect e) {
        DrugEffect.Active a = effects.get(e);
        return a != null && a.seconds > 0 || pkEffects.getOrDefault(e, 0.0) != 0;
    }

    /**
     * Добавить эффект дозы: одинаковые эффекты не складываются по силе, а продлеваются по времени
     * (Casualties Unknown); сила — наибольшая из доз.
     */
    public void addEffect(DrugEffect e, double strength, double delay, double seconds) {
        DrugEffect.Active a = effects.get(e);
        if (a == null || a.seconds <= 0) {
            effects.put(e, new DrugEffect.Active(strength, delay, seconds));
            return;
        }
        a.seconds += seconds;
        if (Math.abs(strength) > Math.abs(a.strength)) a.strength = strength;
        a.delay = Math.min(a.delay, delay);
    }

    // ------------------------------------------------------------------ органы (третий этап)

    /** Повреждение органа 0–100; изъятый — 100. */
    public double organ(Organ o) {
        return hasOrgan(o) ? organs[o.ordinal()] : 100;
    }

    public boolean hasOrgan(Organ o) {
        return (organsMissing & o.bit()) == 0;
    }

    /** Добавить повреждение органу (не выше 100). */
    public void damageOrgan(Organ o, double amount) {
        // Мозг — своя шкала (brain), орган «мозг» только для изъятия.
        if (amount <= 0 || !hasOrgan(o) || o == Organ.BRAIN) return;
        organs[o.ordinal()] = Math.min(100, organs[o.ordinal()] + amount);
    }

    public void setOrgan(Organ o, double value) {
        organs[o.ordinal()] = Math.max(0, Math.min(100, value));
    }
}
