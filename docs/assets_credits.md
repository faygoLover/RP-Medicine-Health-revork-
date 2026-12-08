# Чужие ассеты в RP Medicine

Текстуры предметов и звуки из двух модов под лицензией MIT — **Tactical Medicine** 1.1.0 (автор Lector, CurseForge `tactical-medicine`) и **Health & Disease** 1.4.2 (автор JEDIGD, сделан в MCreator, CurseForge `health-and-disease`). Лицензия указана в `META-INF/mods.toml` обоих модов (`license = "MIT"`); отдельного файла лицензии в jar нет, поэтому текст MIT приведён ниже.

Всё взятое — временное: **заменить позже** своими ассетами. Список и копирование — `scripts/foreign_assets.py` (берёт файлы из jar, которые скачивает `scripts/fetch_deps.sh`); `scripts/gen_data.py` эти файлы не затирает. Звуки сведены в моно (стерео-звуки Minecraft не затухают с расстоянием), текстура подсумка уменьшена; остальное — без изменений.

Остальные текстуры — простые заглушки 16×16 из `scripts/gen_data.py`; остальные звуки — ссылки на ванильные звуковые события в `assets/rpmedicine/sounds.json`.

Модели GeckoLib из Health & Disease (15 штук) не взяты: для них нужен GeckoLib, а у RP Medicine одна обязательная зависимость — RP Perks. Предметы плоские (`item/generated`).

| Файл в моде (`assets/rpmedicine/…`) | Откуда | Автор | Лицензия | Заменить позже |
|---|---|---|---|---|
| `textures/item/bandage.png` | Tactical Medicine 1.1.0: `assets/tacmed/textures/item/bandage.png` | Lector | MIT | да |
| `textures/item/hemostatic_gauze.png` | Tactical Medicine 1.1.0: `assets/tacmed/textures/item/hemostatic.png` | Lector | MIT | да |
| `textures/item/tourniquet.png` | Tactical Medicine 1.1.0: `assets/tacmed/textures/item/tourniquet.png` | Lector | MIT | да |
| `textures/item/esmarch.png` | Tactical Medicine 1.1.0: `assets/tacmed/textures/item/esmarch_tourniquet.png` | Lector | MIT | да |
| `textures/item/splint.png` | Tactical Medicine 1.1.0: `assets/tacmed/textures/item/splint.png` | Lector | MIT | да |
| `textures/item/occlusive_dressing.png` | Tactical Medicine 1.1.0: `assets/tacmed/textures/item/chest_seal.png` | Lector | MIT | да |
| `textures/item/decompression_needle.png` | Tactical Medicine 1.1.0: `assets/tacmed/textures/item/needle_14g.png` | Lector | MIT | да |
| `textures/item/painkillers.png` | Tactical Medicine 1.1.0: `assets/tacmed/textures/item/pill_pack.png` | Lector | MIT | да |
| `textures/item/morphine.png` | Tactical Medicine 1.1.0: `assets/tacmed/textures/item/promedol.png` | Lector | MIT | да |
| `textures/item/saline.png` | Tactical Medicine 1.1.0: `assets/tacmed/textures/item/saline.png` | Lector | MIT | да |
| `textures/item/airway.png` | Tactical Medicine 1.1.0: `assets/tacmed/textures/item/npa.png` | Lector | MIT | да |
| `textures/item/ambu_bag.png` | Tactical Medicine 1.1.0: `assets/tacmed/textures/item/ambu_bag.png` | Lector | MIT | да |
| `textures/item/defibrillator.png` | Tactical Medicine 1.1.0: `assets/tacmed/textures/item/defibrillator.png` | Lector | MIT | да |
| `textures/item/first_aid_kit.png` | Tactical Medicine 1.1.0: `assets/tacmed/textures/item/reanimation_pack.png` | Lector | MIT | да |
| `textures/item/medical_pouch.png` | Tactical Medicine 1.1.0: `assets/tacmed/textures/item/ifak_pouch.png` (уменьшена с 1024×1024 до 32×32) | Lector | MIT | да |
| `textures/item/scissors.png` | Tactical Medicine 1.1.0: `assets/tacmed/textures/item/trauma_shears.png` | Lector | MIT | да |
| `textures/item/adrenaline.png` | Health & Disease 1.4.2: `assets/health_and_disease/textures/item/rainject.png` | JEDIGD | MIT | да |
| `textures/item/txa.png` | Health & Disease 1.4.2: `assets/health_and_disease/textures/item/riiject.png` | JEDIGD | MIT | да |
| `textures/item/norepinephrine.png` | Health & Disease 1.4.2: `assets/health_and_disease/textures/item/crainject.png` | JEDIGD | MIT | да |
| `textures/item/atropine.png` | Health & Disease 1.4.2: `assets/health_and_disease/textures/item/criinject.png` | JEDIGD | MIT | да |
| `textures/item/diazepam.png` | Health & Disease 1.4.2: `assets/health_and_disease/textures/item/cbrinject.png` | JEDIGD | MIT | да |
| `textures/item/ceftriaxone.png` | Health & Disease 1.4.2: `assets/health_and_disease/textures/item/brinject.png` | JEDIGD | MIT | да |
| `textures/item/amoxicillin.png` | Health & Disease 1.4.2: `assets/health_and_disease/textures/item/anti.png` | JEDIGD | MIT | да |
| `textures/item/paracetamol.png` | Health & Disease 1.4.2: `assets/health_and_disease/textures/item/flu.png` | JEDIGD | MIT | да |
| `textures/item/ibuprofen.png` | Health & Disease 1.4.2: `assets/health_and_disease/textures/item/flu2.png` | JEDIGD | MIT | да |
| `textures/item/tramadol.png` | Health & Disease 1.4.2: `assets/health_and_disease/textures/item/maobinhibitor.png` | JEDIGD | MIT | да |
| `textures/item/antiseptic.png` | Health & Disease 1.4.2: `assets/health_and_disease/textures/item/alcohol.png` | JEDIGD | MIT | да |
| `textures/item/ammonia.png` | Health & Disease 1.4.2: `assets/health_and_disease/textures/item/ibru.png` | JEDIGD | MIT | да |
| `textures/item/blood_draw_syringe.png` | Health & Disease 1.4.2: `assets/health_and_disease/textures/item/cinject.png` | JEDIGD | MIT | да |
| `textures/item/blood_sample.png` | Health & Disease 1.4.2: `assets/health_and_disease/textures/item/bloodc.png` | JEDIGD | MIT | да |
| `textures/item/field_surgery_kit.png` | Health & Disease 1.4.2: `assets/health_and_disease/textures/item/surgicalinstrument.png` | JEDIGD | MIT | да |
| `textures/item/suture_kit.png` | Health & Disease 1.4.2: `assets/health_and_disease/textures/item/toolkit.png` | JEDIGD | MIT | да |
| `sounds/bandage_1.ogg` (событие `bandage`) | Health & Disease 1.4.2: `assets/health_and_disease/sounds/bengdai.ogg` | JEDIGD | MIT | да |
| `sounds/tourniquet_1.ogg` (событие `tourniquet`) | Health & Disease 1.4.2: `assets/health_and_disease/sounds/guding.ogg` | JEDIGD | MIT | да |
| `sounds/bone_break_1.ogg` (событие `bone_break`) | Tactical Medicine 1.1.0: `assets/tacmed/sounds/fracture.ogg` | Lector | MIT | да |
| `sounds/pills_1.ogg` (событие `pills`) | Health & Disease 1.4.2: `assets/health_and_disease/sounds/result51.ogg` | JEDIGD | MIT | да |
| `sounds/heavy_breathing_1.ogg` (событие `heavy_breathing`) | Health & Disease 1.4.2: `assets/health_and_disease/sounds/xt2v0-t7xte.ogg` | JEDIGD | MIT | да |
| `sounds/heavy_breathing_2.ogg` (событие `heavy_breathing`) | Health & Disease 1.4.2: `assets/health_and_disease/sounds/en1te-bu0v4.ogg` | JEDIGD | MIT | да |
| `sounds/heavy_breathing_3.ogg` (событие `heavy_breathing`) | Health & Disease 1.4.2: `assets/health_and_disease/sounds/cl336-1jp1v.ogg` | JEDIGD | MIT | да |

## Пачка 05.10.2026: ассеты «родственных модов»

С 05.10.2026 мод только для локального использования, ассеты берутся из `docs/reference/родственные моды/` с указанием авторов. Лицензия RP Medicine сменена на GPL-3.0 (`gradle.properties`, `mod_license`): она совместима и с MIT, и с GPL-ассетами ниже. Копирование — `scripts/gen_data.py` (`BC_SOUNDS`, `REL_TEXTURES`) и `scripts/status_icons.py`.

| Что в моде | Откуда | Автор | Лицензия мода-источника |
|---|---|---|---|
| `sounds/bc/*.ogg` — 94 звука: сердце, дыхание, кашель, стоны, переломы, рвота, бинт, шина, хирургия, пила, дрель, писк монитора, звон в ушах и др. (список — `BC_SOUNDS`) | Body Control 1.0.0-alpha, `assets/bodycontrol/sounds/` | VKM (файл LICENSE — fyz) | MIT |
| `textures/item/`: propofol, syringe, blood_draw_syringe, surgical_tweezers, test_tube, portable_scanner, hemoanalyzer, lancet, medcard, stabilization_kit | Body Control 1.0.0-alpha, `assets/bodycontrol/textures/item/` | VKM | MIT |
| `textures/item/`: adrenaline, txa, ketorolac, naloxone, diazepam, atropine, ceftriaxone, norepinephrine, ketamine, lidocaine | Tactical Aid 1.3.9, `assets/tactical_aid/textures/item/` | 17612 (MCreator) | MIT |
| `textures/gui/status/`: bleed_1, bleed_3, pneumothorax, dressed | Tactical Medicine 1.1.0, `textures/mob_effect/` | Lector | MIT |
| `textures/gui/status/`: bleed_2, bleed_4, internal, fracture, infection, adrenaline | Meds and Herbs 2.0.3, `textures/mob_effect/` | ChebyPattern | MIT |
| `textures/gui/status/`: analgesia, dyspnea, nausea, sedated | MedicaMod 1.0.0, `textures/mob_effect/` | KG STUDIO | MIT |
| `textures/gui/status/`: fever, cold, stabilized, concussion | Legendary Survival Overhaul 2.4.2, `textures/mob_effect/` | Sfiomn | GPL-3.0 |
| `textures/gui/nutrition/` (protein, fats_and_oil, dietary_fiber, vitamin) и `textures/gui/status/` (protein_low, fat_low, carbs_low, vitamins_low) | Health & Disease 1.4.2, `textures/screens/`, `textures/item/` | JEDIGD | MIT |
| `sounds/bc/hbm_vomit.ogg` | HBM's Nuclear Tech Mod | HBM и соавторы | см. репозиторий HBM |
| `sounds/bc_f/*.ogg` — женский голос (21 звук: стоны, вскрики, кашель, рвота) | переделаны из `sounds/bc/` скриптом `scripts/female_voice.py` (тон и тембр выше, моно) | VKM; HBM (рвота) | MIT; см. репозиторий HBM |
| `sounds/lr/*.ogg` — звуки предметов LR (достать, открыть, колпачок, укол, ножницы и др.; список — ключи `sound_effects` его анимаций) | LesRaisins Tactical Equipments 0.4.3, `assets/lrtactical/tacz_sounds/consumable/` | LesRaisins Studio | GPL-3.0 |

Иконки состояний уменьшены до 18×18; звуки — без изменений.

## Текст лицензии MIT

```
MIT License

Copyright (c) Lector (Tactical Medicine)
Copyright (c) JEDIGD (Health & Disease)

Permission is hereby granted, free of charge, to any person obtaining a copy
of this software and associated documentation files (the "Software"), to deal
in the Software without restriction, including without limitation the rights
to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
copies of the Software, and to permit persons to whom the Software is
furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in all
copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
SOFTWARE.
```

<!-- item_art:begin -->
## Внешний вид предметов (`scripts/item_art.py`)

Иконки, 3D-модели и анимации предметов. Нарисованные вручную иконки (`scripts/art_drawn.py`) — свои, в списке их нет. 3D-модели рисует собственный рендерер `client/geo` (формат Bedrock, без GeckoLib).

| Файл в моде (`assets/rpmedicine/…`) | Откуда | Автор | Лицензия |
|---|---|---|---|
| `textures/item/suture_kit.png` | Meds and Herbs 2.0.3: `assets/meds_and_herbs/textures/item/sewing_kit.png` | ChebyPattern | MIT |
| `textures/item/ibuprofen.png` | Health & Disease 1.4.2: `assets/health_and_disease/textures/item/ibru.png` | JEDIGD | MIT |
| `textures/item/tramadol.png` | Health & Disease 1.4.2: `assets/health_and_disease/textures/item/lamb.png` | JEDIGD | MIT |
| `textures/item/paracetamol.png` | Health & Disease 1.4.2: `assets/health_and_disease/textures/item/ibru.png` (другой оттенок) | JEDIGD | MIT |
| `textures/item/amoxicillin.png` | Health & Disease 1.4.2: `assets/health_and_disease/textures/item/ibru.png` (другой оттенок) | JEDIGD | MIT |
| `textures/item/glucose_tablets.png` | Health & Disease 1.4.2: `assets/health_and_disease/textures/item/ibru.png` (другой оттенок) | JEDIGD | MIT |
| `textures/item/blood_bag.png` | Tactical Medicine 1.1.0: `assets/tacmed/textures/item/saline.png` (перекрашено) | Lector | MIT |
| `textures/item/empty_blood_bag.png` | Tactical Medicine 1.1.0: `assets/tacmed/textures/item/saline.png` (перекрашено) | Lector | MIT |
| `textures/item/test_tube.png` | Health & Disease 1.4.2: `assets/health_and_disease/textures/item/tubes.png` | JEDIGD | MIT |
| `textures/item/blood_sample.png` | Health & Disease 1.4.2: `assets/health_and_disease/textures/item/bloodc.png` | JEDIGD | MIT |
| `textures/item/dirty_test_tube.png` | Health & Disease 1.4.2: `assets/health_and_disease/textures/item/tubes.png` | JEDIGD | MIT |
| `textures/item/syringe.png` | Health & Disease 1.4.2: `assets/health_and_disease/textures/item/emptyinject.png` | JEDIGD | MIT |
| `textures/item/blood_draw_syringe.png` | Health & Disease 1.4.2: `assets/health_and_disease/textures/item/emptyinject.png` | JEDIGD | MIT |
| `textures/item/dirty_syringe.png` | Health & Disease 1.4.2: `assets/health_and_disease/textures/item/cinject.png` | JEDIGD | MIT |
| `textures/item/used_pen.png` | Tactical Aid 1.3.9: `assets/tactical_aid/textures/item/adrenaline.png` (перекрашено) | 17612 | MIT |
| `textures/item/insulin.png` | Tactical Aid 1.3.9: `assets/tactical_aid/textures/item/metabolize.png` (другой оттенок) | 17612 | MIT |
| `textures/item/morphine.png` | Tactical Aid 1.3.9: `assets/tactical_aid/textures/item/glucose.png` | 17612 | MIT |
| `textures/item/atropine.png` | Tactical Aid 1.3.9: `assets/tactical_aid/textures/item/aggressiveness.png` (другой оттенок) | 17612 | MIT |
| `textures/item/ceftriaxone.png` | Body Control 1.0.0-alpha: `assets/bodycontrol/textures/item/hypnotic_vial.png` (другой оттенок) | VKM | MIT |
| `textures/item/norepinephrine.png` | Body Control 1.0.0-alpha: `assets/bodycontrol/textures/item/oil_vial.png` | VKM | MIT |
| `textures/item/used_iv_bag.png` | Tactical Medicine 1.1.0: `assets/tacmed/textures/item/saline.png` (перекрашено) | Lector | MIT |
| `textures/item/blood_bag_spoiled.png` | Tactical Medicine 1.1.0: `assets/tacmed/textures/item/saline.png` (перекрашено) | Lector | MIT |
| `textures/item/filled_syringe.png` | Health & Disease 1.4.2: `assets/health_and_disease/textures/item/brinject.png` | JEDIGD | MIT |
| `textures/item/ketamine.png` | Body Control 1.0.0-alpha: `assets/bodycontrol/textures/item/hypnotic_vial.png` (другой оттенок) | VKM | MIT |
| `textures/item/lidocaine.png` | Body Control 1.0.0-alpha: `assets/bodycontrol/textures/item/hypnotic_vial.png` (другой оттенок) | VKM | MIT |
| `textures/item/propofol.png` | Body Control 1.0.0-alpha: `assets/bodycontrol/textures/item/emulsion_vial.png` | VKM | MIT |
| `textures/item/iv_glucose.png` | Body Control 1.0.0-alpha: `assets/bodycontrol/textures/item/oil_vial.png` (другой оттенок) | VKM | MIT |
| `textures/item/iv_amino_acids.png` | Body Control 1.0.0-alpha: `assets/bodycontrol/textures/item/oil_vial.png` (другой оттенок) | VKM | MIT |
| `textures/item/iv_lipids.png` | Body Control 1.0.0-alpha: `assets/bodycontrol/textures/item/emulsion_vial.png` (другой оттенок) | VKM | MIT |
| `textures/item/iv_vitamins.png` | Body Control 1.0.0-alpha: `assets/bodycontrol/textures/item/oil_vial.png` (другой оттенок) | VKM | MIT |
| `textures/item/surgical_gloves.png` | Body Control 1.0.0-alpha: `assets/bodycontrol/textures/item/gloves.png` (перекрашено) | VKM | MIT |
| `textures/item/organ.png` | Body Control 1.0.0-alpha: `assets/bodycontrol/textures/item/donor_heart.png` | VKM | MIT |
| `textures/item/lr_ai2.png` | LesRaisins Tactical Equipments 0.4.3: `assets/lrtactical/textures/consumable/slot/ai2.png` | LesRaisins Studio | GPL-3.0 |
| `textures/item/lr_cms.png` | LesRaisins Tactical Equipments 0.4.3: `assets/lrtactical/textures/consumable/slot/cms.png` | LesRaisins Studio | GPL-3.0 |
| `textures/item/lr_surv12.png` | LesRaisins Tactical Equipments 0.4.3: `assets/lrtactical/textures/consumable/slot/surv12.png` | LesRaisins Studio | GPL-3.0 |
| `textures/item/lr_goldenstar.png` | LesRaisins Tactical Equipments 0.4.3: `assets/lrtactical/textures/consumable/slot/goldenstar.png` | LesRaisins Studio | GPL-3.0 |
| `textures/item/lr_vaseline.png` | LesRaisins Tactical Equipments 0.4.3: `assets/lrtactical/textures/consumable/slot/vaseline.png` | LesRaisins Studio | GPL-3.0 |
| `textures/item/lr_ibuprofen.png` | LesRaisins Tactical Equipments 0.4.3: `assets/lrtactical/textures/consumable/slot/ibuprofen.png` | LesRaisins Studio | GPL-3.0 |
| `textures/item/lr_amoxycillin.png` | LesRaisins Tactical Equipments 0.4.3: `assets/lrtactical/textures/consumable/slot/amoxycillin.png` | LesRaisins Studio | GPL-3.0 |
| `textures/item/organ_heart.png` | Body Control 1.0.0-alpha: `assets/bodycontrol/textures/item/donor_heart.png` | VKM | MIT |
| `textures/item/organ_lungs.png` | Body Control 1.0.0-alpha: `assets/bodycontrol/textures/item/donor_lungs.png` | VKM | MIT |
| `textures/item/organ_liver.png` | Body Control 1.0.0-alpha: `assets/bodycontrol/textures/item/donor_liver.png` | VKM | MIT |
| `textures/item/organ_kidneys.png` | Body Control 1.0.0-alpha: `assets/bodycontrol/textures/item/donor_kidneys.png` | VKM | MIT |
| `textures/item/organ_spleen.png` | Body Control 1.0.0-alpha: `assets/bodycontrol/textures/item/donor_spleen.png` | VKM | MIT |
| `textures/item/organ_brain.png` | Body Control 1.0.0-alpha: `assets/bodycontrol/textures/item/donor_brain.png` | VKM | MIT |
| `textures/item/organ_spoiled.png` | Body Control 1.0.0-alpha: `assets/bodycontrol/textures/item/spoiled_organ.png` | VKM | MIT |
| `textures/item/organ_stomach.png` | Body Control 1.0.0-alpha: `assets/bodycontrol/textures/item/donor_stomach.png` | VKM | MIT |
| `textures/item/organ_pancreas.png` | Body Control 1.0.0-alpha: `assets/bodycontrol/textures/item/donor_pancreas.png` | VKM | MIT |
| `textures/gui/medical_pouch.png` | Tactical Medicine 1.1.0: `assets/tacmed/textures/gui/ifak_pouch.png` | Lector | MIT |
| `textures/gui/first_aid_kit.png` | Tactical Medicine 1.1.0: `assets/tacmed/textures/gui/paramedic_backpack.png` | Lector | MIT |
| `textures/gui/surgery/blood.png` | Body Control 1.0.0-alpha: `assets/bodycontrol/textures/gui/surgery_blood.png` | VKM | MIT |
| `textures/gui/surgery/bone.png` | Body Control 1.0.0-alpha: `assets/bodycontrol/textures/gui/surgery_bone.png` | VKM | MIT |
| `textures/gui/surgery/cavity.png` | Body Control 1.0.0-alpha: `assets/bodycontrol/textures/gui/surgery_cavity.png` | VKM | MIT |
| `textures/gui/surgery/drape.png` | Body Control 1.0.0-alpha: `assets/bodycontrol/textures/gui/surgery_drape.png` | VKM | MIT |
| `textures/gui/surgery/fat.png` | Body Control 1.0.0-alpha: `assets/bodycontrol/textures/gui/surgery_fat.png` | VKM | MIT |
| `textures/gui/surgery/muscle.png` | Body Control 1.0.0-alpha: `assets/bodycontrol/textures/gui/surgery_muscle.png` | VKM | MIT |
| `textures/gui/surgery/organs.png` | Body Control 1.0.0-alpha: `assets/bodycontrol/textures/gui/surgery_organs.png` | VKM | MIT |
| `textures/gui/surgery/skin.png` | Body Control 1.0.0-alpha: `assets/bodycontrol/textures/gui/surgery_skin.png` | VKM | MIT |
| `textures/gui/surgery/tools.png` | Body Control 1.0.0-alpha: `assets/bodycontrol/textures/gui/surgery_tools.png` | VKM | MIT |
| `rpgeo/bandage.geo.json` | Health & Disease 1.4.2: `assets/health_and_disease/geo/bengdai.geo.json` | JEDIGD | MIT |
| `textures/geo/bandage.png` | Health & Disease 1.4.2: `assets/health_and_disease/textures/item/bengdai.png` | JEDIGD | MIT |
| `rpgeo/bandage.anim.json` | Health & Disease 1.4.2: `assets/health_and_disease/animations/bengdai.animation.json` | JEDIGD | MIT |
| `rpgeo/splint.geo.json` | Health & Disease 1.4.2: `assets/health_and_disease/geo/bonefix.geo.json` | JEDIGD | MIT |
| `textures/geo/splint.png` | Health & Disease 1.4.2: `assets/health_and_disease/textures/item/bonefix.png` (другой оттенок) | JEDIGD | MIT |
| `rpgeo/splint.anim.json` | Health & Disease 1.4.2: `assets/health_and_disease/animations/bonefix.animation.json` | JEDIGD | MIT |
| `rpgeo/ibuprofen.geo.json` | Health & Disease 1.4.2: `assets/health_and_disease/geo/bottle.geo.json` | JEDIGD | MIT |
| `textures/geo/ibuprofen.png` | Health & Disease 1.4.2: `assets/health_and_disease/textures/item/bottle7.png` | JEDIGD | MIT |
| `rpgeo/ibuprofen.anim.json` | Health & Disease 1.4.2: `assets/health_and_disease/animations/bottle.animation.json` | JEDIGD | MIT |
| `rpgeo/tramadol.geo.json` | Health & Disease 1.4.2: `assets/health_and_disease/geo/bottle.geo.json` | JEDIGD | MIT |
| `textures/geo/tramadol.png` | Health & Disease 1.4.2: `assets/health_and_disease/textures/item/bottle2.png` | JEDIGD | MIT |
| `rpgeo/tramadol.anim.json` | Health & Disease 1.4.2: `assets/health_and_disease/animations/bottle.animation.json` | JEDIGD | MIT |
| `rpgeo/paracetamol.geo.json` | Health & Disease 1.4.2: `assets/health_and_disease/geo/bottle.geo.json` | JEDIGD | MIT |
| `textures/geo/paracetamol.png` | Health & Disease 1.4.2: `assets/health_and_disease/textures/item/bottle4.png` | JEDIGD | MIT |
| `rpgeo/paracetamol.anim.json` | Health & Disease 1.4.2: `assets/health_and_disease/animations/bottle.animation.json` | JEDIGD | MIT |
| `rpgeo/amoxicillin.geo.json` | Health & Disease 1.4.2: `assets/health_and_disease/geo/bottle.geo.json` | JEDIGD | MIT |
| `textures/geo/amoxicillin.png` | Health & Disease 1.4.2: `assets/health_and_disease/textures/item/bottle6.png` | JEDIGD | MIT |
| `rpgeo/amoxicillin.anim.json` | Health & Disease 1.4.2: `assets/health_and_disease/animations/bottle.animation.json` | JEDIGD | MIT |
| `rpgeo/glucose_tablets.geo.json` | Health & Disease 1.4.2: `assets/health_and_disease/geo/bottle.geo.json` | JEDIGD | MIT |
| `textures/geo/glucose_tablets.png` | Health & Disease 1.4.2: `assets/health_and_disease/textures/item/bottle5.png` | JEDIGD | MIT |
| `rpgeo/glucose_tablets.anim.json` | Health & Disease 1.4.2: `assets/health_and_disease/animations/bottle.animation.json` | JEDIGD | MIT |
| `rpgeo/syringe.geo.json` | Health & Disease 1.4.2: `assets/health_and_disease/geo/inject.geo.json` | JEDIGD | MIT |
| `textures/geo/syringe.png` | Health & Disease 1.4.2: `assets/health_and_disease/textures/item/broad-spectrum_antibiotics.png` (другой цвет жидкости) | JEDIGD | MIT |
| `rpgeo/syringe.anim.json` | Health & Disease 1.4.2: `assets/health_and_disease/animations/inject.animation.json` | JEDIGD | MIT |
| `rpgeo/filled_syringe.geo.json` | Health & Disease 1.4.2: `assets/health_and_disease/geo/inject.geo.json` | JEDIGD | MIT |
| `textures/geo/filled_syringe.png` | Health & Disease 1.4.2: `assets/health_and_disease/textures/item/broad-spectrum_antibiotics.png` (другой цвет жидкости) | JEDIGD | MIT |
| `rpgeo/filled_syringe.anim.json` | Health & Disease 1.4.2: `assets/health_and_disease/animations/inject.animation.json` | JEDIGD | MIT |
| `rpgeo/blood_draw_syringe.geo.json` | Health & Disease 1.4.2: `assets/health_and_disease/geo/inject.geo.json` | JEDIGD | MIT |
| `textures/geo/blood_draw_syringe.png` | Health & Disease 1.4.2: `assets/health_and_disease/textures/item/broad-spectrum_antibiotics.png` (другой цвет жидкости) | JEDIGD | MIT |
| `rpgeo/blood_draw_syringe.anim.json` | Health & Disease 1.4.2: `assets/health_and_disease/animations/inject.animation.json` | JEDIGD | MIT |
| `rpgeo/adrenaline.geo.json` | Health & Disease 1.4.2: `assets/health_and_disease/geo/einject.geo.json` | JEDIGD | MIT |
| `textures/geo/adrenaline.png` | Health & Disease 1.4.2: `assets/health_and_disease/textures/item/einject.png` | JEDIGD | MIT |
| `rpgeo/adrenaline.anim.json` | Health & Disease 1.4.2: `assets/health_and_disease/animations/einject.animation.json` | JEDIGD | MIT |
| `rpgeo/txa.geo.json` | Health & Disease 1.4.2: `assets/health_and_disease/geo/einject.geo.json` | JEDIGD | MIT |
| `textures/geo/txa.png` | Health & Disease 1.4.2: `assets/health_and_disease/textures/item/einject.png` | JEDIGD | MIT |
| `rpgeo/txa.anim.json` | Health & Disease 1.4.2: `assets/health_and_disease/animations/einject.animation.json` | JEDIGD | MIT |
| `rpgeo/ketorolac.geo.json` | Health & Disease 1.4.2: `assets/health_and_disease/geo/einject.geo.json` | JEDIGD | MIT |
| `textures/geo/ketorolac.png` | Health & Disease 1.4.2: `assets/health_and_disease/textures/item/einject.png` | JEDIGD | MIT |
| `rpgeo/ketorolac.anim.json` | Health & Disease 1.4.2: `assets/health_and_disease/animations/einject.animation.json` | JEDIGD | MIT |
| `rpgeo/naloxone.geo.json` | Health & Disease 1.4.2: `assets/health_and_disease/geo/einject.geo.json` | JEDIGD | MIT |
| `textures/geo/naloxone.png` | Health & Disease 1.4.2: `assets/health_and_disease/textures/item/einject.png` | JEDIGD | MIT |
| `rpgeo/naloxone.anim.json` | Health & Disease 1.4.2: `assets/health_and_disease/animations/einject.animation.json` | JEDIGD | MIT |
| `rpgeo/diazepam.geo.json` | Health & Disease 1.4.2: `assets/health_and_disease/geo/einject.geo.json` | JEDIGD | MIT |
| `textures/geo/diazepam.png` | Health & Disease 1.4.2: `assets/health_and_disease/textures/item/einject.png` | JEDIGD | MIT |
| `rpgeo/diazepam.anim.json` | Health & Disease 1.4.2: `assets/health_and_disease/animations/einject.animation.json` | JEDIGD | MIT |
| `rpgeo/atropine.geo.json` | Health & Disease 1.4.2: `assets/health_and_disease/geo/einject.geo.json` | JEDIGD | MIT |
| `textures/geo/atropine.png` | Health & Disease 1.4.2: `assets/health_and_disease/textures/item/einject.png` | JEDIGD | MIT |
| `rpgeo/atropine.anim.json` | Health & Disease 1.4.2: `assets/health_and_disease/animations/einject.animation.json` | JEDIGD | MIT |
| `rpgeo/morphine.geo.json` | Health & Disease 1.4.2: `assets/health_and_disease/geo/einject.geo.json` | JEDIGD | MIT |
| `textures/geo/morphine.png` | Health & Disease 1.4.2: `assets/health_and_disease/textures/item/einject.png` | JEDIGD | MIT |
| `rpgeo/morphine.anim.json` | Health & Disease 1.4.2: `assets/health_and_disease/animations/einject.animation.json` | JEDIGD | MIT |
| `rpgeo/insulin.geo.json` | Health & Disease 1.4.2: `assets/health_and_disease/geo/einject.geo.json` | JEDIGD | MIT |
| `textures/geo/insulin.png` | Health & Disease 1.4.2: `assets/health_and_disease/textures/item/einject.png` | JEDIGD | MIT |
| `rpgeo/insulin.anim.json` | Health & Disease 1.4.2: `assets/health_and_disease/animations/einject.animation.json` | JEDIGD | MIT |
| `rpgeo/used_pen.geo.json` | Health & Disease 1.4.2: `assets/health_and_disease/geo/einject.geo.json` | JEDIGD | MIT |
| `textures/geo/used_pen.png` | Health & Disease 1.4.2: `assets/health_and_disease/textures/item/einject.png` | JEDIGD | MIT |
| `rpgeo/used_pen.anim.json` | Health & Disease 1.4.2: `assets/health_and_disease/animations/einject.animation.json` | JEDIGD | MIT |
| `rpgeo/dirty_syringe.geo.json` | Health & Disease 1.4.2: `assets/health_and_disease/geo/inject.geo.json` | JEDIGD | MIT |
| `textures/geo/dirty_syringe.png` | Health & Disease 1.4.2: `assets/health_and_disease/textures/item/broad-spectrum_antibiotics.png` | JEDIGD | MIT |
| `rpgeo/dirty_syringe.anim.json` | Health & Disease 1.4.2: `assets/health_and_disease/animations/inject.animation.json` | JEDIGD | MIT |
| `rpgeo/first_aid_kit.geo.json` | LesRaisins Tactical Equipments 0.4.3: `assets/lrtactical/geo_models/consumable/carfak_geo.json` | LesRaisins Studio | GPL-3.0 |
| `textures/geo/first_aid_kit.png` | LesRaisins Tactical Equipments 0.4.3: `assets/lrtactical/textures/consumable/carfak_uv.png` | LesRaisins Studio | GPL-3.0 |
| `rpgeo/first_aid_kit.anim.json` | LesRaisins Tactical Equipments 0.4.3: `assets/lrtactical/animations/consumable/carfak.animation.json` | LesRaisins Studio | GPL-3.0 |
| `rpgeo/blood_bag.geo.json` | LesRaisins Tactical Equipments 0.4.3: `assets/lrtactical/geo_models/consumable/blood_pack_geo.json` | LesRaisins Studio | GPL-3.0 |
| `textures/geo/blood_bag.png` | LesRaisins Tactical Equipments 0.4.3: `assets/lrtactical/textures/consumable/blood_pack_uv.png` | LesRaisins Studio | GPL-3.0 |
| `rpgeo/blood_bag.anim.json` | LesRaisins Tactical Equipments 0.4.3: `assets/lrtactical/animations/consumable/blood_pack.animation.json` | LesRaisins Studio | GPL-3.0 |
| `rpgeo/saline.geo.json` | LesRaisins Tactical Equipments 0.4.3: `assets/lrtactical/geo_models/consumable/blood_pack_geo.json` | LesRaisins Studio | GPL-3.0 |
| `textures/geo/saline.png` | LesRaisins Tactical Equipments 0.4.3: `assets/lrtactical/textures/consumable/blood_pack_uv.png` | LesRaisins Studio | GPL-3.0 |
| `rpgeo/saline.anim.json` | LesRaisins Tactical Equipments 0.4.3: `assets/lrtactical/animations/consumable/blood_pack.animation.json` | LesRaisins Studio | GPL-3.0 |
| `rpgeo/empty_blood_bag.geo.json` | LesRaisins Tactical Equipments 0.4.3: `assets/lrtactical/geo_models/consumable/blood_pack_geo.json` | LesRaisins Studio | GPL-3.0 |
| `textures/geo/empty_blood_bag.png` | LesRaisins Tactical Equipments 0.4.3: `assets/lrtactical/textures/consumable/blood_pack_uv.png` | LesRaisins Studio | GPL-3.0 |
| `rpgeo/empty_blood_bag.anim.json` | LesRaisins Tactical Equipments 0.4.3: `assets/lrtactical/animations/consumable/blood_pack.animation.json` | LesRaisins Studio | GPL-3.0 |
| `rpgeo/lr_ai2.geo.json` | LesRaisins Tactical Equipments 0.4.3: `assets/lrtactical/geo_models/consumable/ai2_geo.json` | LesRaisins Studio | GPL-3.0 |
| `textures/geo/lr_ai2.png` | LesRaisins Tactical Equipments 0.4.3: `assets/lrtactical/textures/consumable/ai2_uv.png` | LesRaisins Studio | GPL-3.0 |
| `rpgeo/lr_ai2.anim.json` | LesRaisins Tactical Equipments 0.4.3: `assets/lrtactical/animations/consumable/ai2.animation.json` | LesRaisins Studio | GPL-3.0 |
| `rpgeo/lr_cms.geo.json` | LesRaisins Tactical Equipments 0.4.3: `assets/lrtactical/geo_models/consumable/cms_geo.json` | LesRaisins Studio | GPL-3.0 |
| `textures/geo/lr_cms.png` | LesRaisins Tactical Equipments 0.4.3: `assets/lrtactical/textures/consumable/cms_uv.png` | LesRaisins Studio | GPL-3.0 |
| `rpgeo/lr_cms.anim.json` | LesRaisins Tactical Equipments 0.4.3: `assets/lrtactical/animations/consumable/cms.animation.json` | LesRaisins Studio | GPL-3.0 |
| `rpgeo/lr_surv12.geo.json` | LesRaisins Tactical Equipments 0.4.3: `assets/lrtactical/geo_models/consumable/surv12_geo.json` | LesRaisins Studio | GPL-3.0 |
| `textures/geo/lr_surv12.png` | LesRaisins Tactical Equipments 0.4.3: `assets/lrtactical/textures/consumable/surv12_uv.png` | LesRaisins Studio | GPL-3.0 |
| `rpgeo/lr_surv12.anim.json` | LesRaisins Tactical Equipments 0.4.3: `assets/lrtactical/animations/consumable/surv12.animation.json` | LesRaisins Studio | GPL-3.0 |
| `rpgeo/lr_goldenstar.geo.json` | LesRaisins Tactical Equipments 0.4.3: `assets/lrtactical/geo_models/consumable/goldenstar_geo.json` | LesRaisins Studio | GPL-3.0 |
| `textures/geo/lr_goldenstar.png` | LesRaisins Tactical Equipments 0.4.3: `assets/lrtactical/textures/consumable/goldenstar_uv.png` | LesRaisins Studio | GPL-3.0 |
| `rpgeo/lr_goldenstar.anim.json` | LesRaisins Tactical Equipments 0.4.3: `assets/lrtactical/animations/consumable/goldenstar.animation.json` | LesRaisins Studio | GPL-3.0 |
| `rpgeo/lr_vaseline.geo.json` | LesRaisins Tactical Equipments 0.4.3: `assets/lrtactical/geo_models/consumable/vaseline_geo.json` | LesRaisins Studio | GPL-3.0 |
| `textures/geo/lr_vaseline.png` | LesRaisins Tactical Equipments 0.4.3: `assets/lrtactical/textures/consumable/vaseline_uv.png` | LesRaisins Studio | GPL-3.0 |
| `rpgeo/lr_vaseline.anim.json` | LesRaisins Tactical Equipments 0.4.3: `assets/lrtactical/animations/consumable/vaseline.animation.json` | LesRaisins Studio | GPL-3.0 |
| `rpgeo/lr_ibuprofen.geo.json` | LesRaisins Tactical Equipments 0.4.3: `assets/lrtactical/geo_models/consumable/ibuprofen_geo.json` | LesRaisins Studio | GPL-3.0 |
| `textures/geo/lr_ibuprofen.png` | LesRaisins Tactical Equipments 0.4.3: `assets/lrtactical/textures/consumable/ibuprofen_uv.png` | LesRaisins Studio | GPL-3.0 |
| `rpgeo/lr_ibuprofen.anim.json` | LesRaisins Tactical Equipments 0.4.3: `assets/lrtactical/animations/consumable/ibuprofen.animation.json` | LesRaisins Studio | GPL-3.0 |
| `rpgeo/lr_amoxycillin.geo.json` | LesRaisins Tactical Equipments 0.4.3: `assets/lrtactical/geo_models/consumable/amoxycillin_geo.json` | LesRaisins Studio | GPL-3.0 |
| `textures/geo/lr_amoxycillin.png` | LesRaisins Tactical Equipments 0.4.3: `assets/lrtactical/textures/consumable/amoxycillin_uv.png` | LesRaisins Studio | GPL-3.0 |
| `rpgeo/lr_amoxycillin.anim.json` | LesRaisins Tactical Equipments 0.4.3: `assets/lrtactical/animations/consumable/amoxycillin.animation.json` | LesRaisins Studio | GPL-3.0 |
| `textures/item/organ_heart.png` | Body Control 1.0.0-alpha: `assets/bodycontrol/textures/gui/surgery_organs.png` (спрайт сцены операции, 32×32) | VKM | MIT |
| `textures/item/organ_lungs.png` | Body Control 1.0.0-alpha: `assets/bodycontrol/textures/gui/surgery_organs.png` (спрайт сцены операции, 32×32) | VKM | MIT |
| `textures/item/organ_stomach.png` | Body Control 1.0.0-alpha: `assets/bodycontrol/textures/gui/surgery_organs.png` (спрайт сцены операции, 32×32) | VKM | MIT |
| `textures/item/organ_liver.png` | Body Control 1.0.0-alpha: `assets/bodycontrol/textures/gui/surgery_organs.png` (спрайт сцены операции, 32×32) | VKM | MIT |
| `textures/item/organ_kidneys.png` | Body Control 1.0.0-alpha: `assets/bodycontrol/textures/gui/surgery_organs.png` (спрайт сцены операции, 32×32) | VKM | MIT |
| `textures/item/organ_pancreas.png` | Body Control 1.0.0-alpha: `assets/bodycontrol/textures/gui/surgery_organs.png` (спрайт сцены операции, 32×32) | VKM | MIT |
| `textures/item/organ_brain.png` | Body Control 1.0.0-alpha: `assets/bodycontrol/textures/gui/surgery_organs.png` (спрайт сцены операции, 32×32) | VKM | MIT |
| `textures/item/organ_spleen.png` | Body Control 1.0.0-alpha: `assets/bodycontrol/textures/gui/surgery_organs.png` (спрайт сцены операции, 32×32) | VKM | MIT |
<!-- item_art:end -->

<!-- iv_stand:begin -->
## Стойка капельницы (`scripts/iv_stand_art.py`)

| Файл в моде (`assets/rpmedicine/…`) | Откуда | Автор | Лицензия |
|---|---|---|---|
| `models/block/iv_stand.json`, `textures/block/iv_stand.png` | Industrial Hellscape 0.0.1: `iv_dripstand` (без пакетов) | YellowUboat | MIT |
| `models/block/iv_bag_*.json`, `textures/block/iv_bag_*.png` | Industrial Hellscape 0.0.1: пакеты `iv_dripstand` (перекрашено) | YellowUboat | MIT |
<!-- iv_stand:end -->

<!-- hospital:begin -->
## Мебель госпиталя (`scripts/hospital_art.py`)

| Файл в моде (`assets/rpmedicine/…`) | Откуда | Автор | Лицензия |
|---|---|---|---|
| `models/block/{hospital_bed,operating_table,vitals_monitor}_*.json`, `textures/block/…` | Industrial Hellscape 0.0.1: `medical_bed`, `operating_table`, `vitals_monitor` | YellowUboat | MIT |
| `rpgeo/{medicine_cabinet,medicine_crate,sterilizer,lab_table}.*`, `textures/geo/…` | Health & Disease 1.4.2: `medibox`, `collisionbox`, `store`, `scan` | JEDIGD | MIT |
| `models/block/thermostat_*.json`, `textures/block/thermostat.png` | Health & Disease 1.4.2: `tube*` | JEDIGD | MIT |
| `textures/gui/thermostat.png` | Health & Disease 1.4.2: `textures/screens/tube.png` (окно TubeScreen) | JEDIGD | MIT |
<!-- hospital:end -->

<!-- item_models:begin -->
## Модели предметов по замечаниям 09.10 (`scripts/item_models.py`)

| Файл в моде (`assets/rpmedicine/…`) | Откуда | Автор | Лицензия |
|---|---|---|---|
| `textures/item/first_aid_kit.png` | LesRaisins Tactical Equipments 0.4.3: `textures/consumable/slot/carfak.png` (уменьшено) | LesRaisins Studio | GPL-3.0 |
| `textures/item/m/bandage_0.png` | Survivor's Arsenal: Essentials 1.0.0: `textures/item/bandage.png` | ogaba, titammods | All Rights Reserved |
| `models/item/bandage.json` | Survivor's Arsenal: Essentials 1.0.0: `models/item/bandage.json` | ogaba, titammods | All Rights Reserved |
| `textures/item/m/pressure_dressing_0.png` | Survivor's Arsenal: Essentials 1.0.0: `textures/item/bandage.png` (белое -> зелёное) | ogaba, titammods | All Rights Reserved |
| `models/item/pressure_dressing.json` | Survivor's Arsenal: Essentials 1.0.0: `models/item/bandage.json` (белое -> зелёное) | ogaba, titammods | All Rights Reserved |
| `rpgeo/stabilization_kit.geo.json` | своя модель `rpgeo/lr_vaseline.geo.json` (синее -> красное, крупнее) | — | — |
| `rpgeo/antibiotic_ointment.geo.json` | своя модель `rpgeo/lr_vaseline.geo.json` (синее -> жёлтое) | — | — |
| `rpgeo/warming_ointment.geo.json` | своя модель `rpgeo/lr_vaseline.geo.json` (кости и анимация; текстура своя) | — | — |
| `rpgeo/suture_kit.geo.json` | своя модель `rpgeo/lr_ai2.geo.json` (жёлтое -> серое, шире) | — | — |
| `rpgeo/antiseptic.geo.json` | своя модель `rpgeo/amoxicillin.geo.json` (полоса бледно-голубая, площе) | — | — |
| `rpgeo/chlorhexidine_hands.geo.json` | своя модель `rpgeo/amoxicillin.geo.json` (полоса своего цвета) | — | — |
| `rpgeo/chlorhexidine_skin.geo.json` | своя модель `rpgeo/amoxicillin.geo.json` (полоса своего цвета) | — | — |
| `rpgeo/chlorhexidine_concentrate.geo.json` | своя модель `rpgeo/amoxicillin.geo.json` (полоса своего цвета) | — | — |
| `rpgeo/glucose_tablets.geo.json` | своя модель `rpgeo/amoxicillin.geo.json` (полоса жёлтая) | — | — |
| `rpgeo/decompression_needle.geo.json` | своя модель `rpgeo/naloxone.geo.json` (ярко-оранжевая) | — | — |
| `rpgeo/cyclosporine.geo.json` | своя модель `rpgeo/naloxone.geo.json` (тёмно-зелёная) | — | — |
| `rpgeo/used_iv_bag.geo.json` | своя модель `rpgeo/empty_blood_bag.geo.json` (чуть мутнее) | — | — |
| `textures/item/m/ammonia_0.png` | Survivor's Arsenal: Essentials 1.0.0: `textures/item/peanut_butter.png` (этикетка закрашена) | ogaba, titammods | All Rights Reserved |
| `models/item/ammonia.json` | Survivor's Arsenal: Essentials 1.0.0: `models/item/peanut_butter.json` (этикетка закрашена) | ogaba, titammods | All Rights Reserved |
| `textures/item/m/vascular_suture_0.png` | Survivor's Arsenal 1.1.7: `textures/item/polyester_thread.png` | ogabasferr | All Rights Reserved |
| `models/item/vascular_suture.json` | Survivor's Arsenal 1.1.7: `models/item/polyester_thread.json` | ogabasferr | All Rights Reserved |
| `textures/item/m/surgical_drill_0.png` | Survival Instinct 1.0.2: `textures/block/nailgun.png` | tohir | AFL-3.0 |
| `textures/item/m/surgical_drill_1.png` | Survival Instinct 1.0.2: `textures/item/nails_box.png` | tohir | AFL-3.0 |
| `models/item/surgical_drill.json` | Survival Instinct 1.0.2: `models/item/nailgun.json` | tohir | AFL-3.0 |
| `textures/item/m/bone_saw_0.png` | Marbled's Melees 1.0.0: `textures/item/bone_saw.png` | MarbledNull | All Rights Reserved |
| `models/item/bone_saw.json` | Marbled's Melees 1.0.0: `models/item/bone_saw.json` | MarbledNull | All Rights Reserved |
| `textures/item/m/organ_container_0.png` | MrCrayfish's Refurbished Furniture 1.0.20: `textures/block/light_blue_particle.png` | MrCrayfish | MIT |
| `textures/item/m/organ_container_1.png` | MrCrayfish's Refurbished Furniture 1.0.20: `textures/block/light_blue_cooler.png` | MrCrayfish | MIT |
| `models/item/organ_container.json` | MrCrayfish's Refurbished Furniture 1.0.20: `models/item/light_blue_cooler.json` | MrCrayfish | MIT |
| `textures/item/m/osteosynthesis_kit_0.png` | SA Lib 1.0.1: `textures/item/box_of_screws.png` (голубая, с наклейкой) | ogaba, titammods | All Rights Reserved |
| `models/item/osteosynthesis_kit.json` | SA Lib 1.0.1: `models/item/box_of_screws.json` (голубая, с наклейкой) | ogaba, titammods | All Rights Reserved |
| `textures/item/m/lidocaine_0.png` | Survivor's Arsenal: Essentials 1.0.0: `textures/item/pineapple_juice_bottle.png` (однотонная этикетка, своя жидкость) | ogaba, titammods | All Rights Reserved |
| `models/item/lidocaine.json` | Survivor's Arsenal: Essentials 1.0.0: `models/item/pineapple_juice_bottle.json` (однотонная этикетка, своя жидкость) | ogaba, titammods | All Rights Reserved |
| `textures/item/m/ketamine_0.png` | Survivor's Arsenal: Essentials 1.0.0: `textures/item/pineapple_juice_bottle.png` (однотонная этикетка, своя жидкость) | ogaba, titammods | All Rights Reserved |
| `models/item/ketamine.json` | Survivor's Arsenal: Essentials 1.0.0: `models/item/pineapple_juice_bottle.json` (однотонная этикетка, своя жидкость) | ogaba, titammods | All Rights Reserved |
| `textures/item/m/propofol_0.png` | Survivor's Arsenal: Essentials 1.0.0: `textures/item/pineapple_juice_bottle.png` (однотонная этикетка, своя жидкость) | ogaba, titammods | All Rights Reserved |
| `models/item/propofol.json` | Survivor's Arsenal: Essentials 1.0.0: `models/item/pineapple_juice_bottle.json` (однотонная этикетка, своя жидкость) | ogaba, titammods | All Rights Reserved |
| `textures/item/m/norepinephrine_0.png` | Survivor's Arsenal: Essentials 1.0.0: `textures/item/pineapple_juice_bottle.png` (однотонная этикетка, своя жидкость) | ogaba, titammods | All Rights Reserved |
| `models/item/norepinephrine.json` | Survivor's Arsenal: Essentials 1.0.0: `models/item/pineapple_juice_bottle.json` (однотонная этикетка, своя жидкость) | ogaba, titammods | All Rights Reserved |
| `textures/item/m/iv_glucose_0.png` | Survivor's Arsenal: Essentials 1.0.0: `textures/item/pineapple_juice_bottle.png` (однотонная этикетка, своя жидкость) | ogaba, titammods | All Rights Reserved |
| `models/item/iv_glucose.json` | Survivor's Arsenal: Essentials 1.0.0: `models/item/pineapple_juice_bottle.json` (однотонная этикетка, своя жидкость) | ogaba, titammods | All Rights Reserved |
| `textures/item/m/iv_amino_acids_0.png` | Survivor's Arsenal: Essentials 1.0.0: `textures/item/pineapple_juice_bottle.png` (однотонная этикетка, своя жидкость) | ogaba, titammods | All Rights Reserved |
| `models/item/iv_amino_acids.json` | Survivor's Arsenal: Essentials 1.0.0: `models/item/pineapple_juice_bottle.json` (однотонная этикетка, своя жидкость) | ogaba, titammods | All Rights Reserved |
| `textures/item/m/iv_lipids_0.png` | Survivor's Arsenal: Essentials 1.0.0: `textures/item/pineapple_juice_bottle.png` (однотонная этикетка, своя жидкость) | ogaba, titammods | All Rights Reserved |
| `models/item/iv_lipids.json` | Survivor's Arsenal: Essentials 1.0.0: `models/item/pineapple_juice_bottle.json` (однотонная этикетка, своя жидкость) | ogaba, titammods | All Rights Reserved |
| `textures/item/m/iv_vitamins_0.png` | Survivor's Arsenal: Essentials 1.0.0: `textures/item/pineapple_juice_bottle.png` (однотонная этикетка, своя жидкость) | ogaba, titammods | All Rights Reserved |
| `models/item/iv_vitamins.json` | Survivor's Arsenal: Essentials 1.0.0: `models/item/pineapple_juice_bottle.json` (однотонная этикетка, своя жидкость) | ogaba, titammods | All Rights Reserved |
| `rpgeo/scissors.geo.json` | LesRaisins Tactical Equipments 0.4.3: `geo_models/consumable/surv12_geo.json` (инструмент из набора) | LesRaisins Studio | GPL-3.0 |
| `rpgeo/hemostat.geo.json` | LesRaisins Tactical Equipments 0.4.3: `geo_models/consumable/surv12_geo.json` (инструмент из набора) | LesRaisins Studio | GPL-3.0 |
| `rpgeo/surgical_tweezers.geo.json` | LesRaisins Tactical Equipments 0.4.3: `geo_models/consumable/surv12_geo.json` (инструмент из набора) | LesRaisins Studio | GPL-3.0 |
| `rpgeo/scalpel.geo.json` | LesRaisins Tactical Equipments 0.4.3: `geo_models/consumable/surv12_geo.json` (инструмент из набора) | LesRaisins Studio | GPL-3.0 |
| `rpgeo/retractor.geo.json` | LesRaisins Tactical Equipments 0.4.3: `geo_models/consumable/surv12_geo.json` (инструмент из набора) | LesRaisins Studio | GPL-3.0 |
| `textures/item/m/hemoanalyzer.png` | Mekanism 10.4.16: `textures/item/portable_qio_dashboard.png` (экран перекрашен, объём) | Aidancbrady и др. | MIT |
| `textures/item/m/portable_scanner.png` | Mekanism 10.4.16: `textures/item/seismic_reader.png` (кардиограмма на экране, объём) | Aidancbrady и др. | MIT |
| `rpgeo/test_tube.geo.json` | Health & Disease 1.4.2: `geo/oral.geo.json` | JEDIGD | MIT |
| `textures/geo/test_tube.png` | Health & Disease 1.4.2: `textures/item/oral.png` (крышка и содержимое перекрашены) | JEDIGD | MIT |
| `rpgeo/blood_sample.geo.json` | Health & Disease 1.4.2: `geo/oral.geo.json` | JEDIGD | MIT |
| `textures/geo/blood_sample.png` | Health & Disease 1.4.2: `textures/item/oral.png` (крышка и содержимое перекрашены) | JEDIGD | MIT |
| `rpgeo/dirty_test_tube.geo.json` | Health & Disease 1.4.2: `geo/oral.geo.json` | JEDIGD | MIT |
| `textures/geo/dirty_test_tube.png` | Health & Disease 1.4.2: `textures/item/oral.png` (крышка и содержимое перекрашены) | JEDIGD | MIT |
| `textures/item/surgical_gloves.png` | Self Expression 2.22a: `textures/item/pierchatki_vora.png` (голубые) | Redynine | All Rights Reserved |
| `textures/item/m/stabilization_kit_0.png` | Survivor's Arsenal: Essentials 1.0.0: `textures/item/first_aid_kit.png` | ogaba, titammods | All Rights Reserved |
| `models/item/stabilization_kit.json` | Survivor's Arsenal: Essentials 1.0.0: `models/item/first_aid_kit.json` | ogaba, titammods | All Rights Reserved |
| `textures/item/m/pressure_dressing_0.png` | Survival Instinct 1.0.2: `textures/block/homemade_bandage.png` | tohir | AFL-3.0 |
| `textures/item/m/pressure_dressing_1.png` | Survival Instinct 1.0.2: `textures/item/bandage.png` | tohir | AFL-3.0 |
| `models/item/pressure_dressing.json` | Survival Instinct 1.0.2: `models/item/homemade_bandage.json` | tohir | AFL-3.0 |
| `rpgeo/painkillers.geo.json` | своя модель `rpgeo/lr_amoxycillin.geo.json` (блистер LR, меньше) | — | — |
| `textures/item/m/ceftriaxone_0.png` | Survivor's Arsenal: Essentials 1.0.0: `textures/item/pineapple_juice_bottle.png` (однотонная этикетка, своя жидкость) | ogaba, titammods | All Rights Reserved |
| `models/item/ceftriaxone.json` | Survivor's Arsenal: Essentials 1.0.0: `models/item/pineapple_juice_bottle.json` (однотонная этикетка, своя жидкость) | ogaba, titammods | All Rights Reserved |
| `rpgeo/haloperidol.geo.json` | своя модель `rpgeo/painkillers.geo.json` (пачка обезболивающего, янтарная этикетка) | — | — |
| `rpgeo/nitrazepam.geo.json` | своя модель `rpgeo/painkillers.geo.json` (пачка обезболивающего, зелёная этикетка) | — | — |
| `rpgeo/lr_amoxycillin.geo.json` | своя модель `rpgeo/painkillers.geo.json` (коробка обезболивающего, свои цвета, выше) | — | — |
| `rpgeo/stim_propitol.geo.json` | своя модель `rpgeo/naloxone.geo.json` (шприц-ручка, свой цвет и полоски) | — | — |
| `rpgeo/stim_st1.geo.json` | своя модель `rpgeo/naloxone.geo.json` (шприц-ручка, свой цвет и полоски) | — | — |
| `rpgeo/stim_st6.geo.json` | своя модель `rpgeo/naloxone.geo.json` (шприц-ручка, свой цвет и полоски) | — | — |
| `rpgeo/stim_sgustin.geo.json` | своя модель `rpgeo/naloxone.geo.json` (шприц-ручка, свой цвет и полоски) | — | — |
| `rpgeo/stim_agf1.geo.json` | своя модель `rpgeo/naloxone.geo.json` (шприц-ручка, свой цвет и полоски) | — | — |
| `rpgeo/stim_perftoran.geo.json` | своя модель `rpgeo/naloxone.geo.json` (шприц-ручка, свой цвет и полоски) | — | — |
| `rpgeo/stim_l1.geo.json` | своя модель `rpgeo/naloxone.geo.json` (шприц-ручка, свой цвет и полоски) | — | — |
| `rpgeo/stim_meldonium.geo.json` | своя модель `rpgeo/naloxone.geo.json` (шприц-ручка, свой цвет и полоски) | — | — |
| `rpgeo/stim_trimafen.geo.json` | своя модель `rpgeo/naloxone.geo.json` (шприц-ручка, свой цвет и полоски) | — | — |
| `rpgeo/stim_3b.geo.json` | своя модель `rpgeo/naloxone.geo.json` (шприц-ручка, свой цвет и полоски) | — | — |
| `rpgeo/stim_2a2.geo.json` | своя модель `rpgeo/naloxone.geo.json` (шприц-ручка, свой цвет и полоски) | — | — |
| `rpgeo/stim_mule.geo.json` | своя модель `rpgeo/naloxone.geo.json` (шприц-ручка, свой цвет и полоски) | — | — |
| `rpgeo/stim_p22.geo.json` | своя модель `rpgeo/naloxone.geo.json` (шприц-ручка, свой цвет и полоски) | — | — |
| `rpgeo/stim_p16.geo.json` | своя модель `rpgeo/naloxone.geo.json` (шприц-ручка, свой цвет и полоски) | — | — |
| `rpgeo/stim_regenerat.geo.json` | своя модель `rpgeo/naloxone.geo.json` (шприц-ручка, свой цвет и полоски) | — | — |
| `rpgeo/stim_st9.geo.json` | своя модель `rpgeo/naloxone.geo.json` (шприц-ручка, свой цвет и полоски) | — | — |
| `rpgeo/stim_st12.geo.json` | своя модель `rpgeo/naloxone.geo.json` (шприц-ручка, свой цвет и полоски) | — | — |
| `rpgeo/stim_obdolbos.geo.json` | своя модель `rpgeo/naloxone.geo.json` (шприц-ручка, свой цвет и полоски) | — | — |
<!-- item_models:end -->

### Кресло, каталка (27.10.2026, `scripts/cart_art.py`)
| Файл | Откуда | Автор | Лицензия |
|---|---|---|---|
| `models/entity/wheelchair.json`, `textures/block/wheelchair.png` | Doomsday Decoration 1.1.3: `models/custom/wheelchair.json`, `textures/block/wheelchair.png` | Administrator (MCreator) | не указана |
| `models/entity/stretcher.json`, `textures/block/stretcher.png` | Doomsday Decoration 1.1.3: `models/custom/stretcher.json`, `textures/block/stretcher.png` | Administrator (MCreator) | не указана |
| `models/entity/cargo_cart*.json`, `textures/block/cargo_cart.png` | Doomsday Decoration 1.1.3: `models/custom/dolly.json`, `textures/block/dolly.png` | Administrator (MCreator) | не указана |
| `models/entity/cargo_box_*.json`, `textures/block/cargo_box_open.png`, `cargo_box_closed.png` | Doomsday Decoration 1.1.3: `models/custom/carton2.json`, `carton.json`, `textures/block/carton2.png`, `carton.png` | Administrator (MCreator) | не указана |
| `sounds/cart_roll.ogg` | Let's Do API 1.2.15: `sounds/cart_moving.ogg` | Cristelknight, BaumeisterJO | LGPL-3.0 |
