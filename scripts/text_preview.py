# -*- coding: utf-8 -*-
"""
Данные для превью текстов (артефакт «Тексты RP Medicine»): все строки ru/en, предметы (описание, строки по уровню,
нужный уровень, число использований), осмотр примерных пациентов по уровням (выгружает тест TextPreviewDump:
gradlew test --tests *TextPreviewDump*), справочник. Пишет build/text_preview/data.json.
"""
import glob
import json
import os
import re

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..")
RES = os.path.join(ROOT, "src", "main", "resources")
OUT = os.path.join(ROOT, "build", "text_preview")

lang = {n: json.load(open(os.path.join(RES, "assets/rpmedicine/lang", n + ".json"), encoding="utf-8")) for n in ("ru_ru", "en_us")}

# Нужный уровень — из правил предметов датапака.
levels = {}
for f in glob.glob(os.path.join(RES, "data/rpmedicine/rpmedicine/items/*.json")):
    d = json.load(open(f, encoding="utf-8"))
    item = d.get("item", "")
    if isinstance(item, str) and item.startswith("rpmedicine:"):
        levels[item.split(":")[1]] = d.get("min_level", 0)

for f in glob.glob(os.path.join(RES, "data/rpmedicine/rpmedicine/drugs/*.json")):
    d = json.load(open(f, encoding="utf-8"))
    for item in d.get("items", []):
        if item.startswith("rpmedicine:"):
            iid = item.split(":")[1]
            levels[iid] = max(levels.get(iid, 0), d.get("min_level", 0))

# Использования — прочность из ModItems (шприц-ручки и флаконы — в мл).
src = open(os.path.join(ROOT, "src/main/java/faygolover/rpmedicine/registry/ModItems.java"), encoding="utf-8").read()
uses = {m.group(1): int(m.group(2)) for m in re.finditer(r'tool\("([a-z0-9_]+)",[^;]*?durability\((\d+)\)', src)}
pens = {m.group(1): "pen" for m in re.finditer(r'\bpen\("([a-z0-9_]+)"\)', src)}
vials = {m.group(1): "vial" for m in re.finditer(r'\bvial\("([a-z0-9_]+)"\)', src)}

# Объём, мл на дозу и выбор объёма — таблица Dosing.java (pen(), fixedPen(), drugVial(), foodVial()).
dsrc = open(os.path.join(ROOT, "src/main/java/faygolover/rpmedicine/item/Dosing.java"), encoding="utf-8").read()
kinds = {m.group(1): (int(m.group(2)), float(m.group(3)), m.group(4) == "true")
         for m in re.finditer(r'private static Spec (\w+)\(\) \{\s*return new Spec\((\d+), ([\d.]+), (true|false)', dsrc)}
dosing = {m.group(1): kinds[m.group(2)] for m in re.finditer(r'Map\.entry\("([a-z0-9_]+)", (\w+)\(\)\)', dsrc)}

items = []
for k in sorted(lang["ru_ru"]):
    m = re.fullmatch(r"(item|block)\.rpmedicine\.([a-z0-9_]+)", k)
    if not m:
        continue
    iid = m.group(2)
    desc = f"item.rpmedicine.{iid}.desc"
    info = sorted((int(x.group(1)), int(x.group(2)), x.group(0)) for x in
                  (re.fullmatch(rf"item\.rpmedicine\.{iid}\.info\.(\d+)\.(\d+)", kk) for kk in lang["ru_ru"]) if x)
    if desc not in lang["ru_ru"] and not info:
        continue
    kind = pens.get(iid) or vials.get(iid)
    items.append({"id": iid, "name": k, "desc": desc if desc in lang["ru_ru"] else None,
                  "info": [[lv, key] for lv, _, key in info], "level": levels.get(iid, 0),
                  "uses": None if kind else uses.get(iid), "ml": dosing[iid][0] if kind and iid in dosing else None, "kind": kind,
                  "per70": dosing[iid][1] if iid in dosing and dosing[iid][2] and dosing[iid][1] > 1 else None,
                  "label": f"item.rpmedicine.{iid}.label" if f"item.rpmedicine.{iid}.label" in lang["ru_ru"] else None})

guide = {}
for code in ("ru_ru", "en_us"):
    base = os.path.join(RES, "assets/rpmedicine/patchouli_books/guide", code)
    cats = {}
    for f in sorted(glob.glob(os.path.join(base, "categories", "*.json"))):
        c = json.load(open(f, encoding="utf-8"))
        cats["rpmedicine:" + os.path.splitext(os.path.basename(f))[0]] = {"name": c.get("name", ""), "sort": c.get("sortnum", 0), "entries": []}
    for f in sorted(glob.glob(os.path.join(base, "entries", "*", "*.json"))):
        e = json.load(open(f, encoding="utf-8"))
        pages = [{"type": p.get("type", "").split(":")[-1], "title": p.get("title"), "item": p.get("item"), "text": p.get("text", "")}
                 for p in e.get("pages", [])]
        cats.setdefault(e.get("category"), {"name": e.get("category"), "sort": 99, "entries": []})["entries"].append(
            {"name": e.get("name", ""), "sort": e.get("sortnum", 0), "pages": pages})
    guide[code] = sorted(cats.values(), key=lambda c: c["sort"])
    for c in guide[code]:
        c["entries"].sort(key=lambda e: e["sort"])

exam_path = os.path.join(OUT, "exam.json")
exam = json.load(open(exam_path, encoding="utf-8")) if os.path.exists(exam_path) else None

os.makedirs(OUT, exist_ok=True)
with open(os.path.join(OUT, "data.json"), "w", encoding="utf-8") as f:
    json.dump({"lang": lang, "items": items, "exam": exam, "guide": guide}, f, ensure_ascii=False, separators=(",", ":"))
print(len(items), "предметов,", len(lang["ru_ru"]), "строк, осмотр:", "есть" if exam else "нет (запустите TextPreviewDump)")
