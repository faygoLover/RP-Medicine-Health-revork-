"""Кресло, каталка, хирургическая лампа (27.10.2026).

Кресло и каталка — модели и текстуры блоков Doomsday Decoration (doomsday_decoration:wheelchair, :stretcher),
сущности рисуют их целиком (client/render/MedCartRenderer). Звук колёс — cart_moving из Let's Do API.
Берутся из jar сборки, если он есть; иначе остаются файлы, уже лежащие в репозитории.
Лампа — своя простая модель и текстуры.
"""
import json
import os
import zipfile

from PIL import Image

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.join(HERE, "..", "src", "main", "resources")
ASSETS = os.path.join(ROOT, "assets", "rpmedicine")
DATA = os.path.join(ROOT, "data", "rpmedicine")
MODS = [os.path.join("D:\\", "ElyPrismLauncher", "instances", i, "minecraft", "mods")
        for i in ("DEP_S5_rev", "S5_review", "DEPARTMENT_s5_client")]


def write(path, obj):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w", encoding="utf-8", newline="\n") as f:
        json.dump(obj, f, ensure_ascii=False, indent=2)
        f.write("\n")


def jar(prefix):
    for d in MODS:
        if os.path.isdir(d):
            for fn in sorted(os.listdir(d)):
                if fn.startswith(prefix) and fn.endswith(".jar"):
                    return os.path.join(d, fn)
    return None


def carts():
    j = jar("doomsday_decoration-")
    if not j:
        print("cart_art: нет jar Doomsday Decoration — модели кресла и каталки не обновлены")
        return
    with zipfile.ZipFile(j) as z:
        for name in ("wheelchair", "stretcher"):
            m = json.loads(z.read(f"assets/doomsday_decoration/models/custom/{name}.json"))
            m.pop("credit", None)
            if name == "stretcher":
                mirror_stretcher_legs(m)
            m["textures"] = {"0": f"rpmedicine:block/{name}", "particle": f"rpmedicine:block/{name}"}
            write(os.path.join(ASSETS, "models", "entity", f"{name}.json"), m)
            if name == "wheelchair":
                split_wheelchair()
            os.makedirs(os.path.join(ASSETS, "textures", "block"), exist_ok=True)
            with open(os.path.join(ASSETS, "textures", "block", f"{name}.png"), "wb") as f:
                f.write(z.read(f"assets/doomsday_decoration/textures/block/{name}.png"))
            if name != "wheelchair":
                write(os.path.join(ASSETS, "models", "item", f"{name}.json"), {"parent": f"rpmedicine:entity/{name}"})


def cargo_cart():
    """Грузовая тележка (19.11.2026): dolly и коробки carton / carton2 из Doomsday Decoration.
    Рама (элементы 2…15) и два колеса (0, 1) — отдельно, чтобы колёса крутились; коробка — стенки (элемент 0 carton2)
    и четыре отгиба (1…4, угол 0: поворачивает рендер, MedCartRenderer.FLAPS), закрытая коробка — carton целиком,
    крышка — плоскость с верхом carton (в carton2 верх — тёмная дыра). Предмету — модель целиком.
    Без jar остаются файлы, уже лежащие в репозитории."""
    j = jar("doomsday_decoration-")
    if not j:
        print("cart_art: нет jar Doomsday Decoration — модель грузовой тележки не обновлена")
        return
    ent = os.path.join(ASSETS, "models", "entity")
    tex = {"0": "rpmedicine:block/cargo_cart", "particle": "rpmedicine:block/cargo_cart"}
    with zipfile.ZipFile(j) as z:
        def model(n):
            m = json.loads(z.read(f"assets/doomsday_decoration/models/custom/{n}.json"))
            m.pop("credit", None)
            return m

        dolly, open_box, closed_box = model("dolly"), model("carton2"), model("carton")
        size = dolly.get("texture_size", [64, 64])
        full = dict(dolly, textures=tex)
        write(os.path.join(ent, "cargo_cart_item.json"), full)
        write(os.path.join(ASSETS, "models", "item", "cargo_cart.json"), {"parent": "rpmedicine:entity/cargo_cart_item"})
        els = dolly["elements"]
        write(os.path.join(ent, "cargo_cart.json"), {"texture_size": size, "textures": tex, "elements": els[2:]})
        write(os.path.join(ent, "cargo_cart_wheel_left.json"), {"texture_size": size, "textures": tex, "elements": [els[0]]})
        write(os.path.join(ent, "cargo_cart_wheel_right.json"), {"texture_size": size, "textures": tex, "elements": [els[1]]})
        otex = {"0": "rpmedicine:block/cargo_box_open", "particle": "rpmedicine:block/cargo_box_open"}
        ctex = {"0": "rpmedicine:block/cargo_box_closed", "particle": "rpmedicine:block/cargo_box_closed"}
        oe = open_box["elements"]
        write(os.path.join(ent, "cargo_box_body.json"), {"texture_size": size, "textures": otex, "elements": [oe[0]]})
        for i, e in enumerate(oe[1:]):
            e = json.loads(json.dumps(e))
            e["rotation"]["angle"] = 0
            write(os.path.join(ent, f"cargo_box_flap_{i}.json"), {"texture_size": size, "textures": otex, "elements": [e]})
        write(os.path.join(ent, "cargo_box_closed.json"),
              {"texture_size": size, "textures": ctex, "elements": [closed_box["elements"][0]]})
        top = closed_box["elements"][0]["faces"]["up"]
        lid = {"from": [1, 12.05, 1], "to": [15, 12.05, 15], "faces": {"up": dict(top, texture="#0")}}
        write(os.path.join(ent, "cargo_box_lid.json"), {"texture_size": size, "textures": ctex, "elements": [lid]})
        os.makedirs(os.path.join(ASSETS, "textures", "block"), exist_ok=True)
        for src, dst in (("dolly", "cargo_cart"), ("carton2", "cargo_box_open"), ("carton", "cargo_box_closed")):
            with open(os.path.join(ASSETS, "textures", "block", f"{dst}.png"), "wb") as f:
                f.write(z.read(f"assets/doomsday_decoration/textures/block/{src}.png"))


def mirror_stretcher_legs(m):
    """Опоры каталки зеркально (30.10): у Doomsday обе пары стоек с колёсами и раскосами смотрят в одну сторону.
    Передняя пара (z < 16, ниже рамы) заменяется зеркалом задней относительно середины z = 16. Повторный запуск
    ничего не меняет."""
    def centre_z(e):
        return (e["from"][2] + e["to"][2]) / 2

    def leg(e):
        return e["to"][1] <= 10.5

    def mirror(e):
        e = json.loads(json.dumps(e))
        e["from"][2], e["to"][2] = 32 - e["to"][2], 32 - e["from"][2]
        r = e.get("rotation")
        if r:
            r["origin"][2] = 32 - r["origin"][2]
            if r["axis"] in ("x", "y"):
                r["angle"] = -r["angle"]
        f = e.get("faces", {})
        if "north" in f or "south" in f:
            f["north"], f["south"] = f.get("south"), f.get("north")
            for k in ("north", "south"):
                if f[k] is None:
                    del f[k]
        for k in ("east", "west"):
            if k in f:
                u = f[k]["uv"]
                f[k]["uv"] = [u[2], u[1], u[0], u[3]]
        for k in ("up", "down"):
            if k in f:
                u = f[k]["uv"]
                f[k]["uv"] = [u[0], u[3], u[2], u[1]]
        return e

    keep = [e for e in m["elements"] if not (leg(e) and centre_z(e) < 16)]
    back = [e for e in keep if leg(e) and centre_z(e) >= 16]
    m["elements"] = keep + [mirror(e) for e in back]


def split_wheelchair():
    """Колёса кресла — отдельными моделями (Ж8, 03.11): рендер крутит их вокруг осей (MedCartRenderer.wheel).
    Большие: всё у оси y 5,5 / z 10,47 снаружи рамы (x ≤ 1 — левое, x ≥ 15 — правое: шина, спицы, обод, ступица);
    малые передние: от земли (y 0) у переднего края (z < 5). В раме колёс не остаётся. Повторный запуск без jar
    ничего не меняет: колёс в раме уже нет, их файлы остаются как есть."""
    path = os.path.join(ASSETS, "models", "entity", "wheelchair.json")
    with open(path, encoding="utf-8") as f:
        m = json.load(f)

    def centre(e, i):
        return (e["from"][i] + e["to"][i]) / 2

    def big(e):
        return abs(centre(e, 1) - 5.5) < 6 and abs(centre(e, 2) - 10.47) < 6

    left = [e for e in m["elements"] if big(e) and e["to"][0] <= 1.0]
    right = [e for e in m["elements"] if big(e) and e["from"][0] >= 15.0]
    casters = [e for e in m["elements"] if e["from"][1] == 0 and centre(e, 2) < 5 and e["to"][1] <= 3]
    if not left or not right:
        return
    parts = {"wheelchair_wheel_left": left, "wheelchair_wheel_right": right, "wheelchair_casters": casters}
    # Иконке предмета — целиком, с колёсами.
    write(os.path.join(ASSETS, "models", "entity", "wheelchair_item.json"), m)
    write(os.path.join(ASSETS, "models", "item", "wheelchair.json"), {"parent": "rpmedicine:entity/wheelchair_item"})
    moved = {id(e) for es in parts.values() for e in es}
    for name, es in parts.items():
        write(os.path.join(ASSETS, "models", "entity", f"{name}.json"),
              {"textures": m["textures"], "elements": es})
    m["elements"] = [e for e in m["elements"] if id(e) not in moved]
    m.pop("groups", None)
    write(path, m)


def sound():
    j = jar("letsdo-API-")
    if not j:
        return
    os.makedirs(os.path.join(ASSETS, "sounds"), exist_ok=True)
    with zipfile.ZipFile(j) as z, open(os.path.join(ASSETS, "sounds", "cart_roll.ogg"), "wb") as f:
        f.write(z.read("assets/doapi/sounds/cart_moving.ogg"))


def lamp():
    tex = os.path.join(ASSETS, "textures", "block")
    os.makedirs(tex, exist_ok=True)
    # Корпус: белая эмаль с тёмной кромкой.
    body = Image.new("RGBA", (16, 16))
    for y in range(16):
        for x in range(16):
            c = (226, 230, 234) if (x * 7 + y * 3) % 11 else (212, 217, 222)
            if y in (0, 15):
                c = (150, 156, 164)
            body.putpixel((x, y), c + (255,))
    body.save(os.path.join(tex, "surgical_lamp.png"))
    # Стекло снизу: пять отражателей с лампами (выключена — серое, включена — тёплый белый).
    bulbs = [(4, 4), (11, 4), (4, 11), (11, 11), (7, 7)]
    for suffix, glass, rim, bulb in (("", (132, 146, 158), (96, 104, 114), (176, 184, 190)),
                                      ("_on", (255, 247, 220), (236, 226, 190), (255, 255, 255))):
        im = Image.new("RGBA", (16, 16))
        for y in range(16):
            for x in range(16):
                c = glass
                for bx, by in bulbs:
                    d = (x - bx - 0.5) ** 2 + (y - by - 0.5) ** 2
                    if d < 2.3:
                        c = bulb
                    elif d < 5.5:
                        c = rim
                if x in (0, 15) or y in (0, 15):
                    c = (150, 156, 164)
                im.putpixel((x, y), c + (255,))
        im.save(os.path.join(tex, f"surgical_lamp_lens{suffix}.png"))

    def el(a, b, down=None):
        # UV не задаём — берутся из координат.
        faces = {f: {"texture": "#body"} for f in ("north", "south", "east", "west", "up", "down")}
        if down:
            faces["down"] = {"texture": down}
        return {"from": a, "to": b, "faces": faces}

    for suffix in ("", "_on"):
        write(os.path.join(ASSETS, "models", "block", f"surgical_lamp{suffix}.json"), {
            "textures": {"body": "rpmedicine:block/surgical_lamp", "lens": f"rpmedicine:block/surgical_lamp_lens{suffix}",
                         "particle": "rpmedicine:block/surgical_lamp"},
            "elements": [
                el([5, 15, 5], [11, 16, 11]),           # крепление к потолку
                el([7.5, 9.5, 7.5], [8.5, 15, 8.5]),    # штанга
                el([6.5, 8.5, 6.5], [9.5, 9.5, 9.5]),   # шарнир
                el([4, 8, 4], [12, 8.5, 12]),           # крышка
                el([2, 5, 2], [14, 8, 14], "#lens"),    # тарелка, снизу стекло
                el([7, 3.5, 7], [9, 5, 9]),             # стерильная ручка
            ]})
    write(os.path.join(ASSETS, "blockstates", "surgical_lamp.json"), {"variants": {
        "lit=false": {"model": "rpmedicine:block/surgical_lamp"}, "lit=true": {"model": "rpmedicine:block/surgical_lamp_on"}}})
    write(os.path.join(ASSETS, "models", "item", "surgical_lamp.json"), {"parent": "rpmedicine:block/surgical_lamp"})
    write(os.path.join(DATA, "loot_tables", "blocks", "surgical_lamp.json"), {"type": "minecraft:block", "pools": [
        {"rolls": 1, "entries": [{"type": "minecraft:item", "name": "rpmedicine:surgical_lamp"}],
         "conditions": [{"condition": "minecraft:survives_explosion"}]}]})


def main():
    carts()
    cargo_cart()
    # Без jar — поправить уже лежащую модель.
    path = os.path.join(ASSETS, "models", "entity", "stretcher.json")
    with open(path, encoding="utf-8") as f:
        m = json.load(f)
    mirror_stretcher_legs(m)
    write(path, m)
    split_wheelchair()
    sound()
    lamp()


if __name__ == "__main__":
    main()
