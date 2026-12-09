# RP Medicine — карта

Версия на момент написания: 0.19.0 (07.12.2026). Факты по 256 классам, событиям, 33 пакетам сети — `docs/INDEX.md`.

## 1. Что делает и чего не делает

Тело персонажа и медицина. Ванильное здоровье скрыто и всегда полное; урон превращается в **раны на пятнадцати
частях тела**, настоящая жизнь — мозг. Кровь и физиология (пульс, давление, дыхание, сатурация, боль,
температура, инфекция и сепсис), нокдаун, обморок, клиническая смерть, тело вышедшего игрока; полевое лечение
предметами (в бою — полоса прогресса, вне боя — мини-игры), лекарства и вещества (доза, толерантность,
зависимость, ломка), госпиталь (койка, монитор, капельница, лаборатория), операции, ампутации и протезы,
шрамы, падения, кресло и каталка, медкарта, панель и сканер ГМа; болезни по группам A–G (`core/Diseases` + `core/DiseaseEngine`, команда `/rpmedicine disease`, `docs/18_diseases.md`). Игрок видит ощущения, цифры — у приборов,
панели медика и ГМа. Для семейства — мод тела RP Core (`BodyProvider`).

За этим — не сюда:
- голод, жажда, вес (с RP Culinary их ведёт она; здесь только простая версия без неё — `server/SurvivalService`);
- навык «Медицина» хранит и растит RP Perks (сюда `RpCoreAPI.skill`, опыт — `server/MedicineXp`);
- стресс и рассудок — RP Psyche; сон — RP Needs; выносливость — RP Stamina (через розетки Core);
- сталкерские аномалии, эпидемии, NPC — другие моды; здесь только правила «какой урон во что превращается».

## 2. Как течёт работа

**Урон → рана.** `LivingHurtEvent` → `server/DamageHandler` (перехват: ванильное здоровье не трогается; `applyInjury` — единая воронка, тут урон делится на живучесть: ключ `toughness` × `MedicalState.toughness`, команда `/rpmedicine toughness`) →
`server/HitResolver` + `core/HitLocator` (точка удара → часть тела) → правило источника из датапака
(`data/DamageRules` → `core/InjuryProfile`) → `core/Injuries` (тип раны, тяжесть, осложнения: перелом,
кровотечение, органы) → `MedicalData.markDirty` → `server/Feedback` (что почувствовал) → при тяжёлом —
`server/DownedService` (нокдаун, клиническая смерть, смерть).

**Шаг физиологии.** `server/PatientTicker.tickPlayer`, раз в `stepTicks` тиков: собрать `core/StepInput` (движение,
среда, время RP, черты — `core/PatientTraits`) → **ядро** `core/Physiology.step` (кровь, дыхание, боль, лекарства
`DrugLevels`, инфекции `Infections`, органы `Organs`, вещества `Substances`, заживление `Healing`) →
`core/StepResult` (события шага) → слой Minecraft: `DownedService`, `server/EffectsApplier`
(`core/GameplayEffects` → атрибуты и ограничения), `VanillaEffects`, `SubstanceService`, `TraitService` →
`server/SelfSync` (что игрок знает о себе → клиенту).

**Лечение.** ПКМ предметом по себе или другому → `server/InteractionHandler` → предмет → действие
(`data/ItemRules` из датапака `items`, `core/TreatmentAction`) → `server/TreatmentService`: `core/Treatments.check`
(нужно ли; предмет не тратится зря) → в бою `server/ActionManager` (полоса), вне боя `server/MinigameService` →
клиент `client/screen/MinigameScreen` или `SurgeryMinigameScreen` → результат → `Treatments.apply` → опыт.
Лекарства: `core/Drugs` + `DrugLevels` (препараты — датапак `drugs`). Холодный пакет и разогревающая мазь (0.22.0) — наружные с `special`: флаг `Wound.cooled` на ушибе и `BodyPartState.muscleWarmed` на забитых мышцах, множители `coldPack*` и `warmingOintment*` в разделе `training` конфига; новый удар или перегрузка флаг снимает. Боевые стимуляторы (поле `stim` в `drugs`, ручки `stim_*`) — `core/Stims`: действие по времени с укола, повторная доза продлевает, общий откат, нагрузка на сердце, исходы Обдолбоса; в мире — `server/StimService` (голод, галлюцинации). Действия с панели осмотра — `server/PanelActions`.

**Осмотр.** клавиша H → `server/ExamService` → `core/Examination` (что видно по уровню «Медицины») + строки
других модов (`StatusLines` RP Core) → клиент `client/screen/…` панели. Приборы — `core/Diagnostics`. Цифры ГМу —
`server/MedicalReports`, `GmPanelService`.

**Лежачий.** `DownedService`: поза, чат шёпотом (`ChatHandler`, `core/Speech`), волок (`CarryService`), обыск
(`SearchService`), добивание (`FinishService`). Вышел лежачим → `server/StubService` оставляет тело
(`entity/BodyStubEntity`, состояние живёт в нём) → вошёл: тело возвращает состояние игроку.

**Госпиталь и операции.** чужие блоки с функцией по датапаку `hospital_blocks` (`hospital/HospitalBlocks`), койка,
монитор, капельница (`hospital/IvStandService`), лаборатория (`server/LabService`), операционный стол →
`core/Surgery` (шаги) + `server/SurgeryService` (обстановка). Ампутации и протезы — `core/Limbs`.

**Время.** заживление и долгие процессы — по RP-времени игрока: `StepInput.rpScale` из RP Core; прокрутка
(`RpTimeSkipEvent`) → `server/RpTimeService` → `Healing.fastForward`. Сроки годности органов и крови —
`server/RpClock` (время мира минус простой RP-времени).

**Вход и выход.** `ModSetup.onLogin` (порядок важен: `StubService.onLogin` первым — тело возвращает состояние до
первой отправки) и `onLogout` (кресло → заглушка → чистка таблиц). Данные игрока — `capability/MedicalCapability`
→ `PlayerStore` RP Core: правило возрождения — `ModSetup.copyOnClone`, после возрождения — `ModSetup.afterRespawn`.

**Настройки.** числа — поля `core/MedicalSettings`; `config/ServerConfig` привязывает их (`bind`, `bindInt`,
`bindMap`, `bindArray` → `SettingsBinder` RP Core) и держит ещё ≈40 значений слоя Minecraft; `ServerConfig.apply`.

- Единая баллистика, вся броня и 11-боксовый скелет (0.22.2, 09.12, `docs/20_hit_design.md`, `docs/20_hit_design_gemini.md`):
  один движок в `core/Ballistics` (`shotForce`, `effectiveArmorClass`, `angledArmorClass`, `penetrationChance`, `resolve`) на всю броню и все стволы.
  Расчёт урона Zero Contact для пациентов выключен без миксина (`integration/zc/ZcCompat.onResolveBodyPart` отвечает `ARM`), его предметы,
  передняя/задняя плиты (`zc_front_plate`, `zc_back_plate`) и калибры читает `ZcCompat`, прочая боевая броня и зоны — датапак `data/ArmorRules`
  (`rpmedicine/armor`, локальный износ по 15 зонам в NBT `RpmZoneWear`, подсказка — `integration/zc/ZcArmorTooltip` из `client/ItemTooltips`),
  исключения патронов — `data/AmmoRules` (`rpmedicine/ammo`, незнакомые патроны — `round(D)`, пневматика `P = 0`), ванильная броня — из очков слота
  (`server/ArmorProtection.resolve`). Шлем по ключу `helmet_protects_full_head` (по умолчанию вкл.) закрывает всю голову вместе с лицом, контузия `5·D`
  начисляется один раз (`GunHits.onPreBeforeZc`, `GunHits.flush`). Геометрия попаданий и угол к поверхности — через 11 OBB-коробок RP Core
  (`RpHitboxes`, розетки в `integration/CoreBody`, серверный `MedicalData.lyingYaw` в `EntityDownedPacket`, протокол сети 26); врезка в пули TaCZ —
  `mixin/tacz/EntityUtilMixin` → `integration/tacz/TaczHitBridge` (`require = 0`, выключатели `hitbox_skeleton_enabled`, `hitbox_tacz_mixin_enabled`).
  Показ серверных коробок ведущему — `/rpmedicine hitboxes` (`server/HitboxDebugService`, `network/HitboxDebugPacket`, `client/render/HitboxDebugRenderer`).
- Поправки к баллистике (0.22.3, 09.12): класс, сила по плоти и число дробин — от варианта патрона, привязанного Zero Contact к пуле
  (`ZcCompat.caliberInfo`, читать до исчезновения пули). Множитель хедшота ствола выключен (Алекс, 09.12: у головы и так мало запаса), ключ
  `headshot_multiplier_enabled`; включённый действует только по голове без шлема. Флаг хедшота снимается
  перед Zero Contact и возвращается после (`GunHits.onPreAfterZc`), иначе шлем изнашивается дважды или у стрелка нет отметки.
  Взрыв гранаты TaCZ идёт обычным путём взрыва, хотя источник — пуля. Игрок стреляет по позе цели `пинг + 150 мс` назад
  (`HitResolver.traceAsSeen`, соседние 100 и 200 мс — запас), мобы — по текущей. `RpmBallisticWear` только читается: износ старых предметов.
- Кровь в воздухе убрана (27.11, Алекс: частицы висели и над лежащим) — только капли и лужи на полу через RP Pollution.
- Болезни (27.11): диагноз не в осмотре, а в бланке анализа (`LabService.bloodDiseases`, поле пакета `diseases`).
- Группа крови (03.12): настоящая — `MedicalState.bloodType` и `Medcard.bloodType` (на клиент не уходит,
  `MedcardDataPacket.of`); видимая — `Medcard.bloodNoted` (вносит медик кнопкой в карте, ГМ командой, вложенный анализ).
  Пакет при заборе подписан `bloodNoted` донора (`BloodService.notedType`), иначе NBT `Hidden` и «?»; подписывают
  экспресс-тест с пакетом во второй руке и анализ с пакетом в левой (`BloodBagItem.reveal`). Переливание — по настоящей.
- Порча для других модов (03.12): испорченные пакет, орган, конечность получают NBT `Spoiled` в инвентаре
  (`Perishable.markSpoiled`); RP Culinary делает из них испорченные продукты. Вылить: рецепты `pour_blood_bag`,
  `pour_blood_sample` (gen_data.py). Бланк анализа показывает дату из NBT `Date`.

- Пятнадцать частей (0.18.0, 07.12, решение Алекса): `core/BodyPart` — у руки плечо, предплечье, кисть, у ноги бедро,
  голень, стопа. Баланс держат девять зон `BodyPart.Zone` (прежние части): прочность, доли урона, боль и общее
  состояние считаются по зоне, часть внутри зоны выбирает `Limbs.pick` по `share`. Повязка закрывает только свою часть,
  жгут — свою и всё ниже, артерия в конечности одна в полную силу (`arterialSecondFactor`), бедро без шины — ползком
  (`thighFractureCrawl`), предплечье мешает слабее (`forearmPenaltyShare`). Отнимают всё ниже распила: `Limbs.cut`,
  предмет конечности хранит `Part` и `To`; протез стоит на культе. Старые id (`right_arm`, `left_leg`…) `BodyPart.byId`
  понимает как плечо и бедро. Сохранения версии 2 переводит `Limbs.splitOldLimbs`.
- Трупы (0.19.0, 07.12, решение Алекса): после смерти игрока остаётся `entity/CorpseEntity` (наследник заглушки:
  волок, койка, каталка, обыск те же) с ранами и вещами. Ведёт `server/CorpseService`: в `LivingDeathEvent` запоминает
  ячейки, в `LivingDropsEvent` (LOWEST) забирает только то, что правда выпало, поэтому удвоения нет. Убитая заглушка
  сразу становится трупом (`StubRegistry.Record.corpse`). Сам труп не пропадает, убирает ведущий: кнопка панели или
  `/rpmedicine corpses remove <радиус>`, вещи выпадают. Причина, время и строки осмотра — `core/Autopsy`, время —
  `RpClock.rpSeconds`. Выключено ключом `corpses_enabled` или пока стоит мод Corpse. Чужие трупы (RP Boss) —
  `ExaminableBody` RP Core: снимок `CoreBody.corpseSnapshot`, состояние отдаёт `Medical.state`.
  Мешок для трупов (0.22.1): `item/BodyBagItem` кладёт пустое тело в предмет и выкладывает обратно, годится любая
  сущность с розеткой Core `BaggableBody` (свой труп и труп RP Boss). Рецепта нет.
  Заглушек ищешь через `getEntitiesOfClass(BodyStubEntity.class)` — попадут и трупы, проверяй `CorpseService.isCorpse`.
- Рисунок панели (0.18.0): `core/Examination` отдаёт отметки ран (`Mark`), признаки части (`PartView.flags`), органы и
  причины «Мешает» (`GameplayEffects.causes`) уже с учётом уровня; `client/screen/BodyFigure` рисует,
  `client/BodyPainter` красит спрайты атласа `textures/gui/body.png`, `client/Silhouette` — маленькое тело HUD и пульта ГМа.
  Атлас и таблицу `client/BodySprites` создаёт `scripts/panel_art.py`. Снимки сканера помнит `ExamService.SCANS`,
  пальпацию — `ExamService.PALPATED`, пока панель не открыта заново. На вкладках «Кости» и «Органы» рисуются и
  показываются только относящиеся к ним состояния без поверхностных ран/бинтов; на вкладке «Органы» можно выбирать
  отдельный орган. Остаток отнятой конечности на модели игрока — `client/render/StumpLayer`.
- Протезы и шрамы (07.12): `traumaMaxLoss = 0,5` (100 % шрамов → 50 % максимума части). Протезы не получают ран:
  попадания снижают `BodyPartState.prosthesisDurability` (NBT `prostDur`, ключ `prosthesisDamageFactor`), на 0 протез
  ломается (не работает, новый ставится только после снятия обломка). Протокол сети 25 (`PanelActionPacket.Kind.PALPATE`,
  `ExamResultPacket.organBars`). Тиры (`Prosthesis.tier`): 1 — стопа, деревянная нога, крюк;
  2 — манекен; 3 — механика; 4 — современный. Какой куда — `Limbs.fits`, штрафы — `GameplayEffects`. Чехол
  (`prosthetic_cover`, тиры 2–4) прячет протез под скин. Чехол под одежду (`prosthetic_sleeve`, `prosthesisSleeve`, NBT
  `prostSlv`): протез обрезан по габариту конечности (`ProstheticLegLayer.clip`), поверх скин с прозрачностью файла
  (`StumpLayer.sleeve`, `SkinTube`, `RawSkins`: игра сама делает нижний слой непрозрачным), биты `Limbs.sleeveMask`.
  Оторвало выше протеза — он принимает тот же удар и падает или разбит (`Injuries.Report.detached`). Снятый протез помнит износ (`ProstheticItem.takeOff`, NBT
  `RpmProsthesisDurability`), сломанный не возвращается; современный снимает другой игрок с уровнем его установки.
  Вид: 4-битные коды в старших битах `Limbs.missingMask`, слой `client/render/ProstheticLegLayer`, остаток конечности —
  `StumpLayer`, сгиб BendyLib для обоих — `LimbBend`. Углы в JSON-моделях предметов — только 0, 22,5 и 45.
- Тела удалённого мода Corpse (07.12): `server/OldCorpses` подменяет `corpse:corpse` нашим трупом
  (`MissingMappingsEvent`) и переводит тег при загрузке чанка. Не убирать, пока в мире есть незагруженные старые тела.
- Разделка трупа на крюке Butchery (07.12): `server/ButcherService`, четыре стадии с прогрессом (`SECONDS`); вещи из тела
  выпадают на каждой стадии.

## 3. Карта пакетов

| Пакет | За что отвечает | С чего начать читать |
|---|---|---|
| `rpmedicine` | вход мода и все подписки на события | `RpMedicine`, `ModSetup` |
| `core` | **ядро без Minecraft** (42 класса, 2916 строк модульных тестов) | состояние — `MedicalState`, `BodyPartState`, `Wound`; шаг — `Physiology`; травмы — `Injuries`; лечение — `Treatments`, `Drugs`; числа — `MedicalSettings` |
| `server` | слой Minecraft (42 класса): всё, что связывает ядро с игрой | `Medical` (единая точка доступа к состоянию), `PatientTicker`, `DamageHandler`, `TreatmentService`, `DownedService` |
| `capability` | данные игрока и их запись | `MedicalData` (состояние + служебное), `MedicalNbt` (NBT по разделам), `MedicalCapability` |
| `config` | серверный и клиентский конфиг | `ServerConfig`, `ClientConfig` |
| `data` | правила из датапака | `DamageRules`, `ItemRules`, `MobRules` и др.; формат — `docs/datapack.md` |
| `hospital` | функции чужих блоков, койка, монитор, капельница, стол | `HospitalBlocks`, `HospitalService` |
| `entity` | тело вышедшего игрока, кресло, каталка и грузовая тележка | `BodyStubEntity`, `MedCartEntity` |
| `item` | предметы мода (22 класса); `Dosing` — объём ручек и флаконов, мл на дозу | по имени предмета; действие предмета задаёт датапак, а не класс |
| `medcard`, `stats` | медкарта и журнал ГМа (файлы в `world/rpmedicine/`) | `MedcardService`, `History` |
| `menu` | контейнеры: обыск, лаборатория | `SearchMenu` |
| `network` | 34 пакета | `Network` (канал и `PROTOCOL`) |
| `mixin`, `mixin.tacz` | мягкая врезка 11 коробок скелета в проверку пули TaCZ | `RpMedicineMixinPlugin`, `EntityUtilMixin` |
| `integration` | соседи и чужие моды, мягко | `CoreBody` (мод тела для Core), `CoreCompat`, `CoreNutrition`, `Integrations` (что стоит), `CuriosCompat` (обыск и тело); `tacz/`, `zc/` (Zero Contact), `lso/`, `voice/` |
| `client` | HUD, ввод лежачего, звуки, эффекты экрана | `ClientSetup`, `ClientEvents`, `ClientState` |
| `client.screen` | панель осмотра, мини-игры, медкарта, панель ГМа | `MinigameScreen`, `SurgeryMinigameScreen` |
| `client.render`, `client.geo` | отрисовка тела, кресла, конечностей; модели | по имени |
| `command` | `/rpmedicine` | `MedCommand` |
| `registry` | предметы, блоки, сущности, звуки, меню | `ModItems` |
| `gametest` | игровые тесты (90) | `MedicalGameTests`, `MedicalEdgeTests`, `NbtCoverage`, `HitGameTests` (попадания и броня; выстрелы из настоящих ружей — `GunStand`) |

## 4. Хочу добавить… — рецепты

| Что | Где | Образец | Не забыть |
|---|---|---|---|
| число (настройку физиологии) | поле в `core/MedicalSettings` + строка `bind("имяПоля", "описание")` в нужном разделе `config/ServerConfig` | любое соседнее | ключ получится сам; целое со своими границами — `bindInt`; по типам ран — `bindMap`; массив — `bindArray` |
| настройку слоя Minecraft (не физиология) | обычное поле `ForgeConfigSpec` в `ServerConfig` | `SEARCH_SECONDS` | — |
| какой урон во что превращается | датапак `data/<ns>/rpmedicine/damage_sources/` | `docs/datapack.md`, `docs/11_anomalies.md` | кода не нужно; урон чужого мода — так же |
| предмет чужого мода как лечебный | датапак `items`, `item_aliases` | `docs/datapack.md` | — |
| новое лекарство | датапак `drugs` (`core/Drug`); новый вид действия — значение в `core/DrugEffect` (в конец) и его учёт в `Physiology` или `GameplayEffects` | существующие препараты | модульный тест на эффект |
| боевой стимулятор | датапак `drugs` с полем `stim` (`scripts/gen_data.py`, `STIMS`) + id в `ModItems.STIM_IDS` + тексты | `stim_st1`, лотерея — `stim_obdolbos` | `StimsTest`; формат — `docs/datapack.md` |
| новое действие лечения | значение в `core/TreatmentAction` + ветки в `core/Treatments.check` и `apply` (по имени действия) + привязка предмета в датапаке `items` | `TOURNIQUET` | модульный тест `core`; мини-игра вне боя — `core/Minigames` |
| новый тип раны | `core/WoundType` + числа по типам в `MedicalSettings` (`bindMap`) | `BURN` | id типа — в NBT и конфиге, не переименовывать |
| новое поле состояния | `core/MedicalState` (или `BodyPartState`) + `reset` + запись и чтение в `capability/MedicalNbt` (метод своего раздела: органы / вещества и лекарства / части тела) | `sepsis` | что с ним при смерти — `ModSetup.copyOnClone`; тест `NbtCoverage` найдёт несохранённое; заглушка и лаборатория пишут тем же `MedicalNbt` |
| то, что игрок чувствует | ключ ощущения + `server/Feedback` (сразу) или `SelfSync` (состояние) | — | цифр игроку не показывать |
| отметку на рисунке тела | данные — `Examination.marks` или `flags` (с уровнем), спрайт — `MARK` в `scripts/panel_art.py`, рисование — `client/screen/BodyFigure.over` | `SUSPECT` | новый флаг помещается в `ExamResultPacket` сам; новое поле — поднять `Network.PROTOCOL` |
| причину в «Мешает» | `r.slow("ключ")` или `r.aim("ключ")` в `core/GameplayEffects` + текст `rpmedicine.hinder.<ключ>` | `dazed` | — |
| строку в осмотре | своё — `core/Examination`; из другого мода — `StatusLines` RP Core (в том моде) | — | видимость зависит от уровня «Медицины» |
| ответ другим модам о теле | метод с ответом по умолчанию в `BodyProvider` (RP Core) + реализация в `integration/CoreBody` | `infect`, `down` | имя не должно совпасть с методом поставщика |
| последствие травм в игре (замедление, запрет бега) | `core/GameplayEffects` (расчёт) + `server/EffectsApplier` (применение) | — | клиентская половина ограничений рук — `client/ClientInteraction` |
| блок госпиталя чужого мода | датапак `hospital_blocks` | — | — |
| шаг операции | `core/Surgery` + мини-игра в `SurgeryMinigameScreen` | — | экран без автотестов |
| пакет сети | класс в `network/` + регистрация в `Network` | `SelfStatePacket` | **поднять `Network.PROTOCOL`** |
| команду | `command/MedCommand` | `inspect` | `RpCoreAPI.registerCommand` |
| болезнь | id и режим — `core/Diseases` (реестр), поведение — `core/DiseaseEngine` (`apply` для одноразовых, `step*` для идущих), название — `scripts/texts.py` (`rpmedicine.exam.disease_<id>`), числа — раздел `diseases` в `MedicalSettings` и `ServerConfig` | `cold` (курс), `fever` (рост) | болезнь двигает не параметры, а сдвиги `MedicalState.ds*` (не сохраняются, считаются каждый шаг) — их читают `Physiology` и `Infections`; запись — `MedicalState.diseases` (NBT `diseases`) |
| предмет или блок | `registry/` + `scripts/gen_data.py` (модели, датапак по умолчанию) + `scripts/texts.py` (`.desc` и строки `.info.<уровень>.<номер>`) | — | сгенерированное коммитится; JSON руками не править; чужие ассеты — в `docs/assets_credits.md` |

## 5. Данные

| Что | Где хранится | Ключ | Что при смерти | Как попадает клиенту |
|---|---|---|---|---|
| состояние тела игрока | у игрока, `PlayerStore` RP Core | `rpmedicine:medical` | здоровье чистое; остаются рост, вес, группа крови, зависимости и толерантность, шрамы и следы травм, ампутация по черте; по конфигу `keep_after_death` — мозг, кровь, переломы, раны; из Края — всё | `SelfSync` → своему клиенту только то, что он вправе знать |
| состояние тела вышедшего | сущность `BodyStubEntity` + `StubRegistry` | — | — | наблюдателям — поза |
| медкарта, журнал ГМа | файлы `world/rpmedicine/` | UUID | — | по запросу |
| часы RP для сроков годности | мир (`RpClock`) | — | — | пакет при смене |
| пробирки, органы, пакеты крови | NBT предмета (тем же `MedicalNbt`) | — | — | с предметом |

Формат NBT — `MedicalNbt` (`VERSION = 3`): здоровые части не пишутся. 37 полей состояния не сохраняются
(перечень — `docs/test_findings.md`), решения по ним нет. Ключи, имена полей, id типов ран не менять.

## 6. Связи

- Берёт из Core: `nutrition()` (`integration/CoreNutrition`), `stamina()`, `skill` и `grantXp`, `hasTrait`
  (`core/PatientTraits`), `profile`, время (`bodyScale`, события прокрутки и сна), `Photos` (фото медкарты),
  `StatusLines`, `Worn`, `Matcher`, `grantAdvancement`; `PlayerStore`, `SettingsBinder`; HUD — элементы общего HUD.
- Розетки Core 0.17 (решения, п. 1.22): читает правила тела других модов (`server/BodyRulesService`, ядро — `core/BodyRules`, маска `MedicalState.forbidden`), шлёт `RpDeathEvent` (`DownedService`), волочёт `DraggableBody` (`CarryService.pickUpBody`), оставляет пятна `RpCoreAPI.stain` (`server/BloodStains`, рвота в `VanillaEffects`); `CoreBody.snapshot`/`restore`/`stressResist`; `CoreBody.painSpike` (Core 0.17.4, 0.17.1) — боль без раны для RP Paranormal. Кровь для Гемокинеза RP Paranormal (Core 0.17.7, 0.17.4): `CoreBody.bloodLoss` (1 − доля объёма), `drawBlood` (физраствор уходит в той же доле), `returnBlood` (не больше нормы), `stanchBleeding` → `MedicalState.stanchedUntil` (мс, NBT `stanched`): `Physiology.tickBlood` обнуляет наружное кровотечение, внутреннее идёт.
- Даёт в Core: `BodyProvider` (`integration/CoreBody` — единственное место, где тело отвечает другим модам),
  `InventoryModifier` (тело → ячейки), фильтр речи (пьяная речь); шлёт `RpHarmEvent`, `RpMoodEvent`,
  `PatientExaminedEvent` (осмотр другого — `ExamService`).
- Вес 2.0 (RP Core ≥ 0.16, RP Culinary 1.0): телосложение (`core/Body`) — по `RpCoreAPI.bodyState` с гистерезисом и
  сухой массе (`MedicalState.bodyState`, `leanIndex` заполняет `CoreNutrition.pull`); заживление и иммунитет ×
  `Body.balanceFactor(RpCoreAPI.energyBalance)`; урон от падения × `Body.fallFactor` (вес против 22·рост²).
- Соседей по семейству не импортирует. RP Perks, Culinary, Stamina необязательны (без Perks «Медицина» у всех
  максимальная, если ГМ не выставил свою).
- Чужие (все мягко, `integration/`): TaCZ и Zero Contact (попадания, броня по зонам), Legendary Survival
  Overhaul (температура), Simple Voice Chat (голос лежачего), Curios (обыск, заглушка), Carry On (запрет),
  Patchouli (справочник). Их код не копируется (GPL) — только события и API.

## 7. Конфиги

- `serverconfig/rpmedicine-server.toml` — 728 ключей: числа `MedicalSettings` (границы 0…1e9 и 0…1 000 000) и
  значения слоя Minecraft. Перечитывается командой `/rpmedicine reload`. Заплатки сервера — в слое S5 Packs.
  Новое значение по умолчанию в коде не меняет уже записанный файл: на живом сервере такие ключи правят руками
  (перечень для 0.13.0 — docs/17, раздел 11).
- `config/rpmedicine-client.toml` — `ClientConfig`.
- Датапак `data/<ns>/rpmedicine/{damage_sources, items, item_aliases, drugs, drinks, hospital_blocks, mobs}`.

- 0.16.0: `ballistic_armor` (чужая броня, запись `id=класс,рикошет,пробитие,тупой,прочность`); по умолчанию
  `stainMlPerDrop` 4, `stainMinBleed` 2 (на живом сервере старые значения остаются в файле — менять руками).

## 8. Сеть

Канал и версия — `network/Network` (`PROTOCOL`, поднимать при любом изменении состава или формата). Клиенту уходят
только изменения и только то, что ему положено видеть (`SelfSync`, панель осмотра). От клиента сервер
перепроверяет всё: результат мини-игры, правки медкарты (право, расстояние, частота), дозы, действия панели.

- 0.16.0: протокол 21 — `LabResultPacket` несёт список болезней.

## 9. Ловушки

- **Ядро `core/` не знает Minecraft и RP Core** — так оно проверяется модульными тестами. Не тянуть туда классы
  игры; эталон времени тела у ядра свой (`StepInput.REFERENCE_RP_SCALE`), равенство с Core держит тест.
- **Порядок в `ModSetup.onLogin` и `onLogout` менять нельзя** (тело вышедшего, кресло). Поэтому вход и выход —
  подписки мода, а не `resync`/`forget` хранилища.
- **Одно состояние пишут несколько мест:** игрок, заглушка, лаборатория, пробирка — все через `MedicalNbt`.
  Меняя запись, проверять всех.
- **`Treatments.apply` и `check` — разбор по действию** (37 веток): искать по имени `TreatmentAction`.
- **Ритмы сердца:** `Heart` пишется в NBT числом, новые значения только в конец; «сердце бьётся» проверять `MedicalState.beating()`, а не `heart == NORMAL` (ЖТ с пульсом тоже бьётся). Шансы запуска и разряда считает `Physiology.restartChance` и `shockChance` (docs/17). Асистолия под СЛР переходит в ФЖ (`asystoleToFibrillationChance`), все шансы множит навык реаниматора (`resusSkillFactor`, уровень в `MedicalState.resusLevel`). Поля `ventChargeSeconds` (заряд лёгких от Амбу), `cprQuality`, `resusLevel` в NBT не пишутся. Одиночная реанимация проверяется симуляцией `SoloResuscitationTest` — менять числа раздела `circulation`, глядя на её таблицу.
- **Боль как поведение** (docs/19): решает `core/PainEffects` (броски прострела и стона — только когда боль дотягивает, чтобы не сдвигать ряд случайных чисел остальной физиологии), последствия в мире — `server/PainService` по событиям `PAIN_FLINCH`/`PAIN_MOAN` (стон от ног) и по ударам, блокам и предметам в руке (стон от руки); голос боли общий по откату (`Feedback.voiceReady`). Звуки боли — папки `sounds/pain/*`, `gen_data.py` подхватывает их сам.
- **Стимуляторы не в крови:** их эффекты складывает `Stims.tick` в `MedicalState.pkEffects` после `DrugLevels.tick` (тот очищает набор) — читать через `m.effect(...)`. Запись `MedicalState.stims` (NBT `stims`), исход «смерть» Обдолбоса — `doomSeconds`/`doomOnset` (как цианид: настоящая смерть, не лечится).
- **Пуля навылет:** `Wound.entries`/`exits` ставит `Injuries.hitPart` по броску инородного тела; осмотр — `Examination.noviceWound`, `channelLines`.
- **Числа физиологии** покрыты модульными тестами: правка ядра не должна требовать правки ожиданий в тестах.
- **`ServerChatEvent` — не из главного потока:** речь лежачего обрабатывается с переносом в поток сервера.
- **Каталка не двигается, пока под ней нет чанка** (`MedCartEntity.tick`): после далёкого портала клиент ещё не получил пол. Кресло, которым правят сами, и везомая каталка считаются на клиенте, падали и вставали в блок, а сервер брал это место (0.15.3).
- **Грузовая тележка — тот же `MedCartEntity`** (`cargo()`), а не отдельный класс: общие `PUSHING`, ручки, выносливость, выход игрока.
  Инвентарь 27 слотов — `MedicalStorageMenu` с фильтром `CARGO` (шалкеры нельзя). Коробки не хранятся: их число и открытость
  считаются по занятым слотам (`FILLED`, `OPEN` — синхронные данные; `autoOpenMask`), ручное переключение — `toggled`. Рендер —
  `MedCartRenderer.renderCargo` (наклон вокруг перекладины ручки, отгибы коробки); модели режет `scripts/cart_art.py cargo_cart()`.
  Carry On не берёт её через тег `data/carryon/tags/entity_types/entity_blacklist.json`. Хитбокс 0,875 × 1,76 не вращается.
  Не дрожит у стены, потому что при блокировке `move` даёт ноль, а `isPushable` выключен; `reach` 0,95 держит везущего вне хитбокса.
- **Carry On** с точечным ПКМ поглощал клик на клиенте: волок берётся в `onEntityInteract` на сервере.
- **Кэш ForgeGradle:** после пересборки соседа с той же версией удалить
  `~/.gradle/caches/forge_gradle/deobf_dependencies/blank/<мод>/<версия>*`.
- Игровые тесты, меняющие общие настройки (`MedicalSettings`), — в своей пачке (`batch`): тесты одной пачки идут параллельно.

## 10. Тесты

- Модульные, ядро без игры: `gradlew.bat test` (`src/test`). Меняешь `core/` — сначала они.
- Игровые: `python ../_family/family.py verify --tests "RP Medicine (Health revork)"` — 90 (`MedicalGameTests`, `SocketGameTests`,
  `HospitalGameTests`, `OperatingGameTests`, `CartGameTests`, `HitGameTests`, `MedicalEdgeTests` + `NbtCoverage`).
  Оружейные тесты (`GunStand`) стреляют настоящими TaCZ и Zero Contact: один раз `python scripts/gun_libs.py`
  (jar-ы сборки в `libs/guns`, в git не идут). Без них эти тесты проходят пустыми. Отключить: `-Pno_guns=true`.
- Проверочный сервер гонит тики быстрее часов, а история поз RP Core идёт по настоящему времени: перед выстрелом цель должна
  простоять 25+ тиков, для бегущей цели в тесте нужна пауза 50 мс на тик. PvP на нём выключен, включать самому.
- Руками в игре — `docs/testing_checklist.md` (то, что без клиента не проверить). Живой тест — `docs/CLAUDE_old.md`.

## 11. Документы в docs/

| Файл | Состояние |
|---|---|
| `MAP.md`, `INDEX.md`, `test_findings.md`, `datapack.md`, `dependencies.md`, `assets_credits.md` | действуют |
| `18_diseases.md` | болезни по группам A–G: классификация, команда ГМа, как устроен каждый движок; этапы 1–7 сделаны 19.11, кроме отложенного (см. файл) |
| `10_design_final.md` | действует: итоговый дизайн, план и открытые вопросы |
| `01_decisions.md` | действует: принятые решения (п. 1.8–1.12 главнее 1.1–1.7) |
| `11_anomalies.md`, `13_wheelchair_vs_sbw.md`, `14_combat_stims.md`, `15_scars_and_wear.md`, `16_falls.md`, `17_resuscitation.md` (ритмы сердца, шанс запуска, адреналин, АВД), `19_pain.md` (прострелы, стоны, заглушённая травма, боль медика), `12_plan_0.7.0.md` | действуют как описание своих подсистем («Как сделано») |
| `testing_checklist.md`, `open_issues.md` | рабочие списки — сверять с кодом |
| `HANDOVER.md`, `CLAUDE_old.md` | передача 07.10 и прежняя памятка: запуск сервера и клиентов, тестовая площадка — верно; описание состояния — устарело |
| `05`, `07`, `08` (ТЗ этапов), `stage1–3_report.md`, `02–04_questions.md`, `06_cloud_task.md`, `09_future_plans.md`, `test_plan.md`, `test_review.md` | история |
| `00_catalog.md`, `reference/` | справочник механик других игр и модов |
