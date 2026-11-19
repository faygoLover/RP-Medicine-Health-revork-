"""Собирает автономный index.html из моделей и текстур doomsday_decoration (src/) и three.js (lib/)."""
import base64, json, pathlib

here = pathlib.Path(__file__).parent
src = here / "src" / "assets" / "doomsday_decoration"
names = ["dolly", "carton", "carton2", "carton3"]
models = {n: json.loads((src / "models" / "custom" / f"{n}.json").read_text(encoding="utf-8")) for n in names}
tex = {n: "data:image/png;base64," + base64.b64encode((src / "textures" / "block" / f"{n}.png").read_bytes()).decode() for n in names}
html = (here / "template.html").read_text(encoding="utf-8")
html = html.replace("%%THREE%%", (here / "lib" / "three.min.js").read_text(encoding="utf-8"))
html = html.replace("%%ORBIT%%", (here / "lib" / "OrbitControls.js").read_text(encoding="utf-8"))
html = html.replace("%%DATA%%", json.dumps({"models": models, "tex": tex}, separators=(",", ":")))
(here / "index.html").write_text(html, encoding="utf-8")
print("ok", (here / "index.html").stat().st_size)
