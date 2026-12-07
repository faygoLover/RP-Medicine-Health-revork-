package faygolover.rpmedicine.core;

/**
 * Как источник урона превращается в травмы: тип раны, множитель тяжести, шансы осложнений,
 * как выбирать часть тела. Читается из датапака {@code damage_sources}.
 */
public final class InjuryProfile implements Cloneable {
    /** Как выбрать часть тела. */
    public enum Location {
        /** По точке удара (высота и сторона). */
        HIT_POINT,
        /** Падение: стопы и ноги, с большой высоты — живот и голова. */
        FALL,
        /** Взрыв: несколько частей, обращённых к взрыву. */
        EXPLOSION,
        /** Огонь: одна-две случайные части. */
        FIRE,
        /** Лава: сразу несколько частей. */
        LAVA,
        /** Случайная часть. */
        RANDOM,
        HEAD,
        LEGS,
        CHEST,
        /** Стопы и голени (Кисель, Амёба). */
        LOWER_LEGS,
        /** Снизу вверх: сначала стопы и ноги, выше — по {@link #spreadStart}, времени под уроном или высоте источника (Жарка, струи). */
        BOTTOM_UP,
        /** Кисти и стопы, при продолжении — выше (Иней). */
        EXTREMITIES,
        /** Доля урона в 1–2 части, остальное — боль без ран по всему телу (Электра, Тесла). */
        FOCUS,
        /** Части, не закрытые бронёй (облако Амёбы). */
        EXPOSED,
        /** Ран нет, действует прямо на физиологию. */
        NONE
    }

    public String id = "default";
    /** null — ран нет (только физиология). */
    public WoundType wound = WoundType.BRUISE;
    public Location location = Location.HIT_POINT;
    public double severityMultiplier = 1.0;

    public Chance fracture = Chance.NEVER;
    /** Доля открытых среди переломов. */
    public double openFractureFraction = 0.0;
    public Chance arterial = Chance.NEVER;
    public Chance internal = Chance.NEVER;
    public Chance foreignBody = Chance.NEVER;
    public int foreignBodyMin = 1;
    public int foreignBodyMax = 1;
    public Chance concussion = Chance.NEVER;
    /** Контузия, единиц на единицу тяжести. */
    public double concussionPerSeverity = 2.0;
    public Chance pneumothorax = Chance.NEVER;
    /** Пневмоторакс и без проникающей раны (ударная волна Карусели). */
    public boolean pneumothoraxBlunt = false;
    /** Фибрилляция от тока: шанс по тяжести всего удара. */
    public Chance fibrillation = Chance.NEVER;

    /** Вторая рана в той же части (Комета: ожоги и ушибы): тип и доля тяжести. null — нет. */
    public WoundType secondaryWound = null;
    public double secondaryShare = 0;
    /** Риск заражения ран от этого урона (множитель, 1 — обычный; Ржавчина). */
    public double infectionRisk = 1.0;

    // FOCUS: сколько частей принимают удар и какая доля урона уходит в них; остальное — боль без ран.
    public int focusPartsMin = 1;
    public int focusPartsMax = 2;
    public double focusShare = 0.6;
    /** Боль от остатка урона: на единицу урона и сколько секунд держится. */
    public double restPainPerDamage = 4.0;
    public double restPainSeconds = 20.0;

    // BOTTOM_UP и EXTREMITIES: докуда доходит урон (0 — только низ, 1 — всё тело).
    public double spreadStart = 0.3;
    /** Прибавка за секунду под непрерывным уроном этого правила. */
    public double spreadPerSecond = 0;
    /** Перерыв дольше этого — счёт времени под уроном начинается заново. */
    public double spreadResetSeconds = 3.0;
    /** BOTTOM_UP: докуда — по высоте источника урона над ступнями (струя из земли). */
    public boolean spreadFromSource = false;

    // Физиология (утопление, голод, магия, вдох, жар и холод): на единицу урона; действует и вместе с ранами.
    public double spo2PerDamage = 0;
    public double brainPerDamage = 0;
    public double bloodPerDamage = 0;
    /** Урон лёгким (орган) на единицу урона. */
    public double lungsPerDamage = 0;
    /** Сдвиг температуры тела, °C на единицу урона (плюс — жар, минус — холод). */
    public double bodyTempPerDamage = 0;
    /** Вдыхается: противогаз не пропускает урон лёгким и кислороду (кожу — пропускает). */
    public boolean inhaled = false;

    /** Падение: урон, начиная с которого страдают живот и голова. */
    public double highFallDamage = 10.0;
    /** Переливать излишек урона с разрушенной части на остальные (команда ГМа ставит false). */
    public boolean overflow = true;

    public InjuryProfile() {}

    /** Копия, где ожог заменён ушибом (правило тела «без ожогов», RP Boss). */
    public InjuryProfile withoutBurn() {
        try {
            InjuryProfile p = (InjuryProfile) super.clone();
            if (p.wound == WoundType.BURN) p.wound = WoundType.BRUISE;
            if (p.secondaryWound == WoundType.BURN) p.secondaryWound = null;
            return p;
        } catch (CloneNotSupportedException e) {
            return this;
        }
    }

    public InjuryProfile(String id, WoundType wound, Location location) {
        this.id = id;
        this.wound = wound;
        this.location = location;
    }
}
