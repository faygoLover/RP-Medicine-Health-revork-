package faygolover.rpmedicine.config;

import faygolover.rpcore.api.config.SettingsBinder;
import faygolover.rpmedicine.RpMedicine;
import faygolover.rpmedicine.core.HitLocator;
import faygolover.rpmedicine.core.MedicalSettings;
import faygolover.rpmedicine.core.WoundType;
import net.minecraftforge.common.ForgeConfigSpec;

import java.util.List;
import java.util.Locale;
import com.electronwill.nightconfig.core.file.FileConfig;
import net.minecraftforge.fml.config.ModConfig;

/**
 * Серверный конфиг (п. 11 ТЗ). Числа медицины лежат в {@link MedicalSettings}; здесь каждое поле
 * связывается с параметром конфига по имени. Остальные параметры слоя Minecraft — отдельными полями.
 */
public final class ServerConfig {
    private static final ForgeConfigSpec.Builder B = new ForgeConfigSpec.Builder();
    public static final ForgeConfigSpec SPEC;

    /**
     * Привязка полей {@link MedicalSettings} к конфигу (RP Core) — в том же файле, что и параметры слоя Minecraft.
     * Границы по умолчанию: числа 0…1e9, целые 0…1 000 000 — как было всегда; менять нельзя (файлы на серверах).
     */
    private static final SettingsBinder<MedicalSettings> S = SettingsBinder.of(MedicalSettings.class, MedicalSettings::new, B)
            .doubleRange(0.0, 1.0e9).intRange(0, 1_000_000);

    // --- Параметры слоя Minecraft ---
    public static final ForgeConfigSpec.DoubleValue SEARCH_SECONDS;
    public static final ForgeConfigSpec.DoubleValue FINISH_SECONDS;
    public static final ForgeConfigSpec.DoubleValue ADMIN_CALL_COOLDOWN_SECONDS;
    public static final ForgeConfigSpec.ConfigValue<List<? extends String>> KEEP_AFTER_DEATH;
    public static final ForgeConfigSpec.BooleanValue STUBS_ENABLED;
    public static final ForgeConfigSpec.BooleanValue CORPSES_ENABLED;
    public static final ForgeConfigSpec.BooleanValue CORPSE_SELF_HARVEST;
    public static final ForgeConfigSpec.BooleanValue BLOCK_CARRY_ON;
    public static final ForgeConfigSpec.DoubleValue INTERACT_DISTANCE;
    /** Осмотр (панель) и обыск — только вплотную (замечание 7). */
    public static final ForgeConfigSpec.DoubleValue CLOSE_DISTANCE;
    public static final ForgeConfigSpec.DoubleValue CARRY_STAMINA_PER_SECOND;
    /** Кресло и каталка: замедление того, кто везёт, расход его выносливости, своя скорость сидящего. */
    public static final ForgeConfigSpec.DoubleValue CART_PUSH_SLOWDOWN;
    public static final ForgeConfigSpec.DoubleValue CART_PUSH_STAMINA_PER_SECOND;
    public static final ForgeConfigSpec.DoubleValue CART_SELF_SPEED;
    public static final ForgeConfigSpec.DoubleValue CART_STEP;
    public static final ForgeConfigSpec.DoubleValue CART_WHEELCHAIR_PUSHED_STEP;
    public static final ForgeConfigSpec.DoubleValue VANILLA_HEAL_BOOST_SECONDS;
    public static final ForgeConfigSpec.DoubleValue PROTECTED_ARMOR_EFFECT;
    // TaCZ и Zero Contact
    public static final ForgeConfigSpec.DoubleValue ZC_POWERFUL_ROUND_DAMAGE;
    public static final ForgeConfigSpec.DoubleValue ZC_PLATE_BLUNT_FACTOR;
    public static final ForgeConfigSpec.ConfigValue<List<? extends String>> AIRGUN_AMMO;
    public static final ForgeConfigSpec.ConfigValue<List<? extends String>> BALLISTIC_ARMOR;
    public static final ForgeConfigSpec.DoubleValue AIRGUN_OPEN_SEVERITY;
    public static final ForgeConfigSpec.DoubleValue ZC_HELMET_CONCUSSION;
    public static final ForgeConfigSpec.BooleanValue HELMET_PROTECTS_FULL_HEAD;
    public static final ForgeConfigSpec.BooleanValue HELMET_PROTECT_FACE_FROM_MOBS;
    public static final ForgeConfigSpec.BooleanValue HEADSHOT_MULTIPLIER_ENABLED;
    public static final ForgeConfigSpec.BooleanValue BULLETS_ALLOW_ABSORPTION;
    public static final ForgeConfigSpec.BooleanValue BULLETS_ALLOW_RESISTANCE;
    public static final ForgeConfigSpec.BooleanValue BULLETS_ALLOW_PROTECTION_ENCHANT;
    public static final ForgeConfigSpec.BooleanValue HITBOX_SKELETON_ENABLED;
    public static final ForgeConfigSpec.BooleanValue HITBOX_TACZ_MIXIN_ENABLED;
    public static final ForgeConfigSpec.DoubleValue HITBOX_MARGIN_PIXELS;
    // Мобы
    public static final ForgeConfigSpec.DoubleValue MOB_BLEED_DAMAGE_PER_SEVERITY;
    public static final ForgeConfigSpec.DoubleValue MOB_BLEED_SECONDS;
    public static final ForgeConfigSpec.DoubleValue MOB_STUN_SECONDS;
    public static final ForgeConfigSpec.BooleanValue WARN_CONFLICTS;
    // Место попадания
    public static final ForgeConfigSpec.DoubleValue FEET_TOP;
    public static final ForgeConfigSpec.DoubleValue LEGS_TOP;
    public static final ForgeConfigSpec.DoubleValue ABDOMEN_TOP;
    public static final ForgeConfigSpec.DoubleValue CHEST_TOP;
    public static final ForgeConfigSpec.DoubleValue ARM_LATERAL;
    // Госпиталь
    public static final ForgeConfigSpec.IntValue MONITOR_MIN_LEVEL;
    public static final ForgeConfigSpec.DoubleValue MONITOR_VIEW_DISTANCE;
    public static final ForgeConfigSpec.BooleanValue RANDOM_BLOOD_TYPE;
    // Аномалии
    public static final ForgeConfigSpec.ConfigValue<List<? extends String>> GAS_MASKS;
    public static final ForgeConfigSpec.ConfigValue<List<? extends String>> GAS_MASK_CURIOS_SLOTS;
    // Инвентарь (RP Inventory)
    public static final ForgeConfigSpec.ConfigValue<List<? extends String>> INVENTORY_CURIOS_LEGS;
    public static final ForgeConfigSpec.ConfigValue<List<? extends String>> INVENTORY_CURIOS_ARMS;

    static {
        B.comment("RP Medicine — серверный конфиг. Все значения по умолчанию — из ТЗ первого этапа.").push("general");
        bind("noDeathMode", "Режим «без смерти»: вместо смерти игрок попадает в клиническую смерть (п. 5.4 ТЗ). Настоящая смерть — «Сдаться», /kill, команда ГМа, пустота.");
        bindInt("stepTicks", "Шаг пересчёта физиологии, тики (20 тиков = 1 секунда).", 1, 100);
        SEARCH_SECONDS = B.comment("Обыск лежачего, секунды.").defineInRange("search_seconds", 10.0, 0.0, 600.0);
        FINISH_SECONDS = B.comment("Добивание: сколько секунд держать клавишу.").defineInRange("finish_seconds", 2.0, 0.0, 600.0);
        ADMIN_CALL_COOLDOWN_SECONDS = B.comment("«Позвать администратора» не чаще, секунды.").defineInRange("admin_call_cooldown_seconds", 180.0, 0.0, 86400.0);
        KEEP_AFTER_DEATH = B.comment("Что сохранять после смерти. Возможные значения: brain, blood, fractures, wounds, post_clinical. По умолчанию — ничего (рост и вес сохраняются всегда).")
                .defineListAllowEmpty(List.of("keep_after_death"), List::of, o -> o instanceof String);
        STUBS_ENABLED = B.comment("Оставлять заглушку (тело) лежачего игрока при выходе из игры (п. 5.5).").define("stubs_enabled", true);
        CORPSES_ENABLED = B.comment("Оставлять труп с ранами и вещами там, где игрок умер. Лежит, пока не уберёт ведущий. С модом Corpse не работает.").define("corpses_enabled", true);
        CORPSE_SELF_HARVEST = B.comment("Разрешать игроку разбирать собственный труп на кровь, органы и конечности.").define("corpse_self_harvest", false);
        BLOCK_CARRY_ON = B.comment("Запрещать Carry On поднимать игроков и заглушки (у мода своя переноска).").define("block_carry_on", true);
        INTERACT_DISTANCE = B.comment("Дальность лечения, обыска, переноски и добивания, блоки.").defineInRange("interact_distance", 3.5, 1.0, 16.0);
        CLOSE_DISTANCE = B.comment("Дальность осмотра (панель по H) и обыска, блоки: только вплотную к пациенту.").defineInRange("close_distance", 2.0, 1.0, 16.0);
        CARRY_STAMINA_PER_SECOND = B.comment("Расход выносливости RP Stamina на переноску тела, в секунду.").defineInRange("carry_stamina_per_second", 4.0, 0.0, 10000.0);
        CART_PUSH_SLOWDOWN = B.comment("Кресло-каталка и каталка: насколько медленнее идёт тот, кто везёт (0.2 — на 20 %).").defineInRange("cart_push_slowdown", 0.2, 0.0, 0.9);
        CART_PUSH_STAMINA_PER_SECOND = B.comment("Расход выносливости на то, чтобы везти кресло или каталку с человеком, в секунду (пустые — четверть).").defineInRange("cart_push_stamina_per_second", 2.0, 0.0, 10000.0);
        CART_SELF_SPEED = B.comment("Скорость, с которой сидящий в кресле катится сам, блоков в тик (шаг — около 0.22).").defineInRange("cart_self_speed", 0.07, 0.0, 0.5);
        CART_STEP = B.comment("На какой уступ заезжает кресло, которое катится само, блоков (плита — 0.5).").defineInRange("cart_step", 0.4, 0.0, 1.0);
        CART_WHEELCHAIR_PUSHED_STEP = B.comment("На какой уступ заезжают кресло и каталка, когда их везут за ручки, блоков (имя ключа — со времён, когда так было только у кресла).").defineInRange("cart_wheelchair_pushed_step", 0.6, 0.0, 1.0);
        VANILLA_HEAL_BOOST_SECONDS = B.comment("Лечение от зелий и чужих модов не лечит, а ускоряет заживление: секунд ускорения на единицу лечения.").defineInRange("vanilla_heal_boost_seconds", 30.0, 0.0, 3600.0);
        PROTECTED_ARMOR_EFFECT = B.comment("Доля ванильного снижения урона броней, если попали в закрытую часть (1 — как в ванилле).").defineInRange("armor_effect", 1.0, 0.0, 2.0);
        WARN_CONFLICTS = B.comment("Предупреждать в логе о конфликтующих модах (Tactical Medicine, Player Revive).").define("warn_conflicts", true);
        B.pop();

        B.comment("Аномалии Zone Artifacts и прочий урон из других модов (docs/11_anomalies.md).").push("anomalies");
        bind("anomalyTrueDeath", "Урон с меткой rpmedicine:true_death (разрыв Воронки в Zone Artifacts) убивает по-настоящему, в том числе в режиме «без смерти».");
        GAS_MASKS = B.comment("Противогазы: id предметов или теги (#мод:тег). В противогазе вдыхаемый урон (кислотный туман, химические облака) не проходит в лёгкие, ожоги кожи — проходят. Считаются слот головы и слоты Curios ниже.")
                .defineListAllowEmpty(List.of("gas_masks"), () -> List.of(
                        "survival_instinct:gas_mask_helmet", "zombie_extreme:gas_mask_helmet", "scpo:gas_mask_helmet",
                        "selfexpression:gas_mask_helmet", "selfexpression:respirator_helmet", "soviet:adc_gasmask",
                        "survivorsarsenal:gas_mask", "tacz_tactical_breaching:gas_mask",
                        "marbledsarsenal:black_gp5_gas_mask", "marbledsarsenal:white_gp5_gas_mask",
                        "marbledsarsenal:cm6m_gas_mask", "marbledsarsenal:cm7m_gas_mask", "marbledsarsenal:cm8m_gas_mask",
                        "marbledsarsenal:helmet_cm6m_gas_mask", "marbledsarsenal:helmet_cm7m_gas_mask", "marbledsarsenal:helmet_cm8m_gas_mask",
                        "marbledsarsenal:olive_helmet_cm6m_gas_mask", "marbledsarsenal:olive_helmet_cm7m_gas_mask", "marbledsarsenal:olive_helmet_cm8m_gas_mask",
                        "marbledsarsenal:un_helmet_cm6m_gas_mask", "marbledsarsenal:un_helmet_cm7m_gas_mask", "marbledsarsenal:un_helmet_cm8m_gas_mask"),
                        o -> o instanceof String);
        GAS_MASK_CURIOS_SLOTS = B.comment("Слоты Curios, где противогаз тоже считается надетым (лицо, маска).")
                .defineListAllowEmpty(List.of("gas_mask_curios_slots"), () -> List.of("face", "mask", "head"), o -> o instanceof String);
        B.pop();

        B.comment("Тело → инвентарь (RP Inventory): какие слоты Curios закрываются вместе с ячейками брони и рук.").push("inventory");
        INVENTORY_CURIOS_LEGS = B.comment("Нет обеих ног (без протезов): эти типы слотов Curios закрыты, как поножи и ботинки.")
                .defineListAllowEmpty(List.of("curios_legs"), () -> List.of("uniform_pants", "belt", "legs", "feet", "boots"),
                        o -> o instanceof String);
        INVENTORY_CURIOS_ARMS = B.comment("Нет обеих рук (без крюков): эти типы слотов Curios закрыты.")
                .defineListAllowEmpty(List.of("curios_arms"), () -> List.of("armband", "hands", "ring"), o -> o instanceof String);
        B.pop();

        B.comment("Раны (п. 3.1).").push("wounds");
        bind("severityPerDamage", "Тяжесть раны на единицу урона (4 урона = рана тяжестью 20).");
        bindInt("maxWoundsPerPart", "Не больше записей ран на одну часть тела.", 1, 32);
        bindMap("bleedPerSeverity", "Кровотечение раны, мл/мин на единицу тяжести");
        bindMap("painPerSeverity", "Боль раны на единицу тяжести");
        bindMap("healMinutesMin", "Заживление перевязанной раны, минуты в сети, при малой тяжести");
        bindMap("healMinutesMax", "Заживление перевязанной раны, минуты в сети, при тяжести 100");
        bindMap("undressedHealFactor", "Во сколько раз дольше заживает рана без повязки");
        bind("maxExternalBleedPerWound", "Потолок наружного кровотечения одной раны, мл/мин.");
        bind("slightBleedMax", "Слабое кровотечение — до, мл/мин.");
        bind("moderateBleedMax", "Среднее кровотечение — до, мл/мин.");
        bind("heavyBleedMax", "Сильное кровотечение — до, мл/мин; выше — как артериальное.");
        bind("clotMinutes", "Слабое кровотечение останавливается само за столько минут.");
        bind("arterialBleedRate", "Артериальное кровотечение, мл/мин (без помощи до потери сознания около 4 минут).");
        bind("arterialSecondFactor", "Вторая артерия на той же руке или ноге: доля обычной потери крови.");
        bind("internalBleedPerSeverity", "Внутреннее кровотечение, мл/мин на единицу тяжести вызвавшей раны.");
        bind("internalBleedMax", "Потолок внутреннего кровотечения, мл/мин.");
        bind("internalBleedDecayPerMinute", "Внутреннее кровотечение само спадает на эту долю в минуту.");
        bind("burnDegree2", "Ожог тяжелее этого — вторая степень.");
        bind("burnDegree3", "Ожог тяжелее этого — третья степень.");
        bind("frostbiteDegree2", "Обморожение тяжелее этого — вторая степень.");
        bind("frostbiteDegree3", "Обморожение тяжелее этого — третья степень.");
        bind("frostbitePainDegree1", "Боль обморожения первой степени: доля от обычной боли обморожения.");
        bind("frostbitePainDegree2", "Боль обморожения второй степени: доля от обычной боли обморожения.");
        bind("instantDeathHeadDamage", "Попадание в голову сильнее этого урона убивает сразу (0 — выключено; по умолчанию нокдаун наступает, когда голова разрушена).");
        bind("instantDeathDamage", "Любое попадание сильнее этого урона убивает сразу (0 — выключено).");
        bind("overflowEnabled", "Урон по разрушенной части (целостность 0) переходит на остальное тело, как в Tarkov.");
        bind("numbersMinLevel", "С какого уровня медицины на панели видны цифры состояния частей тела (ГМ видит всегда).");
        bind("overflowArm", "Множитель перехода урона с разрушенной руки.");
        bind("overflowLeg", "… с разрушенной ноги или стопы.");
        bind("overflowAbdomen", "… с разрушенного живота.");
        bind("destroyedHeadBrainPerSeverity", "Урон по разрушенной голове: мозг на единицу тяжести.");
        bind("destroyedChestOrganPerSeverity", "Урон по разрушенной груди: сердце и лёгкие на единицу тяжести.");
        bind("destroyedVitalConsciousness", "Разрушенная голова или грудь: сознание не выше (нокдаун).");
        bind("destroyedIntegrity", "Часть считается разрушенной при целостности ниже.");
        B.pop();

        B.comment("Повязки и жгуты (п. 6.2, 6.4).").push("dressings");
        bind("freshDressingMinutes", "Свежая повязка (минуты) может открыться от бега, прыжков и урона.");
        bind("reopenChancePerSprintSecond", "Шанс открытия свежей повязки за секунду бега.");
        bind("reopenChancePerJump", "Шанс открытия свежей повязки за прыжок.");
        bind("reopenChanceOnDamage", "Шанс открытия свежей повязки при новом уроне по части.");
        bind("tourniquetSafeMinutes", "Жгут начинает вредить конечности через столько минут.");
        bind("tourniquetIschemiaPerMinute", "Ишемия под жгутом после безопасного времени, единиц в минуту.");
        bind("ischemiaRecoveryPerMinute", "Ишемия проходит после снятия жгута, единиц в минуту.");
        bind("esmarchBreakChance", "Шанс, что жгут Эсмарха порвётся при наложении.");
        B.pop();

        B.comment("Кровь (п. 4.1).").push("blood");
        bind("bloodPerKg", "Объём крови, мл на кг веса.");
        bind("defaultWeightKg", "Вес по умолчанию, кг.");
        bind("defaultHeightCm", "Рост по умолчанию, см.");
        bind("bloodRegenPerHour", "Восстановление крови, мл в час в сети (только без кровотечения).");
        bind("salineMaxFraction", "Какую долю нормы крови можно заменить физраствором.");
        bind("salineLossPerHour", "Физраствор сам уходит из сосудов, доля в час.");
        bind("salineVolume", "Объём пакета физраствора, мл.");
        bind("salineDripSeconds", "Капельница идёт столько секунд.");
        bind("labMinLevel", "С какого уровня медицины можно сделать анализ крови в лаборатории.");
        bind("sampleSpoilWarmHours", "Пробирка с кровью портится в тепле за столько часов (в термостате и холодильнике — не портится).");
        bind("spleenInternalBleed", "Селезёнка от 50 %: внутреннее кровотечение в живот (от 80 % — вдвое).");
        bind("aspleniaImmunityFactor", "Без селезёнки иммунитет слабее (множитель).");
        bind("grayConsciousness", "Экран сереет, когда сознание ниже этого.");
        bind("ringingConcussion", "Звон в ушах — с такой контузии.");
        bind("heavyBreathingRespRate", "Тяжёлое дыхание (звук) — с такой частоты дыхания…");
        bind("heavyBreathingSpo2", "… или когда SpO2 ниже этого.");
        bind("bookSkillGating", "Справочник медика (Patchouli): открывать разделы по уровню медицины. false — всем видно всё.");
        bind("ivHoseLength", "Стойка капельницы: длина шланга, блоков. Пациент отошёл дальше — катетер вырван.");
        bind("ivAdditiveDripSeconds", "Пакет с добавленным препаратом (норадреналин, пропофол, питание) капает столько секунд.");
        bind("ivWaterPercentPerLiter", "С RP Culinary: литр влитого раствора (физраствор, кровь) — столько процентов воды.");
        bind("ivTearWoundSeverity", "Рана от вырванного катетера (тяжесть пореза).");
        bind("drugAbsorbImSeconds", "Всасывание укола в мышцу (шприц-ручка), с: почти весь препарат в крови через 3 таких срока.");
        bind("drugAbsorbOralSeconds", "Всасывание таблеток, с: почти весь препарат в крови через 3 таких срока.");
        bind("arrestBloodLossFraction", "Потеря этой доли крови — остановка сердца.");
        B.pop();

        B.comment("Множители и отключаемые системы (п. 11).").push("multipliers");
        bind("bleedMultiplier", "Множитель всех кровотечений.");
        bind("painMultiplier", "Множитель боли.");
        bind("healSpeedMultiplier", "Множитель скорости заживления.");
        bind("fracturesEnabled", "Переломы включены.");
        bind("pneumothoraxEnabled", "Пневмоторакс включён.");
        bind("concussionEnabled", "Контузия включена.");
        B.pop();

        B.comment("Переломы и грудь (п. 3.2, 3.3).").push("fractures");
        bind("fracturePainClosed", "Боль закрытого перелома.");
        bind("fracturePainOpen", "Боль открытого перелома.");
        bind("ribFracturePain", "Боль перелома рёбер.");
        bind("splintPainFactor", "Шина уменьшает боль перелома до этой доли.");
        bind("openFractureBleed", "Открытый перелом кровит, мл/мин.");
        bind("fractureHealMinutesMin", "Перелом с шиной заживает, минуты в сети (закрытый ближе к этому).");
        bind("fractureHealMinutesMax", "Перелом с шиной заживает, минуты в сети (открытый).");
        bind("ribHealMinutes", "Перелом рёбер заживает сам, минуты в сети.");
        bind("brokenLegWalkDamagePerBlock", "Ходьба на сломанной ноге без шины: тяжесть ушиба за блок.");
        bind("brokenLegOpenChancePerBlock", "Ходьба на сломанной ноге без шины: шанс открытого перелома за блок.");
        bind("pneumoSealMinSeconds", "Открытый пневмоторакс без наклейки переходит в напряжённый не раньше, секунды.");
        bind("pneumoSealMaxSeconds", "… и не позже, секунды.");
        bind("tensionArrestSeconds", "Напряжённый пневмоторакс останавливает сердце за столько секунд.");
        bind("openPneumoSpo2Penalty", "Открытый пневмоторакс снижает потолок SpO2.");
        bind("sealedPneumoSpo2Penalty", "Заклеенный пневмоторакс снижает потолок SpO2.");
        bind("tensionPneumoSpo2Penalty", "Напряжённый пневмоторакс снижает потолок SpO2 (до).");
        bind("tensionPressureDrop", "Напряжённый пневмоторакс снижает давление (до).");
        bind("ribSpo2Penalty", "Перелом рёбер снижает потолок SpO2.");
        B.pop();

        B.comment("Боль, адреналин, шок, лекарства (п. 4.4, 6.2).").push("pain");
        bind("otherPainFactor", "Общая боль = сильнейшая плюс эта доля остальных.");
        bind("painShockThreshold", "Порог болевого шока.");
        bind("painShockMinSeconds", "Болевой шок копится до обморока не меньше, секунды.");
        bind("painShockMaxSeconds", "… и не больше, секунды.");
        bind("painShockRecoveryMargin", "Обморок от боли проходит, когда боль ниже порога на столько.");
        bind("adrenalineMinSeconds", "Выброс адреналина при ранении глушит боль не меньше, секунды.");
        bind("adrenalineMaxSeconds", "… и не больше, секунды.");
        bind("adrenalinePainSuppression", "Насколько адреналин глушит боль.");
        bind("painkillerStrength", "Сила таблеток обезболивающего.");
        bind("painkillerMinutes", "Таблетки действуют, минуты.");
        bind("painkillerDelaySeconds", "Таблетки начинают действовать через, секунды.");
        bind("morphineStrength", "Сила морфина.");
        bind("morphineMinutes", "Морфин действует, минуты.");
        bind("morphineDelaySeconds", "Морфин начинает действовать через, секунды.");
        bind("morphineOverdoseArrestChance", "Шанс остановки дыхания от второй дозы морфина подряд.");
        bind("txaMinutes", "Транексамовая кислота действует, минуты.");
        bind("txaExternalFactor", "Транексамовая кислота: множитель наружного кровотечения.");
        bind("txaInternalFactor", "Транексамовая кислота: множитель внутреннего кровотечения.");
        bind("adrenalineInjectionSeconds", "Укол адреналина действует, секунды.");
        bind("adrenalineInjectionPressure", "Укол адреналина поднимает давление на.");
        bind("adrenalineHealthyFibrillationChance", "Адреналин здоровому: шанс фибрилляции.");
        B.pop();

        B.comment("Сердце, давление, дыхание (п. 4.2, 4.3).").push("circulation");
        bind("normalPressure", "Нормальное (систолическое) давление.");
        bind("normalHeartRate", "Нормальный пульс.");
        bind("normalRespRate", "Нормальная частота дыхания.");
        bind("fibrillationPressure", "Давление ниже этого несколько секунд подряд — фибрилляция.");
        bind("fibrillationDelaySeconds", "Сколько секунд низкого давления до фибрилляции.");
        bind("fibrillationToArrestSeconds", "Фибрилляция без помощи переходит в остановку за, секунды.");
        bind("defibSuccessChance", "Шанс успешного разряда дефибриллятора.");
        bind("fineFibrillationFraction", "С какой доли времени до остановки фибрилляция становится мелковолновой (0–1).");
        bind("defibFineSuccessChance", "Шанс успешного разряда на мелковолновой фибрилляции.");
        bind("tachycardiaRate", "Пульс выше — монитор пишет «тахикардия».");
        bind("bradycardiaRate", "Пульс ниже — монитор пишет «брадикардия».");
        bind("cprRestartChance", "Шанс запуска асистолии сразу в синус за каждые 5 секунд СЛР при полной поддержке (редко; обычно асистолия переходит в фибрилляцию и её бьёт разряд).");
        bind("cprPerfusion", "СЛР даёт мозгу эту долю нормального кровотока.");
        bind("restartPeaChance", "Шанс запуска ПЭА за каждые 5 секунд СЛР при полной поддержке.");
        bind("restartAdrenalineWeight", "Вес адреналина в поддержке запуска сердца.");
        bind("restartCprWeight", "Вес качества СЛР в поддержке запуска сердца.");
        bind("peaToAsystoleSeconds", "ПЭА без запуска переходит в асистолию за, секунды.");
        bind("restartBloodFullFraction", "С какой доли крови кровопотеря перестаёт мешать запуску сердца (ниже — множитель линейно до restartBloodFloorFactor, на пороге остановки 0).");
        bind("restartTensionFactor", "Множитель шанса запуска при напряжённом пневмотораксе.");
        bind("restartHypoxiaMildSpo2", "SpO2 не ниже этого — гипоксия запуску не мешает.");
        bind("restartHypoxiaSevereSpo2", "SpO2 не выше этого — множитель гипоксии минимальный.");
        bind("restartHypoxiaFloor", "Минимальный множитель шанса запуска из-за гипоксии.");
        bind("restartArterialFactor", "Множитель шанса запуска при неостановленном артериальном кровотечении.");
        bind("restartOpioidFactor", "Множитель шанса запуска, пока в крови опиоид и дыхание остановлено.");
        bind("restartColdTemp", "Температура тела ниже этой мешает запуску сердца.");
        bind("restartColdFactor", "Множитель шанса запуска при переохлаждении.");
        bind("restartHintFactor", "Подсказку «что мешает запуску» показываем, если самый сильный множитель ниже этого.");
        bind("defibAdrenalineBonus", "Прибавка к шансу разряда за адреналин в крови (стандартная доза = 1).");
        bind("defibLidocaineBonus", "Прибавка к шансу разряда за лидокаин в крови.");
        bind("defibCprBonus", "Прибавка к шансу разряда за идущую СЛР (качество 1).");
        bind("defibMaxChance", "Потолок шанса разряда при фибрилляции.");
        bind("fibrillationCprAging", "С какой скоростью фибрилляция «стареет» при СЛР (1 — как без СЛР, 0 — не стареет).");
        bind("adrenalineMaxLevel", "Предел накопления адреналина в крови, в стандартных дозах.");
        bind("adrenalineToxicLevel", "Уровень адреналина (в дозах), выше которого живое сердце срывается в ЖТ.");
        bind("adrenalineToxicVtPerSecond", "Шанс ЖТ в секунду на каждую дозу сверх токсического уровня адреналина (живое сердце).");
        bind("vtHeartRate", "Пульс при ЖТ с пульсом.");
        bind("vtPressureDrop", "ЖТ с пульсом снижает давление на.");
        bind("vtStablePressure", "ЖТ с давлением не ниже этого считается стабильной: разряд не показан, лечится лидокаином.");
        bind("cardioversionChance", "Шанс кардиоверсии разрядом при нестабильной ЖТ.");
        bind("lidocaineVtConversionPerSecond", "Лидокаин в крови: шанс снять ЖТ в секунду (на стандартную дозу).");
        bind("vtSpontaneousEndPerHour", "Стабильная ЖТ проходит сама: шанс в час.");
        bind("asystoleToFibrillationChance", "Асистолия при СЛР переходит в фибрилляцию (её бьёт разряд): шанс за 5 секунд СЛР при полной поддержке.");
        bind("cprPressSeconds", "Одно нажатие СЛР в ритм держит компрессии столько секунд.");
        bind("ambuChargePerBreath", "Остановка сердца: вдох мешком Амбу «заряжает» лёгкие на столько секунд × качество вдоха (чередование 30:2 в одиночку).");
        bind("ambuChargeMaxSeconds", "Потолок заряда лёгких, секунды.");
        bind("cprBrainSlowFactor", "Хорошая СЛР с кислородом множит потерю мозга в нокдауне до этого значения.");
        bind("restartBloodFloorFactor", "Множитель кровопотери сразу выше порога остановки (на пороге и ниже — 0).");
        bindArray("resusSkillFactor", "Навык реаниматора по уровням 0–10: множитель шансов запуска сердца, перехода асистолии в фибрилляцию и разряда.");
        bindInt("bloodLossWordLevel", "Осмотр: с этого уровня медицины кровопотеря словами.", 0, 11);
        bindInt("bloodLossApproxLevel", "Осмотр: с этого уровня — примерный объём («около литра»).", 0, 11);
        bindInt("bloodLossNumberLevel", "Осмотр: с этого уровня — объём числом (до 500 мл).", 0, 11);
        bindInt("bloodLossExactLevel", "Осмотр: с этого уровня — объём до 100 мл и доля объёма.", 0, 11);
        bind("painFlinchFrom", "С этой ощущаемой боли бывают прострелы: вскрик, сбитое действие, на миг нельзя бежать.");
        bind("painFlinchMinPerMinute", "Прострелов в минуту на пороге боли.");
        bind("painFlinchMaxPerMinute", "Прострелов в минуту при боли 100 (потолок).");
        bind("painFlinchSeconds", "Сколько секунд после прострела нельзя бежать и дёргается прицел.");
        bind("painFlinchSpeedPenalty", "Насколько падает скорость в эти секунды.");
        bind("painMoanFrom", "Стон при нагрузке на больную часть тела: с такой ощущаемой боли этой части.");
        bind("painMoanChance", "Шанс застонать за одно действие больной частью (удар, блок, предмет в руке, прыжок, секунда бега).");
        bind("painMoanWalkBlocks", "Ходьба на больной ноге: одно действие на столько блоков.");
        bind("painMoanVolume", "Громкость стона (1 — слышно примерно на 16 блоков).");
        bind("painMaskedFrom", "Травма заглушена, если обезболивание снимает столько боли и больше.");
        bind("painMaskedExertionFactor", "Во сколько раз бег, прыжки и ходьба на переломе калечат заглушённую травму сильнее.");
        bind("painWorkFrom", "С этой своей боли медик работает хуже.");
        bind("painWorkErrorPerPoint", "Прибавка к шансу ошибки медика за каждую единицу своей боли сверх порога.");
        bind("painWorkSlowPerPoint", "Прибавка ко времени действия медика за каждую единицу своей боли сверх порога (доля).");
        bind("spo2Normal", "Нормальная сатурация.");
        bind("spo2RisePerSecond", "SpO2 растёт за секунду.");
        bind("spo2FallPerSecondApnea", "SpO2 падает за секунду без дыхания.");
        bind("spo2FallPerSecondObstructed", "SpO2 падает за секунду при западении языка.");
        B.pop();

        B.comment("Сознание, мозг, нокдаун (п. 4.5, 5.1).").push("brain");
        bind("dazedConsciousness", "Сознание ниже — оглушён.");
        bind("downedConsciousness", "Сознание ниже — лежачий.");
        bind("knockdownMinSeconds", "Нокдаун длится не меньше, секунды (при самых тяжёлых травмах).");
        bind("knockdownMaxSeconds", "Нокдаун длится не больше, секунды.");
        bind("downedDamageBrainPerDamage", "Урон по лежачему сокращает таймер: единиц мозга на единицу урона (мозг 100 = весь таймер).");
        bind("brainRecoveryHours", "Мозг восстанавливается полностью за столько часов в сети.");
        bind("hypoxiaBrainLossPerSecond", "Гипоксия без нокдауна: потеря мозга в секунду.");
        bind("wakeMinSeconds", "После устранения причины сознание возвращается не раньше, секунды.");
        bind("wakeMaxSeconds", "… и не позже, секунды.");
        bind("postClinicalHours", "Последствия клинической смерти, часов в сети.");
        bind("concussionDecayPerSecond", "Контузия проходит, единиц в секунду.");
        bind("concussionKnockoutLevel", "Контузия сильнее — короткая потеря сознания.");
        bind("concussionKnockoutMinSeconds", "Потеря сознания от контузии не меньше, секунды.");
        bind("concussionKnockoutMaxSeconds", "… и не больше, секунды.");
        B.pop();

        B.comment("Навык «Медицина» (п. 6.3).").push("skill");
        bindArray("skillSpeed", "Скорость применения по уровням 0–10.");
        bindArray("skillError", "Шанс ошибки по уровням 0–10.");
        bind("underLevelErrorPerLevel", "Прибавка к шансу ошибки за каждый недостающий уровень до минимального уровня предмета.");
        bind("maxErrorChance", "Потолок шанса ошибки.");
        bind("selfTreatTimeFactor", "На себе дольше во столько раз.");
        bindInt("selfViewMaxLevel", "Свои раны игрок видит не лучше этого уровня.", 0, 10);
        B.pop();

        B.comment("Перки RP Perks (п. 6.3).").push("perks");
        bind("toughShockBonus", "«Крепкий»: выше порог болевого шока на.");
        bind("toughBleedFactor", "«Крепкий»: множитель кровопотери.");
        bind("toughKnockdownFactor", "«Крепкий»: нокдаун длиннее во столько раз.");
        bind("fragileFractureFactor", "«Хрупкий»: множитель шанса перелома.");
        bind("fragilePainThresholdPenalty", "«Хрупкий»: ниже болевой порог на.");
        bind("braveShockBonus", "«Храбрый»: выше порог болевого шока на.");
        bind("cowardShockPenalty", "«Трусливый»: ниже порог болевого шока на.");
        bind("fastHealingFactor", "«Живучий»: заживление ран и переломов быстрее во столько раз.");
        bind("slowHealingFactor", "«Нежный»: множитель заживления ран и переломов.");
        bind("strongImmunityFactor", "«Турист»: множитель иммунитета.");
        bind("weakImmunityFactor", "«Домашний»: множитель иммунитета.");
        B.pop();

        B.comment("Последствия в игре (п. 2.4).").push("gameplay");
        bind("limbIntegrityThreshold", "Конечность хуже работает при целостности ниже.");
        bind("speedPenaltyPerLeg", "Хромота: минус скорость за каждую плохую ногу (бедро, голень или стопа).");
        bind("thighFractureCrawl", "Сломанное бедро без шины: только ползком.");
        bind("forearmPenaltyShare", "Перелом или вывих предплечья: доля помех от такой же травмы плеча или кисти.");
        bind("minSpeedFactor", "Скорость не ниже этой доли.");
        bind("crawlSpeedFactor", "Скорость ползком (обе ноги сломаны).");
        bind("painLimpSpeedPenalty", "Боль от 30: хромота, минус скорость.");
        bind("highPainSpeedPenalty", "Сильная боль (от 60): минус скорость.");
        bind("dazedSpeedPenalty", "Оглушение: минус скорость.");
        bind("carrySpeedPenalty", "Несущий тело: минус скорость.");
        bind("carryPushSpeedFactor", "Волоком пациентом вперёд (медик толкает тело перед собой): скорость ещё умножается на это.");
        bind("treatingSpeedPenalty", "Во время лечения: минус скорость.");
        bind("armUseSlowMain", "Плохая рабочая рука: использование предметов дольше во столько раз.");
        bind("armUseSlowOff", "Плохая вторая рука: использование предметов дольше во столько раз.");
        bind("armAttackPenaltyMain", "Плохая рабочая рука: удар слабее на долю.");
        bind("armAttackPenaltyOff", "Плохая вторая рука: удар слабее на долю.");
        bind("fractureMaskAnalgesia", "Ограничения переломов снимает обезболивание не слабее этого (морфин) или укол адреналина; свой адреналин после ранения — нет.");
        bind("maskedArmPenaltyShare", "Под обезболиванием сломанная рука всё равно хуже: доля штрафа (0–1).");
        bind("legPainLimpThreshold", "Боль ноги или стопы (после обезболивания), с которой нога хромает и бег недоступен.");
        bind("legPainNoJumpThreshold", "Боль ноги или стопы, с которой нельзя прыгать.");
        bind("legPainLimpPenalty", "Минус скорость за каждую больную ногу.");
        bind("armBreakSpeedMain", "Плохая рабочая рука: скорость ломания блоков (множитель).");
        bind("armBreakSpeedOff", "Плохая вторая рука: скорость ломания блоков.");
        bind("armsDisabledBreakSpeed", "Обе руки сломаны: скорость ломания блоков.");
        B.pop();

        B.comment("Место попадания по высоте, доля роста (п. 2.2).").push("hit_location");
        FEET_TOP = B.comment("Стопы — до.").defineInRange("feet_top", HitLocator.feetTop, 0.0, 1.0);
        LEGS_TOP = B.comment("Ноги — до.").defineInRange("legs_top", HitLocator.legsTop, 0.0, 1.0);
        ABDOMEN_TOP = B.comment("Живот — до.").defineInRange("abdomen_top", HitLocator.abdomenTop, 0.0, 1.0);
        CHEST_TOP = B.comment("Грудь — до; выше голова.").defineInRange("chest_top", HitLocator.chestTop, 0.0, 1.0);
        ARM_LATERAL = B.comment("Удар на высоте туловища дальше этой доли полуширины от оси — в руку.").defineInRange("arm_lateral", HitLocator.armLateral, 0.0, 1.0);
        B.pop();

        B.comment("TaCZ и Zero Contact (п. 3.4). Часть тела, броню и исход считает RP Medicine, Zero Contact даёт предметы и классы патронов.").push("guns");
        ZC_POWERFUL_ROUND_DAMAGE = B.comment("Не используется с 0.22.2 (исход считает общая баллистика), ключ оставлен для старых конфигов.").defineInRange("powerful_round_damage", 8.0, 0.0, 1000.0);
        ZC_PLATE_BLUNT_FACTOR = B.comment("Не используется с 0.22.2: долю ушиба за плитой задаёт сама броня.")
                .defineInRange("plate_blunt_factor", 0.5, 0.0, 1.0);
        ZC_HELMET_CONCUSSION = B.comment("Не используется с 0.22.2: контузия считается от силы пули (helmetConcussionPerForce).").defineInRange("helmet_concussion", 25.0, 0.0, 100.0);
        AIRGUN_AMMO = B.comment("Патроны пневматики (id патрона TaCZ): правило gun/airgun вместо огнестрельного; плита и шлем - шарик отскакивает, максимум синяк.")
                .defineListAllowEmpty(List.of("airgun_ammo"), () -> List.of("s5guns:steel_bb"), o -> o instanceof String);
        BALLISTIC_ARMOR = B.comment("Баллистика чужой брони при Zero Contact (своих предметов он не знает, и пуля шла без защиты).",
                        "Запись: id=класс,рикошет,пробитие,тупой,прочность. Множители и класс - как в предметах Zero Contact",
                        "(protection_class, hurt_modifier). Прочность - сколько попаданий держит защита, износ на предмете (RpmBallisticWear).",
                        "Шлем - слот головы, грудь и руки - нагрудник, ноги - поножи, ступни - ботинки.")
                .defineListAllowEmpty(List.of("ballistic_armor"), () -> List.of(
                        "marbledsarsenal:helmet_cm7m_gas_mask=6,0.35,0.70,0.32,192",
                        "marbledsarsenal:un_helmet_cm7m_gas_mask=6,0.35,0.70,0.32,192",
                        "marbledsarsenal:olive_helmet_cm7m_gas_mask=6,0.35,0.70,0.32,192",
                        "marbledsarsenal:swat_armor_helmet=6,0.35,0.70,0.32,192",
                        "marbledsarsenal:swat_armor_chestplate=6,0.35,0.98,0.20,144",
                        "marbledsarsenal:swat_armor_leggings=6,0.35,0.98,0.20,144",
                        "marbledsarsenal:swat_armor_boots=6,0.35,0.98,0.20,144",
                        "marbledsarsenal:combat_helmet=4,0.35,0.95,0.55,192",
                        "marbledsarsenal:un_combat_helmet=4,0.35,0.95,0.55,192",
                        "marbledsarsenal:olive_combat_helmet=4,0.35,0.95,0.55,192",
                        "marbledsarsenal:medical_combat_helmet=4,0.35,0.95,0.55,192",
                        "marbledsarsenal:helmet_cm6m_gas_mask=4,0.35,0.95,0.55,192",
                        "marbledsarsenal:un_helmet_cm6m_gas_mask=4,0.35,0.95,0.55,192",
                        "marbledsarsenal:olive_helmet_cm6m_gas_mask=4,0.35,0.95,0.55,192",
                        "marbledsarsenal:helmet_cm8m_gas_mask=4,0.35,0.95,0.55,192",
                        "marbledsarsenal:un_helmet_cm8m_gas_mask=4,0.35,0.95,0.55,192",
                        "marbledsarsenal:olive_helmet_cm8m_gas_mask=4,0.35,0.95,0.55,192",
                        "marbledsarsenal:winter_military_armor_helmet=4,0.35,0.95,0.55,192",
                        "marbledsarsenal:desert_military_armor_helmet=4,0.35,0.95,0.55,192",
                        "marbledsarsenal:black_plate_carrier_light=3,0.20,0.87,0.20,288",
                        "marbledsarsenal:olive_plate_carrier_light=3,0.20,0.87,0.20,288",
                        "marbledsarsenal:black_plate_carrier_heavy=5,0.15,0.85,0.33,288",
                        "marbledsarsenal:olive_plate_carrier_heavy=5,0.15,0.85,0.33,288",
                        "marbledsarsenal:winter_military_armor_chestplate=4,0.20,0.90,0.30,192",
                        "marbledsarsenal:desert_military_armor_chestplate=4,0.20,0.90,0.30,192",
                        "marbledsarsenal:winter_military_armor_leggings=2,0.35,1.0,0.50,96",
                        "marbledsarsenal:winter_military_armor_boots=2,0.35,1.0,0.50,96",
                        "marbledsarsenal:desert_military_armor_leggings=2,0.35,1.0,0.50,96",
                        "marbledsarsenal:desert_military_armor_boots=2,0.35,1.0,0.50,96",
                        "marbledsarsenal:riot_armor_helmet=3,0.35,1.0,0.60,144",
                        "marbledsarsenal:riot_armor_chestplate=3,0.35,1.0,0.40,144",
                        "marbledsarsenal:riot_armor_leggings=2,0.35,1.0,0.50,96",
                        "marbledsarsenal:riot_armor_boots=2,0.35,1.0,0.50,96",
                        "marbledsarsenal:olive_juggernaut_armor_helmet=9,0.35,0.84,0.33,288",
                        "marbledsarsenal:black_juggernaut_armor_helmet=9,0.35,0.84,0.33,288",
                        "marbledsarsenal:olive_juggernaut_armor_chestplate=7,0.15,0.80,0.08,288",
                        "marbledsarsenal:black_juggernaut_armor_chestplate=7,0.15,0.80,0.08,288",
                        "marbledsarsenal:olive_juggernaut_armor_leggings=6,0.35,0.90,0.20,192",
                        "marbledsarsenal:olive_juggernaut_armor_boots=6,0.35,0.90,0.20,192",
                        "marbledsarsenal:black_juggernaut_armor_leggings=6,0.35,0.90,0.20,192",
                        "marbledsarsenal:black_juggernaut_armor_boots=6,0.35,0.90,0.20,192"), o -> o instanceof String);
        AIRGUN_OPEN_SEVERITY = B.comment("Пневматика: с такой тяжести вместо синяка неглубокая рана (gun/airgun_open).")
                .defineInRange("airgun_open_severity", 3.0, 0.0, 100.0);
        bind("ballisticMaxForce", "Единая баллистика: потолок силы одного выстрела D_max в формуле D = T / (1 + T / D_max).");
        bind("helmetConcussionPerForce", "Шлем остановил пулю или увёл в рикошет: контузия за 1 единицу силы D.");
        HELMET_PROTECTS_FULL_HEAD = B.comment("Шлем защищает всю голову целиком одинаково (вместе с лицом). Если выключить — лицо открыто без забрала.")
                .define("helmet_protects_full_head", true);
        HELMET_PROTECT_FACE_FROM_MOBS = B.comment("Запасная защита: если helmet_protects_full_head выключен, от выстрелов мобов лицо под шлемом всё равно закрыто.")
                .define("helmet_protect_face_from_mobs", true);
        HEADSHOT_MULTIPLIER_ENABLED = B.comment("Множитель хедшота ствола TaCZ по голове без шлема. Выключен: пуля в голову бьёт с обычной силой,",
                        "отметка хедшота у стрелка остаётся.")
                .define("headshot_multiplier_enabled", false);
        BULLETS_ALLOW_ABSORPTION = B.comment("Золотые яблоки (поглощение) гасят урон пуль так же, как остальной урон.")
                .define("bullets_allow_absorption", true);
        BULLETS_ALLOW_RESISTANCE = B.comment("Эффект «Сопротивление урону» действует на пули.")
                .define("bullets_allow_resistance", true);
        BULLETS_ALLOW_PROTECTION_ENCHANT = B.comment("Зачарования «Защита» действуют на пули.")
                .define("bullets_allow_protection_enchant", true);
        HITBOX_SKELETON_ENABLED = B.comment("Определять часть тела и угол встречи по 11-боксовому анатомическому скелету RP Core (с историей под пинг).")
                .define("hitbox_skeleton_enabled", true);
        HITBOX_TACZ_MIXIN_ENABLED = B.comment("Пули TaCZ проверяют попадание прямо по 11 коробкам скелета (мимо углов ванильного хитбокса, честные лежачие и трупы).")
                .define("hitbox_tacz_mixin_enabled", true);
        HITBOX_MARGIN_PIXELS = B.comment("Запас по краям анатомических коробок скелета, модельных пикселей (1 пиксель ≈ 0,059 блока).")
                .defineInRange("hitbox_margin_pixels", 1.0, 0.0, 4.0);
        B.pop();

        B.comment("Упрощённые травмы мобов (п. 12). Список мобов — в датапаке rpmedicine/mobs.").push("mobs");
        MOB_BLEED_DAMAGE_PER_SEVERITY = B.comment("Кровотечение моба: урон в секунду на 1 мл/мин кровотечения ран.").defineInRange("bleed_damage_per_ml", 0.003, 0.0, 10.0);
        MOB_BLEED_SECONDS = B.comment("Кровотечение моба длится, секунды.").defineInRange("bleed_seconds", 20.0, 0.0, 3600.0);
        MOB_STUN_SECONDS = B.comment("Болевой шок моба: оглушение, секунды.").defineInRange("stun_seconds", 2.0, 0.0, 60.0);
        B.pop();

        B.comment("Госпиталь (второй этап, п. 2). Какие блоки что делают — датапак rpmedicine/hospital_blocks.").push("hospital");
        bind("bedHealFactor", "На больничной койке заживление быстрее во столько раз.");
        bind("bedBloodRegenFactor", "На больничной койке кровь восстанавливается быстрее во столько раз.");
        bind("bedBrainRecoveryFactor", "На больничной койке мозг восстанавливается быстрее во столько раз.");
        bind("oxygenTherapyFactor", "Койка рядом с источником кислорода: потолок SpO2 возвращается к норме на эту долю потери (0–1).");
        bind("monitorAlarmSpo2", "Монитор звучит тревогой при SpO2 ниже (и при остановке сердца).");
        MONITOR_MIN_LEVEL = B.comment("Цифры монитора видит тот, у кого уровень «Медицины» не ниже (0 — все).").defineInRange("monitor_min_level", 0, 0, 10);
        MONITOR_VIEW_DISTANCE = B.comment("Цифры монитора видны с расстояния до, блоки.").defineInRange("monitor_view_distance", 6.0, 1.0, 32.0);
        B.pop();

        B.comment("Кровь: группы, забор, переливание (второй этап, п. 4).").push("blood_transfusion");
        bindArray("bloodTypeWeights", "Распределение групп крови при первом входе: O−, O+, A−, A+, B−, B+, AB−, AB+ (веса).");
        RANDOM_BLOOD_TYPE = B.comment("Группа крови задаётся случайно при первом входе (иначе — «не задана», пока ГМ не впишет командой).").define("random_blood_type", true);
        bind("bloodBagVolume", "Объём пакета крови, мл.");
        bind("transfusionSeconds", "Пакет крови капает столько секунд.");
        bind("donationMaxLossFraction", "Брать кровь можно, пока донор потерял не больше этой доли.");
        bind("transfusionReactionMinMinutes", "Реакция на несовместимую кровь длится после остановки капельницы не меньше, минуты.");
        bind("transfusionReactionMaxMinutes", "… и не больше, минуты.");
        bind("transfusionReactionFever", "Реакция: лихорадка, °C.");
        bind("transfusionReactionPain", "Реакция: боль в спине и груди.");
        bind("transfusionReactionPressureDrop", "Реакция: падение давления.");
        bind("transfusionReactionArrestChance", "Реакция: шанс фибрилляции в начале.");
        bind("bloodSpoilWarmHours", "Пакет вне холодильника портится за столько часов работы сервера.");
        bind("bloodSpoilFridgeDays", "Пакет в холодильнике портится за столько дней работы сервера.");
        B.pop();

        B.comment("Инфекция ран, иммунитет, сепсис (второй этап, п. 5). Время — в сети.").push("infection");
        bind("infectionEnabled", "Инфекция ран включена.");
        bindMap("infectionChance", "Шанс заражения раны");
        bind("infectionCheckMinMinutes", "Рана проверяется на заражение не раньше, минуты после ранения.");
        bind("infectionCheckMaxMinutes", "… и не позже, минуты.");
        bind("dressingInfectionReduction", "Повязка снижает шанс заражения: ×(1 − это × качество повязки).");
        bind("antisepticInfectionFactor", "Антисептик: множитель шанса заражения.");
        bind("dirtyWaterInfectionFactor", "Ранен в воде: множитель шанса заражения.");
        bind("nonSterileInfectionFactor", "Нестерильный инструмент: множитель шанса заражения.");
        bind("bedInfectionFactor", "Больничная койка: множитель шанса заражения.");
        bind("foreignBodyInfectionHours", "Пуля или осколок внутри дольше стольких часов — повторная проверка раны.");
        bind("foreignBodyInfectionFactor", "… с таким множителем шанса.");
        bind("infectionGrowthPerHour", "Рост инфекции в ране, % в час.");
        bind("immuneGrowthPerHour", "Ответ иммунитета на рану, % в час (кто первым дойдёт до 100).");
        bind("infectionPain", "Заражённая рана болит сильнее на.");
        bind("immunityBloodLossFraction", "Иммунитет слабее при потере крови больше этой доли…");
        bind("immunityBloodLossFactor", "… во столько раз.");
        bind("immunityHungerFactor", "Иммунитет при голоде и жажде: множитель.");
        bind("immunitySepsisFactor", "Иммунитет при сепсисе от 30 %: множитель.");
        bind("immunityBedFactor", "Иммунитет на больничной койке: множитель.");
        bind("immunitySleepFactor", "Иммунитет во сне (кровать, спальник, /sleep, койка): множитель.");
        bind("bedRestHealFactor", "Лежит в обычной кровати или спальнике, даже без сна: заживление ×. Медкровать — вместо этого bed_heal_factor.");
        bind("sleepHealFactor", "Спит по-настоящему: заживление × (сверху кровати).");
        bind("stressPulseFrom", "Стресс (RP Psyche), с которого растёт пульс.");
        bind("stressPulseFull", "Стресс, при котором прибавка к пульсу наибольшая.");
        bind("stressPulseMax", "Наибольшая прибавка к пульсу от стресса, уд/мин.");
        bind("stressSteadyFrom", "Стресс, с которого дрожат руки в мини-играх.");
        bind("stressSteadyLoss", "Твёрдость руки при стрессе 100: минус столько (доля).");
        bind("sleepSteadyStage2", "Сонливость (RP Needs): твёрдость руки минус столько (доля).");
        bind("sleepSteadyStage3", "Валится с ног и дальше: твёрдость руки минус столько (доля).");
        bind("sepsisPerHourPerSource", "Сепсис растёт от каждой раны с инфекцией 100 %, % в час.");
        bind("spoiledBloodSepsis", "Испорченная кровь: сепсис сразу, %.");
        bind("spoiledBloodSepsisPerHour", "Испорченная кровь: рост сепсиса, % в час…");
        bind("spoiledBloodSepsisHours", "… в течение стольких часов.");
        bind("sepsisAntibioticDeclinePerHour", "Сепсис спадает под антибиотиком силы 10, % в час.");
        bind("sepsisNaturalDeclinePerHour", "Лёгкий сепсис (ниже 30 %) без источника и антибиотика спадает сам, % в час. Тяжёлый — только под антибиотиком.");
        bind("sepsisPressureDrop30", "Сепсис от 30 %: давление ниже на.");
        bind("sepsisPressureDrop60", "Сепсис от 60 %: давление ниже на.");
        bind("sepsisConsciousnessLimit", "Сепсис от 30 %: сознание не выше.");
        bind("sepsisSpo2Penalty", "Сепсис от 60 %: потолок SpO2 ниже на.");
        bind("sepsisFibrillationPerHour", "Сепсис от 60 %: шанс фибрилляции в час.");
        B.pop();

        B.comment("Бытовые падения: свеситься с уступа и ловля (docs/16_falls.md).").push("falls");
        bind("fallHangEnabled", "Свеситься: стоял на Shift у края, отпустил и сразу сошёл — падение короче.");
        bind("fallHangReduction", "Насколько короче падение, блоков.");
        bindInt("fallHangHoldTicks", "Shift надо держать на земле не меньше, тиков.", 0, 200);
        bindInt("fallHangWindowTicks", "Отпустил Shift не раньше чем за столько тиков до отрыва от земли.", 1, 200);
        bind("fallHangAllowJump", "Спрыгнуть после отпущенного Shift тоже считается (иначе только сойти шагом).");
        bind("fallHangMaxSpeed", "Горизонтальная скорость в момент отрыва не выше, блоков за тик (шаг ~0,22, бег ~0,28).");
        bind("fallHangNeedsArm", "Нужна хотя бы одна рука без перелома, вывиха и ослабления.");
        bind("fallHangStamina", "Плата выносливостью за то, что свесился (при 1000 максимума).");
        bind("fallCatchEnabled", "Ловля падающего другим игроком: в сознании, пустые руки, стоит рядом и смотрит на падающего.");
        bind("fallCatchRadius", "Ловец не дальше от точки приземления, блоков по горизонтали.");
        bind("fallCatchViewAngle", "Угол между взглядом ловца и падающим не больше, градусов.");
        bind("fallCatchLookUpPitch", "Вместо взгляда на падающего — смотрит вверх не меньше чем на столько градусов (0 — выключено).");
        bindInt("fallCatchSeenTicks", "Смотрел хотя бы столько тиков…", 1, 200);
        bindInt("fallCatchWindowTicks", "… из последних стольких.", 1, 200);
        bind("fallCatchMinFall", "Падение отслеживается с такой высоты, блоков.");
        bind("fallCatchMaxSpeed", "Ловец стоит: горизонтальная скорость не выше, блоков за тик.");
        bindInt("fallCatchMaxCatchers", "Ловцов не больше.", 1, 8);
        bind("fallCatchReductionFirst", "Насколько короче падение от первого ловца, блоков.");
        bind("fallCatchReductionSecond", "… от второго (третий и дальше не считаются).");
        bind("fallCatchMaxDamage", "Полная ловля до этого урона падения; дальше слабее, при двойном уроне не помогает.");
        bind("fallCatchStaminaPerDamage", "Выносливость ловцов на единицу урона падения (делится). Не хватает — ловля слабее.");
        bind("fallCatchHurtFrom", "Ловцу больно с такого урона падения: ушиб рук и груди.");
        bind("fallCatchHurtPerDamage", "Урон ловцу на единицу урона падения сверх порога (делится между ловцами).");
        bindInt("fallCatchSlowTicks", "Ловец после ловли замедлен, тиков.", 0, 400);
        B.pop();

        B.comment("Шрамы и следы травм (П11, docs/15_scars_and_wear.md). Следы 0–100 на каждой части: не проходят сами, не снимаются /rpmedicine heal и смертью; стирают вайп персонажа, ампутация, Регенератин (доля) и /rpmedicine scars.").push("scars");
        bind("scarsEnabled", "Шрамы и следы травм включены.");
        bind("scarMinPeak", "Шрам остаётся от раны с пиком тяжести не меньше (ссадины и мелочь — без шрама).");
        bindMap("scarPointsPer100", "Следов от зажившей раны с пиком тяжести 100");
        bind("scarSurgicalPer100", "То же для операционного разреза.");
        bind("scarSutureBest", "Множитель шрама зашитой раны при идеальном шве (качество 1).");
        bind("scarSutureWorst", "… при худшем шве (качество 0,4 — ошибка медика).");
        bind("scarOpenFactor", "Рану надо было зашить, а она зажила открытой — множитель.");
        bind("scarOpenFromPeak", "… считается для ран с пиком тяжести от.");
        bind("scarInfectedFactor", "Рана была заражена — множитель.");
        bind("scarDressedThermalFactor", "Ожог или обморожение заживали под повязкой — множитель.");
        bind("traumaFractureClosed", "Следов от сросшегося закрытого перелома.");
        bind("traumaFractureOpen", "… открытого.");
        bind("traumaFractureRibs", "… рёбер.");
        bind("malunionChance", "Неправильное срастание: шанс = (1 − качество шины) × это; остеосинтез — без риска.");
        bind("traumaMalunion", "Следов сверху при неправильном срастании.");
        bind("traumaDislocation", "Следов от вправленного вывиха.");
        bind("traumaMaxLoss", "Сколько максимума части отнимает единица следов (0,5: следы 100 — максимум 50).");
        bind("traumaMild", "Порог следов: с него часть немного мешает и ноет.");
        bind("traumaSevere", "Порог следов: с него мешает сильнее.");
        bind("repeatFractureHealFactor", "Повторный перелом: заживление × это за каждое прежнее срастание.");
        bind("repeatFractureHealMin", "… не ниже.");
        bind("repeatDislocationStep", "Повторный вывих: шанс выше на эту долю за каждый прежний.");
        bind("repeatDislocationMax", "… не больше чем во столько раз.");
        bind("concussionRepeatHours", "Повторное сотрясение в течение стольких RP-часов тяжелее.");
        bind("concussionRepeatFactor", "… во столько раз.");
        bind("regenerineShare", "Регенератин снимает такую долю нынешних следов части.");
        bind("scarredStartTrauma", "Перк «Лицо со шрамом» (RP Perks): следов на каждой части с начала.");
        bind("traumaArmSteadyMild", "Рука со следами от первого порога: твёрдость руки в мини-играх ×.");
        bind("traumaArmSteadySevere", "… от второго порога.");
        bind("traumaArmUseSevere", "Рука со следами от второго порога: время использования предметов ×.");
        bind("traumaLegStaminaRegenMild", "Нога или стопа со следами от первого порога: восстановление выносливости ×.");
        bind("traumaLegStaminaRegenSevere", "… от второго порога.");
        bind("traumaLegSpeedSevere", "Нога или стопа со следами от второго порога: минус скорость (лёгкая хромота).");
        bind("traumaChestCapMild", "Грудь со следами от первого порога: потолок выносливости ×.");
        bind("traumaChestCapSevere", "… от второго порога.");
        bind("traumaChestRegenSevere", "Грудь от второго порога: восстановление выносливости × (одышка раньше).");
        bind("traumaAbdomenHungry", "Живот со следами: голод — сытость ниже этой доли.");
        bind("traumaAbdomenHungerRegen", "Живот со следами от первого порога при голоде: восстановление выносливости ×.");
        bind("traumaAbdomenInternalSevere", "Живот со следами от второго порога: внутреннее кровотечение ×.");
        bind("headachePerHourMild", "Голова со следами от первого порога: шанс головной боли за RP-час.");
        bind("headachePerHourSevere", "… от второго порога.");
        bind("headachePain", "Сила головной боли.");
        bind("headacheSeconds", "Длительность головной боли, секунд.");
        bind("achePainMild", "Старые раны ноют (от первого порога): боль части.");
        bind("achePainSevere", "… от второго порога.");
        bind("acheColdShift", "Ноют на холоде: температура среды сдвинута вниз хотя бы на столько, °C.");
        bind("acheSprintSeconds", "Ноют после нагрузки: столько секунд бега без долгого отдыха.");
        bind("acheSeconds", "Ноют столько секунд после холода или нагрузки.");
        B.pop();

        B.comment("Вывихи, извлечение пуль, швы (второй этап, п. 7–8).").push("procedures");
        bind("dislocationsEnabled", "Вывихи включены.");
        bind("dislocationChancePerSeverity", "Шанс вывиха от тупого удара по конечности на единицу тяжести.");
        bind("carryDislocationChance", "Шанс вывиха плеча, когда лежачего поднимают на плечо.");
        bind("dislocationPain", "Боль вывиха.");
        bind("dislocationSpeedPenalty", "Вывихнутая нога или стопа: минус скорость.");
        bind("reductionPain", "Вправление без обезболивания: боль…");
        bind("reductionPainSeconds", "… столько секунд.");
        bind("reductionFractureChance", "Неудачное вправление: шанс перелома.");
        bind("extractionPain", "Извлечение пули без обезболивания: боль (может дать болевой шок)…");
        bind("extractionPainSeconds", "… столько секунд.");
        bind("extractionErrorSeverity", "Ошибка пинцетом: порез такой тяжести.");
        bind("procedureAnalgesia", "Обезболивание не меньше этого снимает боль манипуляций.");
        bind("sutureHealFactor", "Зашитая рана заживает быстрее во столько раз.");
        bind("weakSutureBleedFactor", "Слабый шов кровит такой долей от обычного.");
        B.pop();

        B.comment("Мини-игры лечения вне боя (второй этап, п. 9).").push("minigames");
        bind("minigamesEnabled", "Мини-игры включены (иначе всё прогресс-баром, как на первом этапе).");
        bind("combatSeconds", "«Бой»: медик или пациент получали урон за столько секунд — только прогресс-бар. Ещё бой — нокдаун с таймером и клиническая смерть.");
        bind("minigameFailQuality", "Качество мини-игры (0–1) ниже — ошибка медика.");
        bind("minigameRefuseAllowed", "Можно отказаться от мини-игры (и выбрать «без мини-игр» в настройках игрока): тогда прогресс-бар. Выключить — мини-игры обязательны и не пропускаются.");
        bind("headPenetratingBrainPerSeverity", "Проникающее ранение головы: мозг теряет столько процентов за единицу тяжести раны.");
        bind("headPenetratingConcussionPerSeverity", "Проникающее ранение головы: контузия за единицу тяжести (от 70 — нокаут).");
        bind("ambuCeilingFactor", "Мешок Амбу возвращает такую долю потерянного потолка SpO2 (повреждённые лёгкие, шок).");
        bind("dripDownedFactor", "Переливание крови лежачему (нокдаун, клиническая смерть) быстрее во столько раз.");
        bind("defibAfterCprSeconds", "Разряд дефибриллятора — в течение стольких секунд после компрессий СЛР.");
        bind("minigamesInCombat", "Мини-игры и в бою; выключить — в бою (урон за последние секунды) только прогресс-бар.");
        bind("minigameRefuseTimeFactor", "Отказ: прогресс-бар дольше во столько раз…");
        bind("minigameRefuseErrorFactor", "… и шанс ошибки выше во столько раз.");
        B.pop();

        B.comment("Голод, жажда, среда. Голод и жажду ведёт RP Culinary (без него — ванильная сытость и вода LSO); с LSO температуру среды считает он.").push("survival");
        bind("dehydrationThreshold", "Вода ниже этой доли (0–1) — обезвоживание.");
        bind("dehydrationVolumeLoss", "При полном обезвоживании давление считается как при объёме крови меньше на эту долю.");
        bind("hungerThreshold", "Сытость ниже этой доли (0–1) — голод.");
        bind("hungerHealFactor", "Заживление при голоде: множитель.");
        bind("foodLossPerHour", "Прокрутка голода /rptime без RP Culinary: ванильной сытости за час, единиц из 20.");
        bind("lsoThirstLossPerHour", "Прокрутка голода /rptime без RP Culinary, с LSO: воды LSO за час, единиц из 20.");
        bind("coldBiomeTempShift", "Без LSO: сдвиг температуры тела в холодном биоме, °C.");
        bind("hotBiomeTempShift", "Без LSO: сдвиг температуры тела в жарком биоме, °C.");
        bind("powderSnowTempShift", "Без LSO: сдвиг температуры тела в рыхлом снегу, °C.");
        bind("lsoTempScale", "С LSO: °C тела на одну единицу температуры LSO за пределами нормы (16–24).");
        bind("feverToLso", "Лихорадка поднимает температуру LSO: единиц на 1 °C жара.");
        B.pop();

        B.comment("Органы (третий этап, п. 2): повреждение 0–100 %.").push("organs");
        bind("organsEnabled", "Органы включены.");
        bind("gunshotOrganChance", "Шанс задеть орган огнестрелом в грудь или живот.");
        bind("stabOrganChance", "Шанс задеть орган колотой раной.");
        bind("shrapnelOrganChance", "Шанс задеть орган осколком.");
        bind("organDamagePerSeverityMin", "Урон органу: от такой доли тяжести раны…");
        bind("organDamagePerSeverityMax", "… до такой.");
        bind("bluntOrganMinDamage", "Тупой удар по груди или животу сильнее этого урона — ушиб органа.");
        bind("bluntOrganFactor", "Ушиб органа: доля урона.");
        bind("abdominalGunshotInfects", "Огнестрел в орган живота — рана сразу заражена.");
        bind("organSelfHealLimit", "Ниже этого (%) орган заживает сам; выше — только операцией.");
        bind("organHealPerHour", "Заживление органа, % в час в сети.");
        bind("sepsisOrganPerHour", "Сепсис от 30 %: все органы теряют столько % в час.");
        bind("hypoxiaOrganSpo2", "SpO2 ниже — сердце страдает от гипоксии…");
        bind("hypoxiaHeartPerHour", "… на столько % в час.");
        bind("lowPressureKidneys", "Давление ниже — почки страдают…");
        bind("lowPressureKidneysPerHour", "… на столько % в час.");
        bind("heartFibrillationPerHour", "Сердце от 50 %: шанс фибрилляции в час при нагрузке (пульс > 130 или кровопотеря > 30 %).");
        bind("heartFailurePressure", "Сердце от 80 %: давление ниже на столько.");
        bind("lungsSpo2Penalty50", "Лёгкие от 50 %: потолок SpO2 ниже на столько.");
        bind("lungsSpo2Penalty80", "Лёгкие от 80 %: потолок SpO2 ниже на столько.");
        bind("liverBleedFactor50", "Печень от 50 %: кровотечение сильнее во столько раз.");
        bind("liverBleedFactor80", "Печень от 80 %: кровотечение сильнее во столько раз.");
        bind("liverFailureInternalBleed", "Печень 100 %: внутреннее кровотечение в живот не меньше, мл/мин.");
        bind("kidneyBrainPerHour80", "Почки от 80 %: мозг теряет % в час.");
        bind("kidneyBrainPerHour100", "Почки 100 %: мозг теряет % в час.");
        bind("missingOrganBrainPerHour", "Нет печени или почек: мозг теряет % в час.");
        bind("organPainFactor", "Боль от органа: доля его повреждения.");
        B.pop();

        B.comment("Анестезия (третий этап, п. 3). Препараты — в датапаке drugs.").push("anesthesia");
        bind("localAnesthesiaPainFactor", "Местная анестезия: доля оставшейся боли части (0–1).");
        B.pop();

        B.comment("Ванильные эффекты (второй этап, п. 13).").push("vanilla");
        bind("poisonNauseaSeconds", "Отравление: тошнота держится ещё столько секунд после эффекта.");
        bind("poisonVomitIntervalSeconds", "Отравление: рвота раз в столько секунд.");
        bind("vomitThirstLoss", "Рвота: воды минус столько процентов (через RP Culinary).");
        bind("vomitLsoThirstLoss", "Рвота без RP Culinary, с LSO: его воды минус столько единиц из 20.");
        bind("instantDamagePainPerDamage", "Мгновенный урон (зелье, стрела, облако): острая боль за единицу урона.");
        bind("instantDamagePainSeconds", "Мгновенный урон: боль держится столько секунд.");
        bind("goldenAppleAdrenalineSeconds", "Золотое яблоко: адреналин, секунд.");
        bind("totemBloodFraction", "Тотем бессмертия: кровь не ниже этой доли нормы.");
        bind("stabilizationFactor", "Набор стабилизации: таймер нокдауна тает во столько раз медленнее.");
        bind("stabilizationSeconds", "Набор стабилизации: сколько секунд действует (один раз за нокдаун).");
        bind("doseByWeight", "Доза препарата действует по весу: стандартная доза — на эталонный вес.");
        bind("doseReferenceWeight", "Эталонный вес для стандартной дозы, кг.");
        bind("doseWeightExponent", "Насколько сильно вес меняет действие дозы (степень).");
        bind("overdoseDoseFactor", "Действующая разовая доза выше этой доли нормы — шанс передозировки.");
        bind("dosingMinLevel", "С какого уровня медицины шприц с ампулой позволяет выбрать дозу.");
        bind("dosingHintLevel", "С какого уровня экран дозы подсказывает, сколько мл нужно пациенту.");
        bind("dosingExactHintLevel", "С какого уровня подсказка дозы учитывает «Стойкий организм».");
        bind("dripIvStandFactor", "Во сколько раз быстрее капельница и переливание у стойки.");
        bind("dripBedFactor", "Во сколько раз быстрее капельница и переливание на койке (со стойкой — перемножается).");
        bind("restrainedProcedurePain", "Острая боль от процедуры в сознании на столе с фиксацией (воздуховод, интубация).");
        bind("substancesEnabled", "Вещества: толерантность, зависимость, ломка, опьянение.");
        bind("toleranceGainFactor", "Вещества: множитель прироста толерантности за дозу.");
        bind("dependenceFactor", "Вещества: множитель шанса зависимости.");
        bind("toleranceDecayPerRpDay", "Вещества: спад толерантности за RP-сутки в сети (с 0.10.0; 6 = прежние 2 в час при 3-часовых сутках).");
        bind("dependenceLossTolerance", "Вещества: ниже этой толерантности зависимость проходит.");
        String order = " По веществам: опиаты, бензодиазепины, алкоголь, никотин, кофеин, стимулятор.";
        bindArray("withdrawalOnsetRpHours", "Ломка: через сколько RP-часов без дозы начинается." + order);
        bind("withdrawalAcuteRpHours", "Ломка: острая фаза, RP-часы; потом только тяга до излечения.");
        bindArray("withdrawalPain", "Ломка: постоянная боль." + order);
        bindArray("withdrawalTremor", "Ломка: дрожь рук и прицела (1 — есть, 0 — нет)." + order);
        bindArray("withdrawalNauseaPerRpHour", "Ломка: шанс тошноты в RP-час." + order);
        bindArray("withdrawalSeizurePerRpHour", "Ломка: шанс судорог в RP-час." + order);
        bind("sedationSeizureFactor", "Ломка: под седацией шанс судорог умножается на это.");
        bind("withdrawalUseSlow", "Ломка с дрожью: во сколько раз медленнее действия руками.");
        bind("perkRelapseFactor", "Перк зависимости после излечения: множитель шанса снова стать зависимым.");
        bind("relapseTolerance", "Перк зависимости: срыв сразу поднимает толерантность до этого.");
        bind("traceDependenceFactor", "След прошедшей зависимости (без перка): множитель шанса навсегда.");
        bind("resistantAlcoholFactor", "«Стойкий организм»: множитель опьянения.");
        bind("resistantSubstanceFactor", "«Стойкий организм»: множитель действия никотина, кофеина, стимулятора.");
        bind("resistantDrugFactor", "«Стойкий организм»: множитель силы лекарств.");
        bind("resistantLiverFactor", "«Стойкий организм»: множитель вреда печени от запоев.");
        bind("alcoholLiverIntoxication", "Запой: с какого опьянения страдает печень.");
        bind("alcoholLiverDamagePerHour", "Запой: повреждение печени в час, %.");
        bind("caffeineWithdrawalSpeedPenalty", "Кофеиновая ломка: насколько медленнее ходьба (доля).");
        bind("balanceHealDeficit", "Недобор калорий (RP Culinary): заживление и иммунитет хуже на эту долю × глубину.");
        bind("balanceHealSurplus", "Избыток калорий (RP Culinary): заживление и иммунитет лучше на эту долю × глубину.");
        bind("fallWeightPerKg", "Падения: урон × (1 + это · кг сверх идеального веса 22·рост²).");
        bind("fallWeightMin", "Падения: множитель от веса не меньше.");
        bind("fallWeightMax", "Падения: множитель от веса не больше.");
        bind("obesePressure", "Ожирение: прибавка к давлению.");
        bind("obeseStaminaCap", "Ожирение: потолок выносливости (множитель).");
        bind("obeseStaminaRegen", "Ожирение: восстановление выносливости (множитель).");
        bind("underweightHeal", "Истощение: множитель заживления.");
        bind("underweightImmunity", "Истощение: множитель иммунитета.");
        bind("gunMainArmSpread", "Стрельба (нужен Tacz Attribute Add): ведущая рука ранена или сломана — множитель разброса.");
        bind("gunMainArmReload", "Стрельба: ведущая рука ранена — множитель времени перезарядки.");
        bind("gunOffArmSpread", "Стрельба: вторая рука ранена — множитель разброса.");
        bind("gunOffArmReload", "Стрельба: вторая рука ранена — множитель времени перезарядки.");
        bind("gunPainSpread", "Стрельба: заметная боль (от 30) — множитель разброса.");
        bind("gunTremorSpread", "Стрельба: опьянение или тремор ломки — множитель разброса.");
        bind("caffeineWithdrawalAttack", "Кофеиновая ломка: множитель силы удара.");
        bind("caffeineWithdrawalStaminaRegen", "Кофеиновая ломка: множитель восстановления выносливости.");
        bind("alcoholIntoxicationPerDose", "Алкоголь: опьянение за порцию (0–100).");
        bind("alcoholDecayPerHour", "Алкоголь: трезвение в час.");
        bind("intoxicationHeavy", "Алкоголь: сильное опьянение — сознание мутнеет.");
        bind("intoxicationPassOut", "Алкоголь: вырубает.");
        bind("intoxicationVomit", "Алкоголь: с этого опьянения тошнит и рвёт.");
        bind("seizureSeconds", "Ломка алкоголя: длительность судорог, с.");
        bind("nicotineAnalgesia", "Никотин: лёгкое обезболивание за дозу.");
        bind("nicotineHeartRate", "Никотин: прибавка к пульсу за дозу, уд/мин.");
        bind("smokeLungDamage", "Курение: повреждение лёгких за дозу, % (проходит само).");
        bind("alcoholicTolerance", "Перк «Алкоголик»: стартовая толерантность к алкоголю (один раз, с зависимостью).");
        bind("smokerNicotineTolerance", "Перк «Курильщик»: стартовая толерантность к никотину (один раз, с зависимостью).");
        bind("caffeineAddictTolerance", "Перк «Зависимость от кофеина»: стартовая толерантность к кофеину (один раз, с зависимостью).");
        bind("nutritionEnabled", "Питание (ведёт RP Culinary): действие нехватки и избытка нутриентов на тело.");
        bind("nutrientLow", "Питание: ниже — нехватка.");
        bind("nutrientHigh", "Питание: выше — избыток.");
        bind("balancedMin", "Питание: баланс — все запасы не ниже.");
        bind("balancedMax", "Питание: баланс — все запасы не выше.");
        bind("proteinLowHealFactor", "Нехватка белка: множитель заживления.");
        bind("proteinLowAttackPenalty", "Нехватка белка: слабее удар.");
        bind("vitaminsLowImmunityFactor", "Нехватка витаминов: множитель иммунитета.");
        bind("vitaminsLowHealFactor", "Нехватка витаминов: множитель заживления.");
        bind("fatLowColdShift", "Нехватка жира: холоднее, °C.");
        bind("carbsLowStaminaCap", "Нехватка углеводов: потолок выносливости.");
        bind("carbsLowSpeedPenalty", "Нехватка углеводов: медленнее.");
        bind("fatHighStaminaCap", "Избыток жира: потолок выносливости.");
        bind("fatHighSpeedPenalty", "Избыток жира: медленнее.");
        bind("balancedHealFactor", "Сбалансированное питание: множитель заживления.");
        bind("balancedImmunityFactor", "Сбалансированное питание: множитель иммунитета.");
        bind("sugarPerCarbGram", "Диабет: сахар за грамм углеводов.");
        bind("surgeryStepPain", "Хирургия: острая боль шага операции без обезболивания.");
        bind("surgeryStepPainSeconds", "Хирургия: сколько секунд держится боль шага.");
        bind("incisionSeverity", "Хирургия: тяжесть операционного разреза.");
        bind("openPartBleed", "Хирургия: кровотечение вскрытой части без зажима, мл/мин.");
        bind("clampedPartBleed", "Хирургия: кровотечение вскрытой части с зажимом, мл/мин.");
        bind("openPartInfectionPerMinute", "Хирургия: шанс заражения открытой части за минуту (до множителей места и стерильности).");
        bind("surgeryErrorSeverity", "Хирургия: ошибка шага — тяжесть пореза соседних тканей.");
        bind("surgeryErrorOrganDamage", "Хирургия: ошибка шага на раскрытой груди или животе — урон органу.");
        bind("organRepairAmount", "Хирургия: на сколько швы восстанавливают орган.");
        bind("osteosynthesisHealFactor", "Хирургия: во сколько раз быстрее заживает перелом после остеосинтеза.");
        bind("surgeryTableSuccess", "Место операции — операционный стол: множитель успеха.");
        bind("surgeryTableInfection", "Место операции — операционный стол: множитель заражения.");
        bind("surgeryBedSuccess", "Место операции — койка: множитель успеха.");
        bind("surgeryBedInfection", "Место операции — койка: множитель заражения.");
        bind("surgeryFieldSuccess", "Место операции — полевой хирургический набор у хирурга: множитель успеха.");
        bind("surgeryFieldInfection", "Место операции — полевой хирургический набор: множитель заражения.");
        bind("surgeryFloorSuccess", "Место операции — где угодно: множитель успеха.");
        bind("surgeryFloorInfection", "Место операции — где угодно: множитель заражения.");
        bind("surgeryNonSterileFactor", "Хирургия: нестерильный инструмент — множитель заражения.");
        bind("surgeryNoMaskFactor", "Хирургия: хирург без маски — множитель заражения.");
        bind("surgeryNoGlovesFactor", "Хирургия: хирург без перчаток — множитель заражения.");
        bindInt("gloveUses", "Перчатки грязнеют после стольких шагов операции (на другом пациенте — сразу).", 1, 10000);
        bind("dirtyGlovesFactor", "Грязные перчатки: заражение ещё во столько раз выше, чем без перчаток.");
        bindInt("maskWearMinutes", "Маска отсыревает за столько минут на лице (в сети).", 1, 100000);
        bindInt("sterilizeSeconds", "Стерилизатор: длительность цикла, секунды.", 1, 100000);
        bind("totemHealBase", "Тотем: каждая рана лечится на долю тяжести — база…");
        bind("totemHealRandom", "… плюс случайно до этой доли…");
        bind("totemHealPerLevel", "… плюс за каждый уровень медицины держащего.");
        bind("goldenAppleAnalgesia", "Золотое яблоко: сила обезболивания (зачарованное — вдвое).");
        bind("goldenAppleAnalgesiaSeconds", "Золотое яблоко: обезболивание, секунды (зачарованное — вдвое).");
        bind("explosionDeafMinSeconds", "Взрыв: глухота от столько секунд (при слабом уроне)…");
        bind("explosionDeafMaxSeconds", "… до столько (при сильном).");
        bind("explosionDeafMinDamage", "Взрыв слабее этого урона не оглушает.");
        bind("explosionDeafMaxDamage", "Взрыв с таким уроном и сильнее — самая долгая глухота.");
        bind("breathlessRespRate", "Одышка искажает речь при ЧДД выше…");
        bind("breathlessSpo2", "… или SpO2 ниже.");
        B.pop();

        B.comment("Кружение, как в MGS3: быстро крутишь персонажа (мышью или модельку в инвентаре) — кружится голова, потом тошнит.").push("spin");
        bind("spinDizzyTurns", "Обороты подряд, с которых кружится голова. 0 — выключить всё кружение.");
        bind("spinVomitTurns", "Обороты подряд, с которых тошнит.");
        bind("spinDecayPerSecond", "Сколько оборотов в секунду отпускает само (медленное оглядывание не копится).");
        bind("spinDizzySeconds", "Голова кружится столько секунд после последнего кружения.");
        bind("spinVomitDelaySeconds", "От «дурно» до рвоты, секунд.");
        bind("spinVomitCooldownSeconds", "Рвёт от кружения не чаще раза в столько секунд.");
        bind("spinVomitStaminaFraction", "Рвота от кружения: минус такая доля выносливости (0–1, RP Stamina).");
        bind("spinVomitThirstLoss", "Рвота от кружения: воды минус столько процентов (RP Culinary).");
        bind("spinVomitLsoThirstLoss", "Рвота от кружения без RP Culinary, с LSO: его воды минус столько единиц из 20.");
        bind("spinVomitKcal", "Рвота от кружения с RP Culinary: желудок пустеет и ещё минус столько ккал из запаса.");
        bind("spinVomitExhaustion", "Рвота от кружения без RP Culinary: истощение ванильного голода (4 = одна единица сытости).");
        bind("spinVomitIntoxicationCut", "Рвота от кружения выводит выпитое: опьянение минус столько (из 100); «Отравление» снимается.");
        B.pop();

        B.comment("Температура тела (второй этап, п. 5.4).").push("body_temperature");
        bind("normalBodyTemp", "Нормальная температура тела, °C.");
        bind("bodyTempChangePerMinute", "Температура меняется не быстрее, °C в минуту.");
        bind("localInfectionFever", "Лихорадка от заражённой раны (при инфекции 100 %), °C.");
        bind("sepsisFeverMin", "Лихорадка при сепсисе 10 %, °C над нормой.");
        bind("sepsisFeverMax", "Лихорадка при сепсисе 100 %, °C над нормой.");
        bind("feverHeartRatePerDegree", "Пульс чаще на столько за каждый градус выше 37.");
        B.pop();

        B.comment("Некроз, ампутации, протезы (третий этап, п. 6).").push("limbs");
        bind("necrosisIrreversible", "Некроз от этого процента — необратим (только ампутация).");
        bind("necrosisGrowthPerHour", "Некроз растёт на столько процентов в час, пока причина есть (жгут, ишемия, сепсис).");
        bind("necrosisSelfGrowthPerHour", "Необратимый некроз растёт сам на столько процентов в час.");
        bind("necrosisRecoveryPerHour", "Обратимый некроз под антибиотиком уходит на столько процентов в час.");
        bind("necrosisSepsisThreshold", "Сепсис от этого процента может запустить некроз рук и стоп.");
        bind("necrosisSepsisChancePerHour", "Шанс в час, что при таком сепсисе начнётся некроз конечности.");
        bind("necrosisSepsisPerHour", "Каждая необратимо омертвевшая часть добавляет столько процентов сепсиса в час.");
        bind("stumpSeverity", "Культя после ампутации: рана под швами такой тяжести.");
        bind("traumaticAmputation", "Травматическая ампутация: сильный удар может оторвать сломанную конечность.");
        bind("traumaticAmputationDamage", "Отрыв — при уроне по сломанной конечности больше этого (удар, пуля).");
        bind("traumaticAmputationBlastDamage", "Отрыв взрывом — при доле урона взрыва на сломанную конечность больше этого.");
        bind("traumaticAmputationChance", "Шанс отрыва при таком уроне.");
        bind("traumaticStumpSeverity", "Рана культи при отрыве.");
        bind("traumaticAmputationPain", "Острая боль при отрыве.");
        bind("prostheticFootSpeedPenalty", "Протез стопы: медленнее на эту долю.");
        bind("pegLegSpeedPenalty", "Деревянная нога: медленнее на эту долю (и без бега).");
        bind("mannequinLegSpeedPenalty", "Нога манекена: медленнее на эту долю (и без бега).");
        bind("mechanicalLegSpeedPenalty", "Механический протез ноги: медленнее на эту долю (бегать можно).");
        bind("prosthesisDamageFactor", "Протез: потеря прочности (из 100) за единицу урона по нему.");
        B.pop();

        B.comment("Органы и пересадка (третий этап, п. 7).").push("organs");
        bind("organSpoilWarmHours", "Орган вне холодильника портится за столько часов.");
        bind("organSpoilFridgeDays", "Орган в холодильнике портится за столько дней.");
        bind("limbReattachHours", "Отрезанную конечность можно пришить столько часов.");
        bind("rejectionPerHour", "Отторжение органа другой группы растёт на столько процентов в час (циклоспорин останавливает).");
        bind("reattachSeverity", "Пришитая конечность: рана такой тяжести.");
        B.pop();

        B.comment("Обмен веществ: диабет, курение, алкоголь (третий этап, п. 8).").push("metabolism");
        bind("sugarDeclinePerHour", "Сахар крови у диабетика падает на столько ммоль/л в час без еды.");
        bind("sugarPerNutrition", "Сахар растёт на столько от единицы углеводов еды.");
        bind("glucoseTabletSugar", "Таблетка глюкозы поднимает сахар на столько.");
        bind("sugarLow", "Гипогликемия: ниже этого — пот, слабость.");
        bind("sugarFaint", "Ниже этого — обморок.");
        bind("sugarBrainDamage", "Ниже этого — повреждение мозга.");
        bind("hypoglycemiaBrainPerHour", "Мозг теряет столько процентов в час при таком сахаре.");
        bind("sugarHigh", "Гипергликемия: выше этого — жажда, тошнота.");
        bind("sugarComa", "Выше этого — кома.");
        bind("hyperglycemiaThirstPerHour", "Жажда при высоком сахаре, единиц в час.");
        bind("smokerCoughsPerHour", "Курильщик кашляет столько раз в час.");
        B.pop();

        B.comment("Капсула с цианидом и жгут на шею (блок 4).").push("cyanide_neck");
        bind("cyanideSeizureSeconds", "Цианид: через столько секунд после того, как раскусил капсулу, — судороги.");
        bind("cyanideDeathSeconds", "Цианид: через столько секунд — настоящая смерть (реанимация и режим «без смерти» не спасают).");
        bind("neckTourniquetLevel", "Жгут на шею: с какого уровня медицины можно наложить (на себя — надеть в слот головы).");
        bind("neckTourniquetFaintSeconds", "Жгут на шею: через столько секунд — без сознания.");
        bind("neckTourniquetPerfusion", "Жгут на шею: какая доля крови доходит до мозга (дальше мозг гибнет как в нокдауне).");
        B.pop();

        B.comment("Боевые стимуляторы (docs/14_combat_stims.md). Сами препараты — датапак drugs.").push("stims");
        bind("stimSelfSeconds", "Укол себе, секунды.");
        bind("stimOtherSeconds", "Укол другому, секунды.");
        bind("stimRepeatExtend", "Повторная доза, пока действует, продлевает действие на такую долю обычной длительности.");
        bind("stimComedownLength", "Общий откат длится столько от длительности действия.");
        bind("stimComedownStaminaCap", "Общий откат: потолок выносливости ниже на эту долю.");
        bind("stimComedownRegen", "Общий откат: восстановление выносливости медленнее на эту долю.");
        bind("stimComedownTremor", "Общий откат: дрожь рук 0-1.");
        bind("adrenalineComedown", "Адреналин: доля общего отката (0 - нет).");
        bind("stimAdrenalineHeartLoad", "Адреналин в крови: нагрузка на сердце рядом со стимуляторами.");
        bind("stimHeartLoadArrhythmia", "Нагрузка на сердце больше 1: шанс аритмии в минуту за каждую единицу сверх 1.");
        bind("stimExhaustionPerKcal", "Голод без RP Culinary: ванильное истощение за 1 ккал.");
        bind("stimLsoThirstPerPercent", "Жажда без RP Culinary: очков воды LSO за 1 %.");
        bind("doomNauseaMinSeconds", "Обдолбос, смерть: тошнота не раньше, секунды после укола.");
        bind("doomNauseaMaxSeconds", "Обдолбос, смерть: тошнота не позже.");
        bind("doomBloodVomitAfterSeconds", "Обдолбос, смерть: кровавая рвота через столько после начала тошноты.");
        bind("doomBrainAfterSeconds", "Обдолбос, смерть: поражение мозга через столько после начала тошноты.");
        bind("doomBrainMinSeconds", "Обдолбос, смерть: мозг гибнет не быстрее, секунды.");
        bind("doomBrainMaxSeconds", "Обдолбос, смерть: мозг гибнет не дольше.");
        bind("doomArrestBrain", "Обдолбос, смерть: ниже этого мозга сердце останавливается.");
        B.pop();

        B.comment("Кровь на полу (RP Pollution через RP Core). Без RP Pollution ничего не делает.").push("stains");
        bind("stainMinBleed", "Слабее этого наружного кровотечения, мл/мин, капель нет.");
        bind("stainMlPerDrop", "Столько мл крови - одна капля на полу.");
        B.pop();

        B.comment("Живучесть: урон игрокам делится на это число (итог = это × свой множитель игрока, /rpmedicine toughness).").push("toughness");
        bind("toughness", "1 - как обычно, 2 - вдвое больше здоровья.");
        B.pop();

        B.comment("Особенности RP Perks 2.0 (0.7.0).").push("traits_2");
        bind("hardyBleedFactor", "Живучий: кровопотеря во столько раз.");
        bind("delicateBleedFactor", "Нежный: кровопотеря во столько раз.");
        bind("hardyPainFactor", "Живучий: боль во столько раз.");
        bind("delicatePainFactor", "Нежный: боль во столько раз.");
        bind("toughDamageFactor", "Крепкий: урон по частям тела во столько раз.");
        bind("fragileDamageFactor", "Хрупкий: урон по частям тела во столько раз.");
        bind("asthmaLoadPerSprintSecond", "Астматик: нагрузка за секунду бега (приступ — при 100).");
        bind("asthmaLoadDecayPerSecond", "Астматик: нагрузка спадает в секунду без бега.");
        bind("asthmaSprintSpo2Drop", "Астматик: на бегу кислород ниже на столько (при нагрузке 100).");
        bind("asthmaAttackSeconds", "Приступ астмы без ингалятора длится столько секунд.");
        bind("asthmaAttackSpo2Drop", "Приступ астмы: кислород ниже на столько.");
        bind("asthmaAttackRespRate", "Приступ астмы: дыхание чаще на столько вдохов в минуту.");
        bind("inhalerSeconds", "Ингалятор: потом столько секунд нагрузка копится медленнее.");
        bind("inhalerLoadFactor", "Ингалятор: во столько раз медленнее.");
        bind("hemophobiaPanicSeconds", "Гемофоб: увидел кровь — паника столько секунд.");
        bind("hemophobiaRadius", "Гемофоб: видит кровь на таком расстоянии (блоки).");
        bind("hemophobiaBleedSeen", "Гемофоб: кровь «видно» с такого кровотечения, мл/мин.");
        bind("hemophobiaTreatmentFactor", "Гемофоб в панике: лечит во столько раз дольше.");
        bind("hemophobiaMinigameEase", "Гемофоб в панике: мини-игры легче во столько раз (меньше 1 — труднее).");
        bind("quickWorkerFactor", "Расторопный: медицинские действия дольше во столько раз (меньше 1 — быстрее).");
        bind("slowWorkerFactor", "Медлительный: медицинские действия дольше во столько раз.");
        bind("agileMinigameEase", "Ловкий: мини-игры легче во столько раз.");
        bind("clumsyMinigameEase", "Плохая координация: мини-игры легче во столько раз (меньше 1 — труднее).");
        bind("sunHeadachePain", "Чувствительность к солнцу: днём под открытым небом без головного убора — головная боль такой силы.");
        bind("luckyCooldownMinutes", "Удачливый: не чаще раза в столько минут тяжёлая рана оказывается легче.");
        bind("luckyHeavySeverity", "Удачливый: «тяжёлая» рана — с такой тяжести (0–100).");
        bind("luckySoftSeverity", "Удачливый: …и становится такой.");
        bind("amputeeAutoMinutes", "Ампутант: не выбрал конечность за столько минут в сети — выбирается левая рука.");
        bind("asthmaWheezePerMinute", "Приступ астмы: хрип слышно рядом примерно столько раз в минуту.");
        B.pop();

        B.comment("Болезни (docs/18_diseases.md): естественные триггеры и длительность курса.").push("diseases");
        bind("diseaseNaturalEnabled", "Естественные триггеры болезней (холод, раны, живот, голова). Команды ГМа работают всегда.");
        bind("diseaseNaturalScale", "Множитель шансов естественных триггеров болезней.");
        bind("diseaseCourseScale", "Множитель длительности курса инфекций и очаговых болезней.");
        bind("diseaseAlimentaryHours", "Алиментарные болезни от ГМа: за сколько RP-часов проходят без лечения.");
        bind("diseaseLethalBrainPerHour", "Смертельные болезни на пике без лечения: потеря мозга, % в RP-час.");
        bind("diseaseComplicationChance", "Шанс осложнения (простуда или грипп переходят в пневмонию) на курс.");
        bind("naturalColdPerHour", "Простуда на сильном холоде: шанс в RP-час.");
        bind("naturalAppendicitisPerHour", "Аппендицит: шанс в RP-час.");
        bind("naturalTetanusPerHour", "Столбняк при заражённой грязной ране: шанс в RP-час.");
        bind("naturalMigrainePerHour", "Мигрень при стрессе или высоком давлении: шанс в RP-час.");
        bind("hypothermiaHeartFailurePerHourPerDegree", "Не используется (вред от температуры наносит LSO).");
        bind("heatBrainPerHourPerDegree", "Не используется (вред от температуры наносит LSO).");
        bind("appendicitisRuptureHours", "Через сколько RP-часов на пике аппендицит рвётся в перитонит.");
        B.pop();

        B.comment("Последствия питания (RP Culinary, 0.7.0).").push("nutrition_conditions");
        bind("stomachInjuryOrganDamage", "Травма желудка: повреждение ЖКТ (кишечника), %.");
        bind("stomachInjuryPain", "Травма желудка: острая боль.");
        bind("overfillPain", "Переполнение желудка: боль в животе при самом сильном.");
        bind("kidneyStonePain", "Камни в почках: фоновая боль в боку.");
        bind("overhydrationHeadache", "Перепил воды: головная боль.");
        bind("brainEdemaHeadache", "Отёк мозга: головная боль.");
        bind("highPressureHeadache", "Высокое давление: головная боль.");
        bind("brainEdemaLossPerSecond", "Отёк мозга: мозг гибнет на столько в секунду (на тяжесть сверх 0,4).");
        bind("brainEdemaSeizurePerHour", "Отёк мозга: судорог в час.");
        bind("kidneyAttackPerHour", "Камни в почках: приступов в час.");
        bind("kidneyAttackPain", "Камни в почках: боль приступа.");
        bind("scurvyHealFactor", "Цинга: заживление во столько раз (при полной тяжести).");
        bind("scurvyBruiseFactor", "Цинга: ушибы тяжелее на эту долю.");
        bind("scurvyReopenPerHour", "Тяжёлая цинга: старая рана открывается столько раз в час.");
        bind("scurvyReopenSeverity", "Тяжёлая цинга: тяжесть открывшейся раны.");
        bind("proteinDeficiencyHealFactor", "Нехватка белка: заживление во столько раз.");
        bind("highPressureShift", "Высокое давление: плюс к давлению, мм рт. ст.");
        bind("stimulantStamina", "Доза стимулятора: столько выносливости (RP Stamina).");
        bind("adrenalineStamina", "Укол адреналина: столько выносливости.");
        bind("carryStrengthDiscount", "Переноска раненого дешевле с Силой.");
        B.pop();

        B.comment("Тренировки и розетки RP Core 0.5 (0.7.0): ушибы, мышцы, нагрузка, обучение.").push("training");
        bind("bruiseMinSeverity", "Ушиб от тренировки (RP Stamina Sports): тяжесть раны при самой слабой силе.");
        bind("bruiseMaxSeverity", "Ушиб от тренировки: тяжесть раны при самой сильной.");
        bind("muscleSorePain", "Боль в мышцах (перетрудил): боль.");
        bind("muscleStrainPain", "Растяжение мышцы: боль.");
        bind("muscleTearPain", "Надрыв мышцы: боль.");
        bind("muscleSoreMinutes", "Боль в мышцах проходит за столько минут в сети.");
        bind("muscleStrainMinutes", "Растяжение заживает за столько минут.");
        bind("muscleTearMinutes", "Надрыв заживает за столько минут (нагружать нельзя до конца).");
        bind("numbChance", "«Отлежал»: шанс лёгкой боли в шее, спине, руке или ноге после сна сидя или лёжа (/sleep RP Core), 0–1.");
        bind("numbDayShare", "«Отлежал» длится такую долю RP-суток (1/36 = треть полного сна в кровати: при сутках 3 ч — 5 минут). Обезболивающее действует на эту боль как на любую.");
        bind("numbMinSleepSeconds", "«Отлежал» бывает, только если проспал хотя бы столько секунд.");
        bind("muscleSplintFactor", "С шиной на части мышцы заживают во столько раз быстрее.");
        bind("coldPackHealFactor", "Холодный пакет: ушиб проходит во столько раз быстрее.");
        bind("coldPackPainFactor", "Холодный пакет: боль ушиба умножается на это.");
        bind("warmingOintmentHealFactor", "Разогревающая мазь: забитые мышцы проходят во столько раз быстрее.");
        bind("warmingOintmentPainFactor", "Разогревающая мазь: боль забитых мышц умножается на это.");
        bind("muscleSpeedPenalty", "Растяжение или надрыв ноги: минус скорость.");
        bind("exertPainLimit", "Тренировать часть нельзя, если её боль выше этого.");
        bind("learningPainFrom", "Боль режет опыт навыков с этой боли.");
        bind("learningPainTo", "При этой боли опыт — минимальный.");
        bind("learningMin", "Минимальный множитель опыта от боли.");
        bind("externalSensationSeconds", "Ощущение от другого мода семейства (Culinary, Sports) держится столько секунд.");
        B.pop();

        SPEC = S.build();
    }

    /** Загруженный файл конфига (для перечитывания командой reload). */
    public static ModConfig loaded;

    private ServerConfig() {}

    /** Перечитать файл с диска (команда {@code /rpmedicine reload}) и применить. */
    public static void reloadFromDisk() {
        if (loaded != null && loaded.getConfigData() instanceof FileConfig fc) {
            fc.load();
            SPEC.afterReload();
        }
        apply();
    }

    /** Перечитывает конфиг в новый {@link MedicalSettings} и подменяет текущий. */
    public static void apply() {
        if (!SPEC.isLoaded()) return;
        MedicalSettings.set(S.bake());
        HitLocator.feetTop = FEET_TOP.get();
        HitLocator.legsTop = LEGS_TOP.get();
        HitLocator.abdomenTop = ABDOMEN_TOP.get();
        HitLocator.chestTop = CHEST_TOP.get();
        HitLocator.armLateral = ARM_LATERAL.get();
        RpMedicine.LOGGER.debug("RP Medicine: серверный конфиг применён");
    }

    // ------------------------------------------------------------------ связывание полей

    // Привязку ведёт SettingsBinder RP Core; эти четыре обёртки оставлены, чтобы сотни строк выше читались как раньше.

    static String snake(String camel) {
        return SettingsBinder.snake(camel);
    }

    private static void bind(String name, String comment) {
        S.bind(name, comment);
    }

    private static void bindInt(String name, String comment, int min, int max) {
        S.bindInt(name, comment, min, max);
    }

    /** Таблица по типам ран: раздел с именем поля, в нём ключ на каждый тип. */
    private static void bindMap(String name, String comment) {
        S.bindMap(name, comment + " — по типам ран.", List.of(WoundType.VALUES), t -> t.id);
    }

    /** Список чисел той же длины, что по умолчанию. */
    private static void bindArray(String name, String comment) {
        int length;
        try {
            length = ((double[]) MedicalSettings.class.getField(name).get(S.defaults())).length;
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Нет поля настроек " + name, e);
        }
        S.bindArray(name, comment + " Ровно " + length + " чисел.");
    }

    public static boolean keepAfterDeath(String what) {
        for (String s : KEEP_AFTER_DEATH.get()) if (s.toLowerCase(Locale.ROOT).equals(what)) return true;
        return false;
    }
}
