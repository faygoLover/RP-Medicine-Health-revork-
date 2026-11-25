# -*- coding: utf-8 -*-
# Собирает assets/rpmedicine/lang/ru_ru.json и en_us.json из scripts/texts.py (ключ: (ru, en)).
# Тексты правятся в texts.py; здесь только сборка и проверка правил оформления.
import json
import os
import re
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from texts import TEXTS  # noqa: E402

base = os.path.join(os.path.dirname(__file__), "..", "src", "main", "resources", "assets", "rpmedicine", "lang")

# Правила оформления (texts.py, шапка): предупреждаем, но не останавливаем сборку.
warn = []
for k, pair in TEXTS.items():
    for s in pair:
        if "—" in s or "–" in s:
            warn.append(f"{k}: длинное тире")
        if ";" in s:
            warn.append(f"{k}: точка с запятой")
    if (k.endswith(".desc") or ".info." in k) and any(s.rstrip().endswith(".") and not s.rstrip().endswith("..") for s in pair):
        warn.append(f"{k}: точка в конце описания")
    if len(re.findall(r"%(?:\d+\$)?[sd]", pair[0])) != len(re.findall(r"%(?:\d+\$)?[sd]", pair[1])):
        warn.append(f"{k}: разное число %s в русском и английском")
for w in warn:
    print("!", w)

for idx, name in ((0, "ru_ru"), (1, "en_us")):
    with open(os.path.join(base, name + ".json"), "w", encoding="utf-8") as f:
        json.dump({k: v[idx] for k, v in sorted(TEXTS.items())}, f, ensure_ascii=False, indent=2)
        f.write("\n")
print(len(TEXTS), "ключей")
