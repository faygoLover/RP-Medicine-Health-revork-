# Собирает index.html из template.html: вставляет значки предметов и игровой шрифт.
# Шрифт берётся из локального _mcref, поэтому index.html в репозиторий не класть. Запуск: python docs/panel_mockup/build.py
import base64
import io
import json
import os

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


tex = os.path.join(d, "../../src/main/resources/assets/rpmedicine/textures/item/")
ids = "bandage pressure_dressing tourniquet splint occlusive_dressing suture_kit portable_scanner".split()
ic = {i: "data:image/png;base64," + base64.b64encode(open(tex + i + ".png", "rb").read()).decode() for i in ids}
t = open(os.path.join(d, "template.html"), encoding="utf-8").read()
t = t.replace("@@ICONS@@", json.dumps(ic)).replace("@@FONT@@", font())
open(os.path.join(d, "index.html"), "w", encoding="utf-8", newline="\n").write(t)
