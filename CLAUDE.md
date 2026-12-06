# RP Medicine

Тело и медицина для RP-сервера (`rpmedicine`): раны на пятнадцати частях тела, физиология, нокдаун и клиническая смерть, лечение, госпиталь, операции. Мод тела для всего семейства. Семейство RP/FL/S5, Forge 1.20.1, Java 17. Отвечать по-русски.

## Прежде чем что-то добавлять
1. `../_family/FAMILY_MAP.md`, раздел 3 «Куда это положить» — нет ли готового механизма в RP Core или другого мода для этой задачи.
2. `docs/MAP.md`, раздел 4 — рецепт для твоего случая и образец, с которого списать.
3. `docs/INDEX.md` — поиск по слову: нет ли уже такого класса, события, команды.

Новый класс, пакет, пакет сети, команда, ключ конфига или поле состояния — обнови `docs/MAP.md` в том же
коммите и пересоздай указатель: `python ../_family/tools/mapgen.py "RP Medicine (Health revork)"`.

## Нельзя
- Менять ключ данных `rpmedicine:medical`, имена полей в `capability/MedicalNbt`, id типов ран и действий лечения, ключи и границы `rpmedicine-server.toml` (имя ключа = имя поля `MedicalSettings`).
- Тянуть Minecraft или RP Core в пакет `core/`: ядро проверяется без игры.
- Менять порядок вызовов в `ModSetup.onLogin` и `onLogout`.
- Менять пакеты сети, не подняв `Network.PROTOCOL`.
- Править руками сгенерированные JSON в `src/main/resources` (их создают `scripts/gen_data.py`, `gen_lang.py`).
  Все тексты — в `scripts/texts.py` (ключ -> русский, английский), правила оформления — в его шапке.
  Превью текстов: тест `TextPreviewDump` + `python scripts/text_preview.py` -> `build/text_preview/data.json`.
- Копировать код TaCZ, Zero Contact, LSO (GPL): только их события и API. Вопрос лицензий автору не поднимать.
- Прямые импорты и отражение в другие моды семейства — только через RP Core (исключения: `../_family/links_allow.txt`).
- Push, выпуск сборки, правки живого сервера — только по прямому слову Алекса. Коммиты локальные.

## Команды
```
gradlew.bat build                                        # jar в build/libs
python ../_family/family.py verify --tests "RP Medicine (Health revork)"   # компиляция, связи, игровые тесты (57, плюс модульные `gradlew.bat test`)
```
JDK 17: `JAVA_HOME="C:/Program Files/Eclipse Adoptium/jdk-17.0.14.7-hotspot"`. Игровые тесты — один прогон в конце задачи.

## Где что
- `docs/MAP.md` — устройство, потоки работы, рецепты, данные, ловушки.
- `docs/INDEX.md` — указатель кода (создаёт скрипт, руками не править).
- `docs/10_design_final.md` — итоговый дизайн
- `docs/01_decisions.md` — решения
- `docs/datapack.md` — формат датапака
- `docs/testing_checklist.md` — что проверять руками
- `docs/CLAUDE_old.md` — запуск сервера и клиентов разработки, тестовая площадка, живой тест.
- Общие правила работы: `../_handover/06_how_to_work.md`.
