# Собирает index.html из template.html: пациенты, атлас тела, значки предметов и игровой шрифт.
# Осмотр и лечение считает код мода: сначала gradlew test --tests *PanelMockupDump*, потом python docs/panel_mockup/build.py
# Шрифт берётся из локального _mcref, поэтому index.html в репозиторий не класть.
import base64
import io
import json
import os
import re

import numpy as np
from fontTools.fontBuilder import FontBuilder
from fontTools.pens.ttGlyphPen import TTGlyphPen
from PIL import Image

d = os.path.dirname(os.path.abspath(__file__))
MC = os.path.join(d, "../../../_mcref/vanilla-1.20.1/assets/minecraft/")
CHARS = [chr(c) for c in range(33, 127)] + [chr(c) for c in range(0x410, 0x450)] + list("Ёё«»≈×")


def font():
    """Глифы игры как есть: точка = 100 единиц, кегль 8 точек."""
    px, found = 100, {}
    for p in json.load(open(MC + "font/include/default.json", encoding="utf-8"))["providers"]:
        img = np.asarray(Image.open(MC + "textures/" + p["file"].split(":")[1]).convert("RGBA"))[..., 3] > 0
        rows = p["chars"]
        h, w = img.shape[0] // len(rows), img.shape[1] // len(rows[0])
        for j, row in enumerate(rows):
            for i, ch in enumerate(row):
                if ch in CHARS and ch not in found:
                    found[ch] = (img[j * h:(j + 1) * h, i * w:(i + 1) * w], p["ascent"])
    names, cmap, glyf, adv = [".notdef", "space"], {32: "space"}, {}, {}
    for n in names:
        glyf[n], adv[n] = TTGlyphPen(None).glyph(), (4 * px, 0)
    for ch, (m, asc) in found.items():
        n, pen = "u%04X" % ord(ch), TTGlyphPen(None)
        for y in range(m.shape[0]):
            x = 0
            while x < m.shape[1]:
                if not m[y, x]:
                    x += 1
                    continue
                e = x
                while e < m.shape[1] and m[y, e]:
                    e += 1
                t, b = (asc - y) * px, (asc - y - 1) * px
                pen.moveTo((x * px, b))
                for q in ((x * px, t), (e * px, t), (e * px, b)):
                    pen.lineTo(q)
                pen.closePath()
                x = e
        names.append(n)
        cmap[ord(ch)], glyf[n] = n, pen.glyph()
        used = np.flatnonzero(m.any(0))
        adv[n] = ((used[-1] + 2) * px if len(used) else 4 * px, int(used[0]) * px if len(used) else 0)
    fb = FontBuilder(8 * px, isTTF=True)
    fb.setupGlyphOrder(names)
    fb.setupCharacterMap(cmap)
    fb.setupGlyf(glyf)
    fb.setupHorizontalMetrics({k: (int(a), int(b)) for k, (a, b) in adv.items()})
    fb.setupHorizontalHeader(ascent=8 * px, descent=-2 * px)
    fb.setupNameTable({"familyName": "Panel Mock", "styleName": "Regular"})
    fb.setupOS2(sTypoAscender=8 * px, sTypoDescender=-2 * px, usWinAscent=10 * px, usWinDescent=2 * px)
    fb.setupPost()
    fb.font.flavor = "woff"
    out = io.BytesIO()
    fb.save(out)
    print("нет глифов:", [c for c in CHARS if c not in found], "шрифт, байт:", len(out.getvalue()))
    return base64.b64encode(out.getvalue()).decode()


ROOT = os.path.join(d, "../..")
RES = os.path.join(ROOT, "src/main/resources/assets/rpmedicine")
L = json.load(open(os.path.join(RES, "lang/ru_ru.json"), encoding="utf-8"))
raw = json.load(open(os.path.join(ROOT, "build/panel_mockup/patients.json"), encoding="utf-8"))
# В моде нет этих строк сканера (в игре виден сырой ключ). Появятся в texts.py — отсюда убрать.
for w, x in {"bruise": "ушиб селезёнки", "damage": "повреждение селезёнки", "severe": "тяжёлое повреждение селезёнки", "missing": "селезёнки нет"}.items():
    L.setdefault("rpmedicine.word.scan_spleen_" + w, x)


def tr(key, *a):
    t = L[key]
    for x in a:
        t = re.sub(r"%(\d+\$)?s", lambda _: str(x), t, count=1)
    return t.replace("%%", "%")


def text(k, a):
    """То же, что client/ExamText.format."""
    e = "rpmedicine.exam."
    if k.startswith("@"):
        return tr(k[1:], *a)
    if k == "wound_type":
        return tr(e + k, L["rpmedicine.wound." + raw["wounds"][a[0]]])
    if k == "wound_typed_severity":
        return tr(e + k, L["rpmedicine.wound." + raw["wounds"][a[0]]], L[e + f"severity_{a[1]}"])
    if k in ("consciousness", "skin", "breathing_rate"):
        return L[e + f"{k}_{a[0]}"]
    if k == "pulse":
        return L[e + f"pulse_{a[0]}" + ("_weak" if a[1] == 1 else "")]
    if k == "bleeding_kind":
        return tr(e + k, L[e + f"bleed_strength_{a[0]}"], L[e + f"bleed_kind_{a[1]}"])
    if k == "dressing_seeping":
        return tr(e + k, L[e + f"bleed_strength_{a[0]}"])
    if k.startswith("dressing_") and k.endswith("_q"):
        return tr(e + k, L[e + f"dressing_quality_{a[0]}"])
    return tr(e + k, *a)


def color(k):
    """То же, что client/ExamText.color: w r o b g."""
    if k.startswith("bleeding_class_4") or k in ("bleeding_heavy", "dying", "pulse_none", "breathing_none", "neck_tourniquet", "blood_loss_3", "blood_loss_approx_3"):
        return "r"
    if k.startswith(("blood_loss", "bleeding", "fracture", "suspect")) or k == "broken":
        return "o"
    if k.startswith("dressing") or k in ("splint", "occlusive", "tourniquet", "esmarch"):
        return "b"
    return "g" if k.startswith("complaint") else "w"


def kind(k):
    """Examination.PartView: 1 начинает рану, 2 относится к ране выше, 3 заголовок снимка."""
    if k in ("wound", "wound_shrapnel") or k.startswith(("wound_type", "wound_holes")):
        return 1
    if k in ("wound_pus", "wound_inflamed", "sutured", "suture_weak", "fragments_likely", "fragments_superficial") \
            or k.startswith(("dressing_", "shot_", "burn_degree", "frostbite_degree")):
        return 2
    return 3 if k == "scan_title" else 0


S, V = {}, {}


def line(t, c="w", k=0):
    return S.setdefault((t, c, k), len(S))


def lines(ls):
    return [line(text(k, a), color(k), kind(k)) for k, a in ls]


# Строки про смерть в макете свои: с какого уровня, текст, цвет. В моде их считает core/Autopsy.
DEATH = {
    "Истёк кровью": [(0, "Белый как мел"), (2, "Тело ещё тёплое"), (4, "Умер меньше часа назад"), (6, "Причина: кровопотеря", "o")],
    "Выстрел в голову": [(2, "Тело ещё тёплое"), (4, "Умер меньше часа назад"), (5, "Закрывался руками"), (6, "Причина: рана головы", "o")],
    "Расстрелян": [(2, "Тело остыло"), (4, "Умер около 6 часов назад"), (6, "Причина: рана сердца", "o")],
    "Разорвало взрывом": [(2, "Тело остывает"), (4, "Умер около 2 часов назад"), (6, "Причина: взрыв", "o")],
    "Сгорел": [(0, "Обуглен, лица не узнать"), (4, "Время смерти не определить"), (6, "Причина: ожоги и дым", "o"), (7, "В лёгких копоть, горел живым")],
    "Загрызли": [(2, "Тело окоченело"), (4, "Умер около 12 часов назад"), (5, "Часть ран нанесена после смерти"), (6, "Причина: кровопотеря", "o")],
    "Вырезали органы": [(2, "Тело окоченело"), (4, "Умер около 20 часов назад"), (5, "Резал кто-то с опытом"), (6, "Причина: вырезано сердце", "o")],
    "Замёрз": [(0, "Покрыт инеем"), (2, "Тело промёрзло"), (4, "Время смерти не определить"), (6, "Причина: переохлаждение", "o")],
}


def general(p, lvl, ls):
    if p["group"] != "dead":
        return lines(ls)
    return [line("Мёртв", "r")] + [line(*x[1:]) for x in DEATH[p["name"]] if lvl >= x[0]] + lines([x for x in ls if x[0].startswith("blood_loss") or x[0] == "bmi"])


ALIVE = ("next_step", "chest_pain_breathing", "necrosis_reversible")  # строки, которые у трупа не имеют смысла


def view(v, dead):
    k = json.dumps([v["c"], v["f"], v["fs"], v["m"], lines([x for x in v["l"] if not (dead and x[0].startswith(ALIVE))])])
    return V.setdefault(k, len(V))


M = {}


def node(n, dead):
    go = {}
    for k, x in n["go"].items():
        if isinstance(x, str):
            go[k] = M.setdefault(L["rpmedicine." + x], len(M))
        else:
            go[k] = [x[0]] + ([M.setdefault(re.sub(r"%(\d+\$)?s: ?", "", L["rpmedicine." + x[1]]), len(M))] if len(x) > 1 else [])
    return {"go": go, "b": n["bar"], "x": n["max"], "t": int(n["tq"]), "s": [line(L["rpmedicine.word." + w]) for w in n["scan"]],
            "v": {t: [view(v, dead) for v in ls] for t, ls in n["v"].items()}}


patients = [{"g": p["group"], "n": p["name"], "w": p["who"], "d": p["down"], "o": p["overall"], "ox": p["overallMax"], "kd": p["kd"],
             "gen": [general(p, i, x) for i, x in enumerate(p["general"])], "self": [lines(x) for x in p["self"]],
             "slow": [L["rpmedicine.hinder." + x] for x in p["slow"]], "aim": [L["rpmedicine.hinder." + x] for x in p["aim"]],
             "org": p["organs"], "sc": p["scars"], "p": [[node(n, p["group"] == "dead") for n in g] for g in p["parts"]]} for p in raw["patients"]]
ids = "bandage pressure_dressing hemostatic_gauze tourniquet splint occlusive_dressing suture_kit surgical_tweezers portable_scanner".split()
b64 = lambda f: "data:image/png;base64," + base64.b64encode(open(f, "rb").read()).decode()
src = open(os.path.join(ROOT, "src/main/java/faygolover/rpmedicine/client/BodySprites.java"), encoding="utf-8").read()
num = lambda t: [float(x.strip().rstrip("f")) for x in t.split(",")]
data = {"parts": raw["parts"], "names": [L["rpmedicine.part." + x] for x in raw["parts"]], "organs": raw["organs"], "wounds": raw["wounds"],
        "S": [list(k) for k in S], "V": [json.loads(k) for k in V], "M": list(M), "patients": patients,
        "items": [[i, L["item.rpmedicine." + i], b64(f"{RES}/textures/item/{i}.png")] for i in ids],
        "tq": [L["rpmedicine." + x] for x in ("treat.tourniquet_applied", "refuse.tourniquet_limb_only", "refuse.tourniquet_already", "refuse.tourniquet_not_needed")],
        "ui": {k[17:]: v for k, v in L.items() if k.startswith("rpmedicine.panel.")}, "kd": L["rpmedicine.hud.knockdown"],
        "nothing": L["rpmedicine.exam.nothing_visible"], "scan": line(L["rpmedicine.exam.scan_title"], "w", 3),
        "sp": {m[0]: num(m[1]) for m in re.findall(r'ALL\.put\("(\w+)", new Sprite\((.*?)\)', src)},
        "out": {m[0]: num(m[1]) for m in re.findall(r'OUTLINES\.put\("(\w+)", new float\[\]\{(.*?)\}', src)},
        "cen": {m[0]: num(m[1]) for m in re.findall(r'CENTERS\.put\("(\w+)", new float\[\]\{(.*?)\}', src)}}
data["S"] = [list(k) for k in S]
t = open(os.path.join(d, "template.html"), encoding="utf-8").read()
t = t.replace("@@DATA@@", json.dumps(data, ensure_ascii=False, separators=(",", ":")).replace("</", "<\\/")).replace("@@ATLAS@@", b64(f"{RES}/textures/gui/body.png")).replace("@@FONT@@", font())
open(os.path.join(d, "index.html"), "w", encoding="utf-8", newline="\n").write(t)
print("пациентов", len(patients), "видов частей", len(V), "строк", len(S), "страница, КБ", len(t.encode()) // 1024)
