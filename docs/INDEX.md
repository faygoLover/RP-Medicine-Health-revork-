# RP Medicine (Health revork) — указатель кода

Создано `python _family/tools/mapgen.py`, версия мода 0.22.3-1.20.1-forge.
**Руками не править**: пересоздаётся скриптом. Смысл, потоки работы и рецепты — в `docs/MAP.md`.
Разбор по шаблонам, без компиляции: необычно оформленная регистрация может отсутствовать в списках.

Всего: 297 файлов, 52226 строк Java.

## 1. Пакеты

| Пакет | Файлов | Строк |
|---|---:|---:|
| `faygolover.rpmedicine` | 2 | 457 |
| `faygolover.rpmedicine.capability` | 3 | 732 |
| `faygolover.rpmedicine.client` | 20 | 3064 |
| `faygolover.rpmedicine.client.geo` | 6 | 946 |
| `faygolover.rpmedicine.client.render` | 15 | 2335 |
| `faygolover.rpmedicine.client.screen` | 17 | 5376 |
| `faygolover.rpmedicine.command` | 1 | 802 |
| `faygolover.rpmedicine.config` | 2 | 1288 |
| `faygolover.rpmedicine.core` | 49 | 11989 |
| `faygolover.rpmedicine.data` | 8 | 1063 |
| `faygolover.rpmedicine.entity` | 4 | 1431 |
| `faygolover.rpmedicine.gametest` | 12 | 3651 |
| `faygolover.rpmedicine.hospital` | 12 | 2095 |
| `faygolover.rpmedicine.integration` | 12 | 1447 |
| `faygolover.rpmedicine.integration.lso` | 1 | 56 |
| `faygolover.rpmedicine.integration.tacz` | 2 | 340 |
| `faygolover.rpmedicine.integration.voice` | 2 | 112 |
| `faygolover.rpmedicine.integration.zc` | 3 | 237 |
| `faygolover.rpmedicine.item` | 23 | 1865 |
| `faygolover.rpmedicine.medcard` | 3 | 644 |
| `faygolover.rpmedicine.menu` | 3 | 458 |
| `faygolover.rpmedicine.mixin` | 1 | 30 |
| `faygolover.rpmedicine.mixin.tacz` | 1 | 32 |
| `faygolover.rpmedicine.network` | 34 | 1889 |
| `faygolover.rpmedicine.registry` | 6 | 652 |
| `faygolover.rpmedicine.server` | 52 | 8862 |
| `faygolover.rpmedicine.stats` | 3 | 373 |

## 2. Классы

### `faygolover.rpmedicine`
- `ModSetup`, 371 — Подписка на события игровой шины Forge.
- `RpMedicine`, 86 — RP Medicine: детальная система здоровья и медицины для ролевого сервера.

### `faygolover.rpmedicine.capability`
- `MedicalCapability`, 47 — Медицинские данные игрока (MedicalData): capability и описание для RP Core.
- `MedicalData`, 123 — Медицинские данные игрока на сервере: сохраняемое состояние плюс служебные поля, которые не пишутся на диск (накопители движения за шаг, что уже отправлено клиенту).
- `MedicalNbt`, 562 — Компактное сохранение MedicalState в NBT: здоровые части и нулевые таймеры не пишутся.

### `faygolover.rpmedicine.client`
- `AimSway`, 32 — Раскачка и дрожь прицела от боли, плохой руки, оглушения (п.
- `BodyPainter`, 170 — Рисует спрайты атласа тела (BodySprites) одной пачкой: белые слои красятся цветом вершин.
- `BodySprites`, 168 — Таблица атласа textures/gui/body.png.
- `CartSound`, 72 — Колёса кресла и каталки: звук по кругу, пока едет, громче на скорости, затихает при остановке.
- `ClientEvents`, 432 — Клиентские события: клавиши, ввод лежачего, наведение, эффекты, чат клинической смерти.
- `ClientHandlers`, 185 — Обработка пакетов на клиенте.
- `ClientInteraction`, 77 — Клиентская половина ограничений рук: те же множители, что на сервере, чтобы не было рассинхрона.
- `ClientSetup`, 180 — Регистрация клиентского: клавиши, слои HUD, экраны меню, отрисовка заглушки.
- `ClientSounds`, 78 — Звуки состояния у самого игрока: стук сердца, тяжёлое дыхание, звон после контузии (п.
- `ClientState`, 110 — Что клиент знает о медицине: только присланное сервером.
- `Dizziness`, 177 — Кружение, как в MGS3: быстро крутишь персонажа — мышью в мире или модельку в инвентаре (тащить мышью, можно раскрутить броском) — кружится голова, потом тошнит.
- `ExamText`, 84 — Перевод строк осмотра в текст.
- `HoldPoses`, 79 — Как персонаж держит предметы двумя руками (assets/rpmedicine/hold.json; настраивается в галерее моделей, пишет scripts/item_models.py).
- `ItemPoses`, 84 — Клиентская часть предметов мода: 3D-модели (GeoItemRenderer) и хват (замечание 06.10: инструменты держать как положено).
- `ItemTooltips`, 96 — Подсказка медицинского предмета: под названием короткое описание (item.
- `MedicalHud`, 494 — HUD (п.
- `PostEffects`, 130 — Постэффект мода (shaders/post/medical.json): размытие и обесцвечивание с плавной сменой силы, а под опиатами — «плывущие» цвета.
- `Rhythm`, 153 — СЛР и мешок Амбу в ритм (решения, п.
- `ScreenEffects`, 184 — Экранные эффекты (п.
- `Silhouette`, 79 — Маленькое тело для HUD и пульта ГМа: контуры и цвет, без костей и органов.

### `faygolover.rpmedicine.client.geo`
- `FirstPersonGeo`, 208 — Вид от первого лица для моделей LR Tactical (как в TaCZ, замечание 06.10): модель ставится от своей кости камеры (idle_view), на местах lefthand_pos/righthand_pos — руки игрока с его скином.
- `GeoAnim`, 189 — Анимации в формате Bedrock: для каждой кости ключевые кадры поворота, сдвига и масштаба.
- `GeoItemRenderer`, 190 — Рисует предмет 3D-моделью из GeoLibrary.
- `GeoLibrary`, 109 — 3D-модели предметов: assets/rpmedicine/rpgeo/items.json связывает предмет с моделью, текстурой и анимациями.
- `GeoModel`, 205 — Модель в формате Bedrock (как у GeckoLib и TaCZ): кости с точкой вращения и кубы с UV.
- `GeoSounds`, 45 — Родные звуки предметов LR Tactical (п.

### `faygolover.rpmedicine.client.render`
- `BodyStubRenderer`, 107 — Тело офлайн-игрока и труп: модель игрока со скином владельца и бронёй, лёжа на спине, без отнятых конечностей.
- `CarryPose`, 89 — Волоком как в Carry On (замечание 24): тот, кто тащит, развёрнут телом к лежачему (головой вертеть можно) и тянет к нему обе руки.
- `DownedPose`, 357 — Живой лежачий (обморок, нокдаун, клиническая смерть, наркоз) на всех клиентах лежит на спине, как тело офлайн-игрока, а не «плывёт» лицом вниз.
- `HitboxDebugRenderer`, 98 — Отладочная отрисовка серверных 11 коробок анатомического скелета (/rpmedicine hitboxes).
- `HospitalGeoRenderer`, 55 — Блоки Health & Disease (JEDIGD, MIT) своим 3D-рендером: шкаф и ящик открываются, когда в них смотрят, стерилизатор — когда им пользуются, стол-лаборатория крутит свою анимацию.
- `IvStandRenderer`, 151 — Стойка капельницы: пакеты на крючках (модели Industrial Hellscape, перекрашены: физраствор, кровь, пустые после них) и шланг к руке пациента — провисает, как поводок (замечание 35).
- `LimbBend`, 66 — Сгиб локтя и колена из BendyLib (эмоции): через отражение, без жёсткой зависимости от мода.
- `MedCartRenderer`, 156 — Кресло и каталка — модели блоков Doomsday Decoration (models/entity), нарисованные целиком в месте сущности.
- `MissingLimbs`, 73 — Отсутствующая конечность не рисуется на модели игрока (ТЗ третьего этапа, п.
- `ProstheticLegLayer`, 768 — 3D-слой всех протезов рук и ног (тиры 1-4, сегментный рендер по уровню ампутации) на игроке и лежачем теле.
- `RawSkins`, 66 — Скин с прозрачностью как в файле.
- `SkinTube`, 43 — Кусок конечности со скином от одной высоты до другой: развёртка та же, что у ванильного кубика 12 точек высотой.
- `StethoscopeLayer`, 91 — Стетоскоп в руке (замечание 06.10): оливы в ушах, трубки сходятся под подбородком и идут к головке в руке.
- `StumpLayer`, 159 — Остаток отнятой по частям руки или ноги: укороченный кубик с тем же куском скина, что у целой конечности.
- `VomitRenderer`, 56 — Лужа рвоты: плоская картинка на земле, к концу жизни бледнеет.

### `faygolover.rpmedicine.client.screen`
- `BodyFigure`, 207 — Большое тело панели осмотра: контуры, кости, органы, раны, повязки, жгуты.
- `ClientSettingsScreen`, 113 — Настройки мода в игре (кнопка «Настройки» в списке модов): эффекты экрана и звука, громкость звуков состояния, сила эффектов, редактор HUD.
- `ClinicalDeathScreen`, 66 — Клиническая смерть (п.
- `DoseScreen`, 151 — Выбор объёма укола шприц-ручкой (замечание 06.10): как у настоящей ручки — колёсиком мыши вращаешь пятку поршня, на счётчике в окошке растут мл (шаг 0,1, с Shift — 1, не больше, чем осталось).
- `DownedScreen`, 65 — Меню лежачего (нокдаун, обморок): кнопка «Сдаться» — настоящая смерть (п.
- `DrawScreen`, 161 — Мини-игра набора из флакона (решения, п.
- `GmPanelScreen`, 301 — Панель ГМа (ТЗ второго этапа, п.
- `LabResultScreen`, 119 — Бланк анализа крови: показатель, результат, единицы, норма; вне нормы — красным со стрелкой (замечание 06.10: результаты в окне с настоящими значениями, а не в чате).
- `MedcardScreen`, 696 — Медкарта — книга по форме «Медицинская карта пациента» (решения, п.
- `MedicalContainerScreen`, 72 — Подсумок и аптечка.
- `MedicalPanelScreen`, 733 — Панель осмотра (п.
- `MedicalStorageScreen`, 68 — Хранилище госпиталя: окно как у сундука (ванильная текстура).
- `MinigameScreen`, 1097 — Мини-игры лечения (ТЗ второго этапа, п.
- `OrganChoiceScreen`, 63 — Какой орган изъять (ТЗ третьего этапа, п.
- `SearchScreen`, 38 — Обыск: инвентарь, броня и Curios лежачего сверху, свой инвентарь снизу.
- `SlotScreens`, 27 — Общая отрисовка фона меню без текстур: панель и ячейки.
- `SurgeryMinigameScreen`, 1399 — Мини-игры операции (решения, п.

### `faygolover.rpmedicine.command`
- `MedCommand`, 802 — Команды ГМа /rpmedicine …

### `faygolover.rpmedicine.config`
- `ClientConfig`, 161 — Клиентский конфиг (п.
- `ServerConfig`, 1127 — Серверный конфиг (п.

### `faygolover.rpmedicine.core`
- `Autopsy`, 206 — Осмотр мёртвого тела (макет 07.12.2026): от чего умер, давно ли, что видно при каком уровне медицины.
- `Ballistics`, 159 — Единая чистая математика баллистики и брони (docs/20_hit_design.md §4–5, docs/20_hit_design_gemini.md §3): перевод урона ствола в силу удара D, плавный износ брони, угол встречи к поверхности коробки, вероятность пробития и исходы…
- `BloodType` (enum), 75 — Группа крови по ABO и резусу (ТЗ второго этапа, п.
- `Body`, 124 — Телосложение (решения 08.10.2026): рост и вес были и раньше (объём крови, дозы), к ним добавлена доля жира.
- `BodyPart` (enum), 158 — Пятнадцать частей тела: рука — плечо, предплечье, кисть; нога — бедро, голень, стопа.
- `BodyPartState`, 306 — Состояние одной части тела (п.
- `BodyRules`, 48 — Правила тела от других модов (розетка RP Core BodyRulesProvider, RP Boss): чего с этим игроком не бывает.
- `Chance`, 34 — Шанс осложнения, растущий с тяжестью раны: (тяжесть − min) × perSeverity, не больше max.
- `Diagnostics`, 126 — Диагностика второго этапа (ТЗ, п.
- `DiseaseEngine`, 512 — Движки болезней по группам (docs/18_diseases.md).
- `Diseases`, 237 — Реестр болезней и общий вход для команды ГМа (/rpmedicine disease), docs/18_diseases.md.
- `Dressing` (enum), 32 — Что наложено на рану.
- `Drug` (record), 117 — Препарат из датапака drugs (ТЗ второго этапа, п.
- `DrugEffect` (enum), 132 — Эффекты лекарств второго этапа (ТЗ второго этапа, п.
- `DrugLevels`, 166 — Препарат в крови (решения, п.
- `Drugs`, 306 — Применение препаратов (ТЗ второго этапа, п.
- `Examination`, 745 — Что видно при осмотре (п.
- `Falls`, 45 — Числа бытовых падений: урон по ванильной формуле, ловля (docs/16_falls.md).
- `GameplayEffects`, 398 — Последствия травм в игре (п.
- `Healing`, 138 — Заживление по времени игрока в сети (п.
- `HitLocator`, 65 — Определение части тела по точке удара (п.
- `Infections`, 173 — Инфекция ран, иммунитет, сепсис, температура тела (ТЗ второго этапа, п.
- `Injuries`, 638 — Превращение урона в раны и осложнения (п.
- `InjuryProfile`, 121 — Как источник урона превращается в травмы: тип раны, множитель тяжести, шансы осложнений, как выбирать часть тела.
- `Limbs`, 438 — Некроз, ампутация и протезы (ТЗ третьего этапа, п.
- `MedicalSettings`, 1220 — Все числа медицины.
- `MedicalState`, 722 — Полное медицинское состояние человека: части тела и физиология.
- `Metabolism`, 52 — Хронические состояния от перков (ТЗ третьего этапа, п.
- `Minigames`, 198 — Мини-игры лечения вне боя (ТЗ второго этапа, п.
- `Nutrition`, 69 — Питание глазами врача.
- `NutritionConditions`, 87 — Долгие последствия питания (0.7.0): их считает RP Culinary и шлёт через розетку тела Core (BodyProvider.condition, тяжесть 0–1, 0 — прошло), а Medicine решает, что человек чувствует и что видно при осмотре (RP Stamina Sports, docs…
- `Organ` (enum), 51 — Органы как отдельные шкалы повреждения 0–100 (ТЗ третьего этапа, п.
- `Organs`, 112 — Органы (ТЗ третьего этапа, п.
- `PainEffects`, 100 — Боль как поведение (docs/19_pain.md): редкие прострелы, стон при нагрузке на больную часть тела, заглушённая обезболиванием травма, боль мешает работать.
- `PatientTraits`, 102 — Стойкость организма из перков RP Perks (п.
- `Physiology`, 1206 — Шаг пересчёта физиологии (п.
- `Scars`, 227 — Шрамы и следы травм (П11, docs/15_scars_and_wear.md).
- `Skill`, 33 — Навык «Медицина» 0–10 (п.
- `Speech` (enum), 71 — Общий механизм речи для текстового чата и голоса (п.
- `StepInput`, 78 — Что слой Minecraft сообщает физиологии за шаг пересчёта.
- `StepResult`, 49 — События шага физиологии, на которые реагирует слой Minecraft.
- `Stims`, 290 — Боевые стимуляторы (docs/14_combat_stims.md, запрос 26.11).
- `Substance` (enum), 45 — Вещества с толерантностью, зависимостью и ломкой (ТЗ третьего этапа, п.
- `Substances`, 241 — Толерантность, зависимость, ломка и опьянение (ТЗ третьего этапа, п.
- `Surgery`, 359 — Пошаговая хирургия (ТЗ третьего этапа, п.
- `TreatmentAction` (enum), 118 — Действия лечения (п.
- `Treatments`, 840 — Лечение: проверка «лечение нужно» (предмет не тратится, игрок видит причину), выбор части тела при быстром применении и сам эффект с учётом ошибки медика (п.
- `Wound`, 170 — Рана на части тела.
- `WoundType` (enum), 50 — Типы ран (п.

### `faygolover.rpmedicine.data`
- `AmmoRules`, 85 — Датапак data/ /rpmedicine/ammo/*.json: исключения и явные параметры патронов TaCZ (класс пробития P, множитель силы по плоти, флаг пневматики).
- `ArmorRules`, 244 — Датапак data/ /rpmedicine/armor/*.json: единая таблица параметров и защищаемых зон брони (плюс совместимость со списком ballistic_armor из серверного конфига).
- `DamageRules`, 204 — Датапак data/ /rpmedicine/damage_sources/*.json: тип урона → тип раны, множитель тяжести, шансы осложнений, как выбирать часть тела (п.
- `DrugRules`, 186 — Датапак rpmedicine/drugs (ТЗ второго этапа, п.
- `ItemRules`, 146 — Датапаки rpmedicine/items (свойства наших предметов: время, действие, минимальный уровень) и rpmedicine/item_aliases (чужой предмет → наш предмет).
- `MobRules`, 58 — Датапак rpmedicine/mobs: каким мобам включены упрощённые травмы (п.
- `SubstanceRules`, 85 — Датапак rpmedicine/substances (ТЗ третьего этапа, п.
- `UseTimes`, 55 — Минимальное время применения предмета, секунды — длина анимации его 3D-модели: действие не может кончиться раньше, чем отыграет анимация.

### `faygolover.rpmedicine.entity`
- `BodyStubEntity`, 402 — Заглушка: тело игрока, который вышел из игры лежачим (п.
- `CorpseEntity`, 220 — Труп игрока: то же тело, что заглушка вышедшего (состояние, вещи, скин, волок, койка, каталка), но без физиологии и без связи с владельцем, который уже возродился.
- `MedCartEntity`, 733 — Инвалидное кресло и каталка (27.10.2026).
- `VomitEntity`, 76 — Лужа рвоты на земле: лежит пару минут и исчезает.

### `faygolover.rpmedicine.gametest`
- `CartGameTests`, 353 — Кресло, каталка, хирургическая лампа (27.10.2026).
- `CorpseGameTests`, 398 — Трупы: тело после смерти с ранами и вещами, убитая заглушка, запрет лечения, уборка ведущим, чужие трупы.
- `GunStand`, 180 — Выстрелы из настоящих ружей TaCZ патронами Zero Contact.
- `HitGameTests`, 134 — Попадания и броня: износ по зонам, одежда, бегущая цель, а с настоящими TaCZ и Zero Contact — патроны, хедшот, граната.
- `HospitalGameTests`, 900 — Сценарии второго этапа «Госпиталь» (п.
- `InventoryGameTests`, 151 — Тело → инвентарь (источник поправок для RP Inventory, CoreInventory): что закрывается и замораживается.
- `MedicalEdgeTests`, 278 — Края состояния тела: каждое поле в сохранении, смерть, возврат из Края, перезаход.
- `MedicalGameTests`, 483 — Серверные сценарии из п.
- `NbtCoverage`, 173 — Проверка «каждое поле состояния попадает в сохранение и читается обратно» без ручного списка полей.
- `OperatingGameTests`, 266 — Сценарии третьего этапа «Операционная» (п.
- `SocketGameTests`, 197 — Розетки RP Core 0.17 со стороны Medicine (запросы 4 и 7 от 26.11): правила тела и живучесть от других модов, подмена смерти, снимок медсостояния, пятна без поставщика, правило пневматики.
- `SubstanceGameTests`, 138 — Вещества по слоям персонажа (06.11): разовая установка перком, RP-время, фазы ломки, след.

### `faygolover.rpmedicine.hospital`
- `BedPose`, 50 — Поза на койке: игрок лежит на спине (поза сна), но с обычным хитбоксом лежачего — иначе у позы сна хитбокс 0,2 блока и медик не попадёт по пациенту.
- `HospitalBlocks`, 128 — Датапак rpmedicine/hospital_blocks: какие чужие блоки выполняют функции госпиталя.
- `HospitalFunction` (enum), 55 — Функции госпиталя, которые мод даёт чужим блокам через датапак rpmedicine/hospital_blocks (ТЗ второго этапа, п.
- `HospitalGeoBlock`, 216 — Блоки госпиталя из Health & Disease (JEDIGD, MIT), забранные к себе (решения, п.
- `HospitalService`, 439 — Госпиталь (ТЗ второго этапа, п.
- `HospitalStorageBlockEntity`, 253 — Блок госпиталя с 3D-моделью Health & Disease (JEDIGD, MIT): шкаф, ящик, стерилизатор, стол-лаборатория, термостат.
- `IvStandBlock`, 128 — Стойка капельницы (замечание 35): до трёх пакетов на крючках, шланг к катетеру пациента.
- `IvStandBlockEntity`, 444 — Стойка капельницы: пакеты на крючках и шланг к пациенту.
- `IvStandService`, 151 — Стойка капельницы: повесить и снять пакет, взять шланг, подключить к катетеру пациента (замечание 35).
- `SimpleFacingBlock`, 40 — Простой блок мебели с поворотом (кислородный баллон).
- `SurgicalLampBlock`, 80 — Хирургическая лампа (27.10.2026): висит под потолком, ПКМ — включить или выключить, включённая светит на 15.
- `TwoPartBlock`, 111 — Двухблочная мебель госпиталя (модели Industrial Hellscape, YellowUboat, MIT): койка и операционный стол лежат вдоль (FACING — куда изголовье; HEAD — изголовье), монитор стоит в высоту (HEAD — верх).

### `faygolover.rpmedicine.integration`
- `CarryOnCompat`, 40 — Carry On: несёт ли игрок блок или существо.
- `CoreBody`, 545 — RP Medicine — мод тела для RP Core.
- `CoreCompat`, 116 — Навыки и черты через RP Core (обязательная зависимость).
- `CoreInventory`, 59 — Тело → инвентарь (RP Inventory через Core), таблица §6 плана RP Inventory: нет руки, которая держит вторую руку (и нет крюка) — вторая рука снята; нет обеих — ещё и хотбар 1 и слоты Curios рук (inventory.curios_arms в конфиге: пов…
- `CoreNutrition`, 97 — Питание из мода питания (RP Culinary) через RP Core.
- `CuffedCompat`, 42 — Cuffed (наручники, верёвки): связан ли игрок.
- `CuriosClient`, 148 — Хирургические перчатки на руках (замечание 09.10, И37; модель — Ф31): слот Curios «руки».
- `CuriosCompat`, 80 — Curios: слоты для обыска и перенос в заглушку.
- `EmoteCompat`, 58 — Emotecraft (Ж6, 02.11): кого тащат волоком, кто в кресле, на каталке, на койке или столе — без эмоций.
- `Integrations`, 128 — Мягкие интеграции (п.
- `IvNutrition`, 73 — Внутривенное питание (замечания 37 и 41 живого теста).
- `StaminaCompat`, 61 — Выносливость через розетку RP Core (StaminaProvider; ведёт её RP Stamina).

### `faygolover.rpmedicine.integration.lso`
- `LsoCompat`, 56 — Legendary Survival Overhaul (необязательный): жажда и температура берутся из него, а лихорадка поднимает его температуру (ТЗ второго этапа, п.

### `faygolover.rpmedicine.integration.tacz`
- `GunHits`, 277 — Пули TaCZ в единой системе баллистики и 11-боксового скелета (docs/20_hit_design.md, docs/20_hit_design_gemini.md).
- `TaczHitBridge`, 63 — Мост между проверкой попадания пули TaCZ (EntityUtil.getHitResult) и 11-боксовым скелетом RP Core.

### `faygolover.rpmedicine.integration.voice`
- `MedicalVoicePlugin`, 47 — Плагин Simple Voice Chat (п.
- `VoiceState`, 65 — Состояние речи игроков для голосового чата (п.

### `faygolover.rpmedicine.integration.zc`
- `ZcArmorTooltip`, 45 — Подсказка брони из единого реестра ArmorRules (и ballistic_armor): уровень защиты, снижение запреградного урона и пробития, а также остаток баллистической прочности по наиболее изношенной зоне.
- `ZcBallistic`, 23 — Обёртка совместимости над единым реестром ArmorRules (ранее считала чужую броню через Zero Contact).
- `ZcCompat`, 169 — Интеграция с Zero Contact build-79+ (код GPL не копируем — только публичные события и интерфейсы).

### `faygolover.rpmedicine.item`
- `BloodBagItem`, 150 — Пакет крови (ТЗ второго этапа, п.
- `BloodSampleItem`, 55 — Пробирка крови пациента для лабораторного стола.
- `BloodTypeTestItem`, 148 — Экспресс-тест группы крови (Ж15, решение Алекса 03.11): тест в одной руке, пробирка крови или пакет крови (запрос 03.12: пакет после теста подписан группой) в другой, ПКМ — около 20 секунд, и тест «(использован)» с группой крови в…
- `BodyBagItem`, 156 — Мешок для трупов: ПКМ по пустому трупу (BaggableBody — rpmedicine:corpse или rpboss:corpse) упаковывает его в мешок как предмет; ПКМ по блоку выкладывает тело обратно на землю и возвращает пустой мешок.
- `ChlorhexidineItem`, 63 — Растворы хлоргексидина (замечание 09.10, И9), кроме 0,05 % для ран — он остаётся антисептиком лечения: 0,2 % — промыть руки, 0,5 % — обеззаразить кожу перед уколом или операцией (себе — ПКМ, другому — ПКМ по нему), концентрат 20 %…
- `CyanideCapsuleItem`, 66 — Капсула с цианидом (замечание 9): зажать ПКМ — раскусить.
- `DeviceScreen`, 52 — Экран прибора (замечания 12.10, Г7 и Т2): в покое «-.-», после замера 30 с — результат.
- `Dosing`, 68 — Объём шприц-ручек и флаконов и сколько мл в стандартной дозе на 70 кг (решение 26.11).
- `FilledSyringeItem`, 78 — Шприц, набранный из флакона (решения, п.
- `GeoBlockItem`, 20 — Предмет блока с 3D-моделью (Health & Disease): в руке и в инвентаре — GeoItemRenderer.
- `GmScannerItem`, 48 — ГМ-сканер: показывает всё цифрами, без проверок (п.
- `LabReportItem`, 90 — Бланк анализа крови (замечание 06.10): выдаётся после анализа, ПКМ — перечитать.
- `MedCartItem`, 41 — Кресло или каталка в руке: ПКМ по полу — поставить (лицом туда, куда смотришь).
- `MedcardItem`, 90 — Медкарта (ТЗ второго этапа, п.
- `MedicalContainerItem`, 117 — Подсумок и аптечка: контейнер только для медицинских предметов (п.
- `MedicalItem`, 77 — Медицинский предмет.
- `OrganItem`, 91 — Орган в контейнере (ТЗ третьего этапа, п.
- `Perishable`, 118 — Портящееся содержимое предмета (орган, конечность; ТЗ третьего этапа, п.
- `ProstheticItem`, 108 — Протез (ТЗ третьего этапа, п.
- `SeveredLimbItem`, 86 — Отнятая конечность (ТЗ третьего этапа, п.
- `SurgicalInstrumentItem`, 46 — Хирургический инструмент (пинцет): новый стерилен, после работы в ране — нет, пока его не обработают в стерилизаторе (функция sterilizer датапака).
- `SurgicalMaskItem`, 28 — Хирургическая маска: надевается в слот головы (ПКМ), снижает заражение при операции.
- `Wear`, 69 — Износ одноразовой защиты хирурга (замечание 09.10, И38): перчатки грязнеют при смене пациента или после многих шагов операции, маска отсыревает после часа на лице.

### `faygolover.rpmedicine.medcard`
- `Medcard`, 158 — Медкарта персонажа (ТЗ второго этапа, п.
- `MedcardService`, 315 — Медкарта (ТЗ второго этапа, п.
- `MedcardStore`, 171 — Файлы медкарт: world/rpmedicine/cards/ .json.

### `faygolover.rpmedicine.menu`
- `MedicalContainerMenu`, 164 — Меню подсумка или аптечки.
- `MedicalStorageMenu`, 132 — Хранилище госпиталя (решения, п.
- `SearchMenu`, 162 — Обыск лежачего (п.

### `faygolover.rpmedicine.mixin`
- `RpMedicineMixinPlugin`, 30 — Вставки в чужие моды применяются, только если целевой мод установлен в сборке.

### `faygolover.rpmedicine.mixin.tacz`
- `EntityUtilMixin`, 32 — Врезка анатомического 11-боксового скелета в проверку попадания пули TaCZ (docs/20_hit_design.md §12).

### `faygolover.rpmedicine.network`
- `CarryPacket` (record), 33 — Сервер → клиенты рядом: кто кого тащит волоком (замечание 24) — медик развёрнут к телу и тянет к нему руки, тело лежит головой к медику.
- `ClientPrefsPacket` (record), 37 — Клиент → сервер: личные настройки игрока, которые нужны серверу.
- `DosePacket`, 73 — Выбор дозы шприцем (решения, п.
- `DownedActionPacket` (record), 38 — Клиент → сервер: кнопки лежачего и добивание.
- `DrawPacket`, 59 — Набор шприцем из флакона (решения, п.
- `EntityDownedPacket` (record), 45 — Сервер → клиенты рядом: игрок лежит или встал, лежит ли на койке и серверный угол разворота лежащего тела.
- `ExamResultPacket` (record), 142 — Сервер → клиент: результат осмотра для панели.
- `GmActionPacket` (record), 30 — ГМ → сервер: действие панели ГМа.
- `GmEditPacket` (record), 37 — ГМ → сервер: правка тела с силуэта панели ГМа — нанести рану (arg — тип, value — тяжесть), вылечить часть, ввести препарат (arg — id препарата, value — доза).
- `GmPanelPacket` (record), 51 — Сервер → ГМ: список игроков онлайн и тел для панели ГМа (только операторам).
- `GmReportPacket` (record), 41 — Сервер → ГМ: полный осмотр цифрами или история для панели ГМа.
- `HitboxDebugPacket` (record), 58 — Сервер → ведущий (при включённом /rpmedicine hitboxes): точные серверные коробки 11-боксового скелета ближайших пациентов для визуальной сверки поз на экране.
- `HospitalBlocksPacket` (record), 54 — Сервер → клиент: какие блоки выполняют функции госпиталя (датапак сервера).
- `HoverInfoPacket` (record), 29 — Сервер → клиент: краткая сводка по игроку под прицелом (п.
- `HoverRequestPacket` (record), 26 — Клиент → сервер: на кого смотрит игрок с медпредметом в руке (−1 — ни на кого).
- `ItemInfoPacket` (record), 108 — Сервер → клиент: свойства медицинских предметов из датапака сервера (время, уровень, препарат) — для подробной подсказки по Shift.
- `LabResultPacket` (record), 60 — Сервер → клиент: бланк анализа крови (замечание 06.10: результаты в окне, а не в чате).
- `LimbsVisualPacket` (record), 37 — Сервер → клиенты: каких конечностей у игрока не видно (ТЗ третьего этапа, п.
- `MedcardActionPacket` (record), 54 — Клиент → сервер: правка медкарты.
- `MedcardDataPacket` (record), 59 — Сервер → клиент: медкарта целиком (открыть экран или обновить открытый).
- `MinigameResultPacket` (record), 27 — Клиент → сервер: результат мини-игры: качество 0–1 или отрицательное — отказ (прогресс-бар).
- `MinigameStartPacket` (record), 51 — Сервер → клиент: задание мини-игры (ТЗ второго этапа, п.
- `MonitorPacket` (record), 77 — Сервер → клиент: что показывает монитор (п.
- `MonitorRequestPacket` (record), 27 — Клиент → сервер: игрок смотрит на монитор показателей (запрос повторяется, пока смотрит).
- `Network`, 88 — Сетевой канал мода.
- `OrganChoicePacket`, 65 — Какой орган изъять (ТЗ третьего этапа, п.
- `PanelActionPacket` (record), 53 — Клиент → сервер: действие с панели.
- `ProgressPacket` (record), 53 — Сервер → клиент: прогресс-бар действия.
- `RequestExamPacket` (record), 32 — Клиент → сервер: открыть или закрыть панель осмотра.
- `RhythmPacket` (record), 30 — Клиент → сервер: такт удерживаемого действия (решения, п.
- `RpClockPacket` (record), 27 — Сервер → клиент: часы времени RP для сроков годности (faygolover.rpmedicine.server.RpClock).
- `SelfStatePacket` (record), 26 — Сервер → клиент: собственное состояние игрока (ощущения, HUD, эффекты).
- `SelfView`, 231 — Что игрок знает о себе: ощущения, значки HUD, сила экранных эффектов.
- `SpinPacket` (record), 31 — Клиент → сервер: игрок раскрутил персонажа до порога (как в MGS3).

### `faygolover.rpmedicine.registry`
- `ModBlocks`, 72 — Свои блоки.
- `ModEntities`, 63 — Сущности: тело офлайн-игрока (заглушка, п.
- `ModItems`, 397 — Предметы первого этапа (п.
- `ModMenus`, 27 — Меню: подсумок и обыск.
- `ModRegistries`, 20 — Регистрация всего, что мод добавляет в реестры: предметы, сущности, звуки, меню.
- `ModSounds`, 73 — Звуки: из BodyControl (VKM), Tactical Medicine, Health & Disease, остальное — ванильные заглушки (sounds.json).

### `faygolover.rpmedicine.server`
- `ActionManager`, 160 — Действия с прогресс-баром (лечение, обыск, добивание).
- `AllergyTrigger`, 45 — Анафилаксия от препарата, на который у пациента указана аллергия в медкарте (docs/18_diseases.md, группа F).
- `ArmorProtection`, 148 — Единый резолвер защиты брони на части тела (docs/20_hit_design.md §5, §9): объединяет предметы и бронеплиты Zero Contact, датапак ArmorRules (Marbled's Arsenal и др.) и прочую/ванильную броню с расчётом класса из очков защиты.
- `BloodService`, 88 — Кровь (ТЗ второго этапа, п.
- `BloodStains`, 52 — Капли крови на полу через розетку Core «оставить пятно» (RP Pollution, RP Pollution/docs/02_links.md).
- `BodyRulesService`, 54 — Розетки RP Core 0.17 со стороны тела (запрос 4, RP Boss): правила тела других модов — маска MedicalState#forbidden для ядра, их живучесть — в воронке урона; событие RpDeathEvent перед клинической смертью и смертью — отменили, знач…
- `ButcherService`, 290 — Подвес трупа игрока на крюк Butchery (butchery:hook) и грубая поэтапная разделка ножом и тесаком.
- `CarryService`, 268 — Переноска лежачего — волоком по земле (решения, п.
- `CharacterWipeService`, 32 — Вайп персонажа по слову ГМа: тело как у нового игрока, новая группа крови, старая медкарта уходит в архив.
- `ChatHandler`, 80 — Чат лежачего (п.
- `CorpseService`, 338 — Трупы: тело остаётся на месте смерти игрока с его ранами и вещами (CorpseEntity), и осмотр чужих трупов (ExaminableBody, RP Boss).
- `DamageHandler`, 319 — Перехват урона (п.
- `DownedService`, 286 — Лежачий, клиническая смерть, смерть (п.
- `EffectsApplier`, 151 — Применяет последствия травм к игроку (п.
- `ExamService`, 346 — Осмотр (п.
- `FallService`, 260 — Бытовые падения (docs/16_falls.md), всё на сервере.
- `Feedback`, 60 — Что игрок чувствует сразу при ранении: хруст кости, удар в голову.
- `FinishService`, 107 — Добивание лежачего (п.
- `GasMasks`, 41 — Противогаз на пациенте (docs/11_anomalies.md): список предметов из конфига, слот головы и слоты Curios.
- `GmPanelService`, 192 — Панель ГМа (ТЗ второго этапа, п.
- `GuideBook`, 80 — Справочник медика — книга Patchouli (необязательна: без Patchouli книги нет).
- `HitResolver`, 344 — Точка удара → часть тела и геометрия коробки (п.
- `HitboxDebugService`, 78 — Рассылка серверных 11 коробок скелета ведущим, включившим /rpmedicine hitboxes.
- `InteractionHandler`, 421 — Взаимодействия: лечение предметом по себе и другому (быстрый способ, п.
- `LabService`, 236 — Пробирка крови и лабораторный стол (ТЗ второго этапа, п.
- `LimbDrops`, 33 — Отнятая конечность падает предметом рядом с телом (ТЗ третьего этапа, п.
- `MedcardHooks`, 166 — События, после которых мод предлагает запись в медкарту (ТЗ второго этапа, п.
- `Medical`, 112 — Единая точка доступа к медицинскому состоянию игрока или заглушки на сервере.
- `MedicalReports`, 313 — Состояние цифрами — для ГМа: команда inspect и ГМ-сканер.
- `MedicineXp`, 47 — Опыт «Медицины» за лечение (рост навыков ведёт RP Perks через RP Core; без него — ничего).
- `MinigameService`, 145 — Мини-игры (ТЗ второго этапа, п.
- `MobInjuries`, 71 — Упрощённые травмы мобов из списка датапака (п.
- `NeckTourniquet`, 28 — Жгут на шею (замечание 35, решения брата 13.10.2026).
- `OldCorpses`, 95 — Тела мода Corpse после его удаления из сборки: сущность corpse:corpse читается как наш труп и переводится при загрузке своего чанка.
- `PainService`, 85 — Боль как поведение на сервере (docs/19_pain.md): прострел сбивает действие (лук, еда, питьё, щит, лечение), обрывает бег, дёргает камеру и даёт вскрик; стон — когда игрок нагружает больную часть тела: ноги (шаг физиологии, событие…
- `PanelActions`, 286 — Действия с панели осмотра (п.
- `PatientTicker`, 195 — Пересчёт физиологии раз в stepTicks тиков.
- `Profiler`, 51 — Замер нагрузки мода для /rpmedicine profile: время шагов физиологии за последние 20 секунд.
- `RpClock`, 100 — Часы времени RP (/rptime RP Core) для сроков годности: органы, конечности, пакеты крови, пробирки.
- `RpTimeService`, 147 — Время RP (/rptime RP Core, итоговый дизайн §6.2) — вместо прежних /rpmedicine time add и food add.
- `SearchService`, 126 — Обыск лежачего (п.
- `SelfSync`, 131 — Собирает, что игрок знает о себе (SelfView), и отправляет только при изменении.
- `StimService`, 45 — Боевые стимуляторы в мире (запрос 26.11): голод и жажда через розетку питания Core (без RP Culinary — ванильный голод и вода LSO), галлюцинации через розетку психики (RP Psyche; без неё — голова кружится).
- `StubRegistry`, 126 — Где лежат заглушки офлайн-игроков.
- `StubService`, 216 — Заглушка — тело офлайн-игрока (п.
- `SubstanceService`, 109 — Дозы веществ от чужих модов (ТЗ третьего этапа, п.
- `SurgeryService`, 121 — Обстановка операции (ТЗ третьего этапа, п.
- `SurvivalService`, 123 — Голод, жажда, температура среды.
- `TraitService`, 116 — Особенности RP Perks 2.0, которым нужен мир (0.7.0): «Гемофоб» — видит кровь (своё кровотечение или кровоточащего рядом) — паника: руки трясутся, сердце колотится, лечит медленнее, мини-игры труднее; «Ампутант» — старт без конечно…
- `TreatmentService`, 1039 — Лечение (п.
- `VanillaEffects`, 252 — Ванильные эффекты по решениям п.
- `VialService`, 108 — Набор шприцем из флакона (решения, п.

### `faygolover.rpmedicine.stats`
- `History`, 138 — История состояния пациента за последние 30 минут (ТЗ второго этапа, п.
- `StatsLog`, 99 — Журнал ГМа (ТЗ второго этапа, п.
- `StatsService`, 136 — Статистика ГМа (ТЗ второго этапа, п.

Классов без описания: 0 из 297.

## 3. Подписки на события

| Событие | Кто слушает |
|---|---|
| `AddReloadListenerEvent` | `ModSetup.onReloadListeners` |
| `AttackEntityEvent` | `InteractionHandler.onAttack`, `PainService.onAttack` |
| `BlockEvent.BreakEvent` | `PainService.onBreak` |
| `ClientChatReceivedEvent` | `ClientEvents.onChatReceived` |
| `ClientPlayerNetworkEvent.LoggingIn` | `ClientEvents.onLogin` |
| `ClientPlayerNetworkEvent.LoggingOut` | `ClientEvents.onLogout` |
| `CommandEvent` | `ChatHandler.onCommand` |
| `EntityAttributeCreationEvent` | `ModEntities.onAttributes` |
| `EntityEvent.Size` | `BedPose.onSize`, `DownedPose.onSize` |
| `EntityHurtByGunEvent.Pre` | `GunHits.onPreAfterZc`, `GunHits.onPreBeforeZc` |
| `EntityItemPickupEvent` | `InteractionHandler.onPickup` |
| `EntityMountEvent` | `CarryService.onMount`, `MedCartEntity.onMount` |
| `EntityRenderersEvent.AddLayers` | `ClientSetup.onLayers` |
| `EntityRenderersEvent.RegisterRenderers` | `ClientSetup.onRenderers` |
| `Event` | `StepResult.add` |
| `FMLClientSetupEvent` | `ClientSetup.onClientSetup` |
| `FMLCommonSetupEvent` | `RpMedicine.commonSetup` |
| `FoodEatenEvent` | `CoreNutrition.onEaten` |
| `GunShootEvent` | `GunHits.onShoot` |
| `InputEvent.InteractionKeyMappingTriggered` | `ClientEvents.onClickInput` |
| `InputEvent.Key` | `Rhythm.onKey` |
| `ItemTooltipEvent` | `ItemTooltips.onTooltip`, `ZcArmorTooltip.add` |
| `ItemTossEvent` | `InteractionHandler.onToss` |
| `LivingAttackEvent` | `DamageHandler.onAttack` |
| `LivingDeathEvent` | `CorpseService.onDeath`, `DamageHandler.onDeath`, `ModSetup.onDeathCleanup` |
| `LivingDropsEvent` | `CorpseService.onDrops` |
| `LivingEntityUseItemEvent.Finish` | `VanillaEffects.onUseFinish` |
| `LivingEntityUseItemEvent.Start` | `ClientInteraction.onUseStart`, `InteractionHandler.onUseStart`, `PainService.onUseStart` |
| `LivingEntityUseItemEvent.Tick` | `InteractionHandler.onUseTick` |
| `LivingEvent.LivingJumpEvent` | `FallService.onJump`, `InteractionHandler.onJump` |
| `LivingEvent.LivingTickEvent` | `ModSetup.onLivingTick` |
| `LivingFallEvent` | `FallService.onFall` |
| `LivingHealEvent` | `DamageHandler.onHeal` |
| `LivingHurtEvent` | `DamageHandler.onHurt` |
| `MicrophonePacketEvent` | `MedicalVoicePlugin.onMicrophone` |
| `MissingMappingsEvent` | `OldCorpses.onMissing` |
| `MobEffectEvent.Added` | `SubstanceService.onEffectAdded` |
| `ModConfigEvent.Loading` | `RpMedicine.onConfig` |
| `ModConfigEvent.Reloading` | `RpMedicine.onConfigReload` |
| `ModelEvent.RegisterAdditional` | `ClientSetup.onModels` |
| `MovementInputUpdateEvent` | `ClientEvents.onInput`, `Rhythm.onInput` |
| `OnDatapackSyncEvent` | `ModSetup.onDatapackSync` |
| `PlaySoundEvent` | `ClientEvents.onSound` |
| `PlayerContainerEvent.Close` | `BloodService.onContainerClose` |
| `PlayerEvent.BreakSpeed` | `ClientInteraction.onBreakSpeed`, `InteractionHandler.onBreakSpeed` |
| `PlayerEvent.PlayerLoggedInEvent` | `ModSetup.onLogin` |
| `PlayerEvent.PlayerLoggedOutEvent` | `ModSetup.onLogout` |
| `PlayerEvent.StartTracking` | `ModSetup.onStartTracking` |
| `PlayerInteractEvent.EntityInteract` | `InteractionHandler.cancel`, `InteractionHandler.onEntityInteract` |
| `PlayerInteractEvent.EntityInteractSpecific` | `InteractionHandler.onEntityInteractSpecific` |
| `PlayerInteractEvent.LeftClickBlock` | `InteractionHandler.onLeftClickBlock` |
| `PlayerInteractEvent.RightClickBlock` | `InteractionHandler.onRightClickBlock` |
| `PlayerInteractEvent.RightClickItem` | `InteractionHandler.onRightClickItem`, `SubstanceService.onRightClick` |
| `RegisterClientReloadListenersEvent` | `ClientSetup.onReloadListeners` |
| `RegisterCommandsEvent` | `ModSetup.onCommands` |
| `RegisterGuiOverlaysEvent` | `ClientSetup.onOverlays` |
| `RegisterKeyMappingsEvent` | `ClientSetup.onKeys` |
| `RenderArmEvent` | `CuriosClient.onRenderArm` |
| `RenderGuiOverlayEvent.Pre` | `ClientEvents.onOverlay` |
| `RenderHandEvent` | `ClientEvents.onRenderHand`, `FirstPersonGeo.onRenderHand` |
| `RenderLevelStageEvent` | `HitboxDebugRenderer.onRenderStage` |
| `RenderLivingEvent.Post` | `Dizziness.onRenderLivingPost` |
| `RenderLivingEvent.Pre` | `Dizziness.onRenderLivingPre` |
| `RenderNameTagEvent` | `DownedPose.onNameTag` |
| `RenderPlayerEvent.Post` | `CarryPose.onRenderPost`, `ClientEvents.onRenderPlayerPost`, `DownedPose.onRenderPost`, `MissingLimbs.onRenderPost` |
| `RenderPlayerEvent.Pre` | `CarryPose.onRenderPre`, `ClientEvents.onRenderPlayerPre`, `DownedPose.onRenderPre`, `MissingLimbs.onRenderPre` |
| `ResolveHitBodyPartEvent.Pre` | `ZcCompat.onResolveBodyPart` |
| `RpCharacterWipeEvent` | `CharacterWipeService.onWipe` |
| `RpConsumeEvent` | `SubstanceService.onConsume` |
| `RpPostureWakeEvent` | `RpTimeService.onPostureWake` |
| `RpSleepCountEvent` | `RpTimeService.onSleepCount` |
| `RpTimeSkipEvent` | `RpTimeService.onSkip` |
| `RpTimeSkipOfflineEvent` | `RpTimeService.onSkipOffline` |
| `ScreenEvent.MouseButtonPressed.Pre` | `Dizziness.onMousePressed` |
| `ScreenEvent.MouseButtonReleased.Pre` | `Dizziness.onMouseReleased` |
| `ScreenEvent.MouseDragged.Pre` | `Dizziness.onMouseDragged` |
| `ScreenEvent.Opening` | `ClientEvents.onScreenOpen` |
| `ScreenEvent.Render.Post` | `Dizziness.onScreenRenderPost` |
| `ScreenEvent.Render.Pre` | `Dizziness.onScreenRenderPre` |
| `ServerChatEvent` | `ChatHandler.onChat` |
| `ServerStartedEvent` | `ModSetup.onServerStarted` |
| `ServerStoppedEvent` | `ModSetup.onServerStopped` |
| `SoundPacketEvent` | `MedicalVoicePlugin.onSound` |
| `TickEvent.ClientTickEvent` | `ClientEvents.onClientTick` |
| `TickEvent.PlayerTickEvent` | `ModSetup.onPlayerTick` |
| `TickEvent.RenderTickEvent` | `ClientEvents.onRenderTick` |
| `TickEvent.ServerTickEvent` | `ModSetup.onServerTick` |
| `ViewportEvent.ComputeCameraAngles` | `ClientEvents.onCamera` |

## 4. Сеть

Канал: `faygolover/rpmedicine/network/Network.java`, имя `main`, версия протокола `26`.
- пакеты регистрируются через свой помощник, см. файл

Классы с обработчиками пакетов (33): `CarryPacket`, `ClientPrefsPacket`, `DosePacket`, `DownedActionPacket`, `DrawPacket`, `EntityDownedPacket`, `ExamResultPacket`, `GmActionPacket`, `GmEditPacket`, `GmPanelPacket`, `GmReportPacket`, `HitboxDebugPacket`, `HospitalBlocksPacket`, `HoverInfoPacket`, `HoverRequestPacket`, `ItemInfoPacket`, `LabResultPacket`, `LimbsVisualPacket`, `MedcardActionPacket`, `MedcardDataPacket`, `MinigameResultPacket`, `MinigameStartPacket`, `MonitorPacket`, `MonitorRequestPacket`, `Network`, `OrganChoicePacket`, `PanelActionPacket`, `ProgressPacket`, `RequestExamPacket`, `RhythmPacket`, `RpClockPacket`, `SelfStatePacket`, `SpinPacket`.

## 5. Команды

- `faygolover/rpmedicine/command/MedCommand.java`: `rpmedicine` `on` `off` `profile` `amputee` `remove` `full` `clear` `reduce` `set` `list` `sex` `male` `female` `history` `tolerance` `organ`

## 6. Данные

- capability: `MedicalCapability`, ключ `rpmedicine:medical`
- свои файлы на диске: `MedcardStore`
- getPersistentData: `GuideBook` ×2
- getPersistentData: `MobInjuries` ×5, теги: `rpmedicine_mob`
- SavedData: `RpClock`, файл "rpmedicine_rptime"
- SavedData: `StubRegistry`, файл "rpmedicine_stubs"
- свои файлы на диске: `History`
- свои файлы на диске: `StatsLog`

## 7. Конфиги

- server: `ServerConfig`, вызовов define 49, привязок по имени поля 733
- client: `ClientConfig`, вызовов define 25

## 8. Что берёт из RP Core и что ему даёт

Методы `RpCoreAPI` (сколько вызовов): `BODY_REFERENCE` 1, `Posture` 2, `SpeechChannel` 2, `asleep` 2, `body` 1, `bodyForbids` 1, `bodyState` 1, `bodyToughness` 1, `dayLengthSeconds` 4, `debugCommands` 1, `energyBalance` 1, `grantAdvancement` 1, `grantXp` 1, `hasTrait` 5, `inventoryChanged` 1, `isSkillManaged` 1, `nutrition` 1, `posture` 1, `practice` 1, `profile` 4, `registerBody` 1, `registerCommand` 16, `registerInventoryModifier` 1, `registerModule` 1, `registerSpeechFilter` 1, `reportCompat` 8, `rpPerReal` 5, `sanityHit` 1, `setSkill` 1, `skill` 3, `sleepStage` 1, `slotOpen` 1, `slotUsable` 1, `stain` 3, `stainsAvailable` 2, `stamina` 7, `staminaAttribute` 1, `stanchBleeding` 1, `stress` 2, `timeRunning` 4.

Реализует розетки: BodyProvider ← `CoreBody`; InventoryModifier ← `CoreInventory`.

События Core: `FoodEatenEvent`, `PatientExaminedEvent`, `RpCharacterWipeEvent`, `RpConsumeEvent`, `RpDeathEvent`, `RpHarmEvent`, `RpMoodEvent`, `RpPostureWakeEvent`, `RpSleepCountEvent`, `RpTimeSkipEvent`, `RpTimeSkipOfflineEvent`.

## 9. Связи с другими модами

Проверки `isLoaded`: `carryon` (Integrations); `corpse` (Integrations); `cuffed` (Integrations); `curios` (Integrations); `emotecraft` (EmoteCompat); `legendarysurvivaloverhaul` (Integrations); `patchouli` (GuideBook); `rpstamina` (Integrations); `tacz` (Integrations); `voicechat` (Integrations); `zerocontact` (Integrations).

Отражение (`Class.forName`):
- `LimbBend` → `io.github.kosmx.bendylib.ModelPartAccessor`
- `LimbBend` → `io.github.kosmx.bendylib.MutableCuboid`
- `LimbBend` → `io.github.kosmx.bendylib.impl.BendableCuboid`
- `CarryOnCompat` → `tschipp.carryon.common.carry.CarryOnDataManager`
- `CarryOnCompat` → `tschipp.carryon.common.carry.CarryOnData`
- `CuffedCompat` → `com.lazrproductions.cuffed.cap.base.IRestrainableCapability`
- `CuffedCompat` → `com.lazrproductions.cuffed.api.CuffedAPI$Capabilities`
- `EmoteCompat` → `io.github.kosmx.emotes.api.events.server.ServerEmoteAPI`
- `EmoteCompat` → `dev.kosmx.playerAnim.core.data.KeyframeAnimation`
- `EmoteCompat` → `dev.kosmx.playerAnim.core.util.Pair`

Пакеты других модов семейства в коде: `rpcore` — 57 файлов.

Миксины (1):
- `tacz.EntityUtilMixin` (mixins) → EntityUtil.class, remap = false

## 10. Зарегистрированные id

- `faygolover/rpmedicine/registry/ModBlocks.java` (8): `iv_stand` `hospital_bed` `operating_table` `vitals_monitor` `oxygen_tank` `thermostat` `surgical_lamp` `hospital_storage`
- `faygolover/rpmedicine/registry/ModEntities.java` (3): `body_stub` `corpse` `vomit`
- `faygolover/rpmedicine/registry/ModItems.java` (1): `main`
- `faygolover/rpmedicine/registry/ModMenus.java` (3): `medical_container` `search` `medical_storage`
