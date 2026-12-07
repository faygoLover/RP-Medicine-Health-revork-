# Рисунок тела для панели осмотра, HUD и пульта ГМа: слои из вектора -> один атлас и таблица для кода.
# Создаёт textures/gui/body.png (+ .mcmeta со сглаживанием) и client/BodySprites.java. Руками их не править.
# Геометрия согласована с Алексом на макете 07.12.2026 (docs/panel_mockup). Нужен Edge или Chrome. Запуск: python scripts/panel_art.py
import html
import json
import os
import re
import subprocess
import tempfile

import numpy as np
from PIL import Image

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..")
PNG = os.path.join(ROOT, "src/main/resources/assets/rpmedicine/textures/gui/body.png")
JAVA = os.path.join(ROOT, "src/main/java/faygolover/rpmedicine/client/BodySprites.java")
BROWSERS = [r"C:\Program Files (x86)\Microsoft\Edge\Application\msedge.exe", r"C:\Program Files\Google\Chrome\Application\chrome.exe"]
WIDTH = 1024

PAGE = r"""<!DOCTYPE html><meta charset="utf-8"><style>*{margin:0}body{width:1024px;overflow:hidden}svg{position:absolute;overflow:hidden}#out{display:none}</style><body><pre id="out"></pre><script>
const BG='#101418',W='#fff',SCALE=4,MINI=1.2;
// Поле 120×210. Правая половина экрана = левая сторона тела; правая рука и нога зеркалятся в коде.
const SEG={head:'49,2 71,2 74,5 74,21 70,27 50,27 46,21 46,5',neck:'54,29 66,29 67,35 53,35',chest:'41,37 79,37 82,41 80,60 77,66 43,66 40,60 38,41',belly:'44,68 76,68 74.5,84 45.5,84',gut:'45.5,86 74.5,86 76,97 44,97',pelvis:'44,99 76,99 77,104 68,113 62,117 58,117 52,113 43,104',
upper_arm:'84,38 91,39 96,44 98,68 88,70 84,48',forearm:'88.4,72 98.4,70 103,92 102,97 94,98 91,90',hand:'94,100 103,99 106,106 104,115 99,118 95,114 93,106',thigh:'78.6,106 80,112 79,134 77,148 65,148 62.6,132 62.4,119 69,115',shin:'65,150 77,150 79,160 77,180 74,190 67,190 65,176 64,160',foot:'67,192 74,192 77,197 82,202 82,206 66,206 65,198'};
const CEN={head:[60,15],neck:[60,32],chest:[60,52],belly:[60,76],gut:[60,91.5],pelvis:[60,106],upper_arm:[91.5,55],forearm:[96,84],hand:[99.5,108],thigh:[71.5,129],shin:[71.5,169],foot:[72,200]};
const bone=(a,b,c,d,w)=>`<path d="M${a} ${b}L${c} ${d}" stroke="${W}" stroke-width="${w}"/><circle cx="${a}" cy="${b}" r="${w*.78}"/><circle cx="${c}" cy="${d}" r="${w*.78}"/>`;
const ln=(d,w,c=W)=>`<path d="${d}" fill="none" stroke="${c}" stroke-width="${w}" stroke-linecap="round" stroke-linejoin="round"/>`;
const mir=s=>s+`<g transform="matrix(-1 0 0 1 120 0)">${s}</g>`;
const vert=ys=>ys.map(y=>`<rect x="57" y="${y}" width="6" height="2.6" rx=".6"/><rect x="54.6" y="${y+.8}" width="10.8" height="1"/>`).join('');
const BONE={
head:`<path fill-rule="evenodd" d="M51 5H69L72 8V17L69 20V25H51V20L48 17V8ZM51.6 11.2h5.6v3.6l-1.4 1.2h-4.2zM68.4 11.2h-5.6v3.6l1.4 1.2h4.2zM60 15.6l1.7 3.2h-3.4z"/><path d="M53 21.6h14M55 20.4v3M57.5 20.4v3M60 20.4v3M62.5 20.4v3M65 20.4v3" stroke="${BG}" stroke-width=".6"/>`,
neck:[29.8,32.4].map(y=>`<rect x="57.4" y="${y}" width="5.2" height="1.9" rx=".5"/>`).join(''),
chest:`<path d="M58.2 41h3.6l.6 3-.9 15-1.5 2-1.5-2-.9-15z"/>`+mir(ln('M62 40.6L69 39.4L78 41',1.5)+[14,16,17.5,17.8,17,14].map((w,i)=>ln(`M62 ${44.4+i*2.6}C${62+w*.35} ${43+i*2.6} ${60+w} ${43.4+i*2.9} ${60+w} ${47.6+i*2.9}`,1.15)).join('')),
belly:vert([69.6,73.4,77.2,81]),gut:vert([87,90.6,94.2]),
pelvis:mir('<path d="M62.5 102L70 100.4L75 101.6L74.6 105L70 109.4L64.6 114L62 112.6L65.4 108.4L63 106Z"/>')+'<path d="M57.4 100h5.2l-1.4 9h-2.4z"/>',
upper_arm:bone(89,43.6,93,65.6,2.8),forearm:ln('M92.4 74L97 94',2)+ln('M96.4 73.4L100.2 93',1.5),hand:ln('M96.4 102.4h5',2.2)+ln('M96.6 105v6.6M99 105l.4 9M101.4 105l.6 7M102.6 104.4l1.6 3.6',1.1),
thigh:ln('M69.6 119.4L74.2 113',2.4)+bone(74.2,114,71,144,3),shin:'<circle cx="71" cy="153.4" r="2"/>'+bone(70.2,158.4,70.4,187,2.4)+ln('M75.2 159L73.6 186',1.2),
foot:'<path d="M68 194h5l2 3.4-3 2h-5.4z"/>'+ln('M68.6 201.4v2.6M71.2 201.4l.4 2.6M74 200.6l1 3.4M76.4 199.4l2.8 4.2',1.1)};
const ORG={
brain:'<path d="M59.4 5.4C54 4 49.4 7 49.6 11.8C49.4 16 53.4 18.6 57 17.4L59.4 19.6Z"/><path d="M60.6 5.4C66 4 70.6 7 70.4 11.8C70.6 16 66.6 18.6 63 17.4L60.6 19.6Z"/><path d="M52 8.6q3-1 3.4 1.6t3 1.6M51.4 13q2.6-1 4 1M68 8.6q-3-1-3.4 1.6t-3 1.6M68.6 13q-2.6-1-4 1" fill="none" stroke="'+BG+'" stroke-width=".7"/>',
lungs:mir('<path d="M63.6 46.6C63.6 43 66 41 69 41.8C75 43.6 78.4 51 78 61.4C77.8 64.4 72 63.4 68.4 61.6C65.4 60.4 63.8 58.6 63.8 55.6Z"/>')+ln('M60 37.6V45L63.6 48.4M60 45L56.4 48.4',1.6),
heart:'<path d="M58.6 51C60 48.2 63 48.6 64.4 49.8C67.6 49.8 69 53 67.6 56.4C66.4 59.6 64 62 62.2 63.4C58.8 61 56.6 55.4 58.6 51Z" stroke="'+BG+'" stroke-width=".8"/>',
liver:'<path d="M46.6 70.4C52 68.6 61 69 67 71.6C62 74.8 56 75 50 77.6C47.4 77 46 73.6 46.6 70.4Z"/>',
spleen:'<ellipse cx="71" cy="74" rx="2.2" ry="3.8" transform="rotate(-18 71 74)"/>',
kidneys:mir('<path d="M65.4 77.6c3-.8 4.2 5 1.2 5.6c-1.6.2-1.4-1.4-2.4-2.4c-.8-1-.2-2.8 1.2-3.2z"/>'),
intestines:ln('M49.4 95.6V88.4H70.6V95.6',2.2)+ln('M53.6 90.4h12.4a1.4 1.4 0 0 1 0 2.8h-12a1.4 1.4 0 0 0 0 2.8h12.4',1.7)};
// Отметки рисуются вокруг нуля: место выбирает код.
const hole=`<circle r="2.6" fill="${BG}" stroke="${W}" stroke-width="1.1"/>`;
const cut=(c,w)=>`<path d="M-4.4 2.6L4.4-2.6" stroke="${c}" stroke-width="${w}"/>`;
const MARK={
wound:hole,gunshot:hole+`<circle r=".9"/>`,
through:`<g transform="translate(-3 0)">${hole}<circle r=".9"/><path d="M2.6 0h3" stroke="${W}" stroke-width=".9"/><circle cx="7" r="1.7" fill="${BG}" stroke="${W}"/></g>`,
cut:cut(BG,3.4)+cut(W,1.5),
stab:`<path d="M0-4.2L1.9 0 0 4.2-1.9 0z" stroke="${BG}" stroke-width=".9"/>`,
shrapnel:[[-3,-2.4,1.2],[1.4,-3,.9],[3.4,.2,1.3],[-.4,.4,1.1],[-3.4,2.4,.9],[1.6,3.2,1.2]].map(p=>`<circle cx="${p[0]}" cy="${p[1]}" r="${p[2]}" stroke="${BG}" stroke-width=".7"/>`).join(''),
burn:`<path d="M-5-1l2.4-3 2 1.6L2-4.6l1 2.8 2.6.6-1.8 2.4L4.4 4 1 3l-1.8 2L-2.4 2.6-5.4 3z"/>`,
bite:ln('M-3.8-.8q3.8-3.8 7.6 0M-3.8 1.2q3.8 3.8 7.6 0',2.9,BG)+`<path d="M-3.8-.8q3.8-3.8 7.6 0M-3.8 1.2q3.8 3.8 7.6 0" fill="none" stroke="${W}" stroke-width="1.5" stroke-dasharray="1.6 .8"/>`,
ring:`<circle r="5.6" fill="none" stroke="${W}" stroke-width=".9" stroke-dasharray="1.4 1"/>`,
frostbite:ln('M0-4.6V4.6M-4-2.3L4 2.3M-4 2.3L4-2.3',2.8,BG)+ln('M0-4.6V4.6M-4-2.3L4 2.3M-4 2.3L4-2.3M-1.4-3.6L0-2.4 1.4-3.6M-1.4 3.6L0 2.4 1.4 3.6',1.1),
bruise:`<ellipse rx="4.4" ry="3.2" fill="#b8b8b8" opacity=".78"/><ellipse rx="2.3" ry="1.6" fill="#ffffff"/>`,
sutured:cut(BG,3.4)+cut('#e8dcc8',1.5)+`<path d="M-3.4 .2l1.6 2.8M-.8-1.2l1.6 2.8M1.8-2.8l1.6 2.8" stroke="#e8dcc8" stroke-width=".8"/>`,
drop:`<path d="M0 0c1.7 2.4 2.3 3.4 2.3 4.6a2.3 2.3 0 0 1-4.6 0c0-1.2.6-2.2 2.3-4.6z" fill="#e5352b"/>`,
soak:`<ellipse rx="4" ry="3" fill="#b3201c" opacity=".9"/>`,
crack:`<path d="M-6 1.6l3.4-2.6 2 2.4 2.6-3 1.6 2 3-1.8" fill="none" stroke="${BG}" stroke-width="1.7"/>`,
bullet:`<path d="M-3 2l3.8-3.8c1-1 2.2-1.2 2.6-.8s.2 1.6-.8 2.6L-1.2 3.8z" fill="#f2cf63" stroke="${BG}" stroke-width=".6"/>`,
sticker:`<rect x="-5" y="-5" width="10" height="10" rx="1" fill="#a9d3e6" fill-opacity=".5" stroke="#d7eef8" stroke-width=".7"/>`,
cloth:`<rect x="-5" y="-3" width="10" height="6" fill="#e9e4d6"/><path d="M-5 .6l10-2.4M-5 2.8l10-2.4" stroke="#b9b19c" stroke-width=".6"/>`,
suspect:`<circle r="4.6" fill="${BG}" stroke="#e3d36a" stroke-width=".9"/>`+ln('M-1.5-1.3a1.55 1.55 0 1 1 2.2 1.5q-.7.4-.7 1.3',1,'#e3d36a')+`<circle cy="2.9" r=".65" fill="#e3d36a"/>`,
scars:ln('M-9-3l8 3M3 4l6-3',.9,'#e8dcc8')+ln('M-7-3.4l-.8 1.9M-4.6-2.5l-.8 1.9M5-.1 5.8 1.8',.6,'#e8dcc8')};
const TQ={neck:30.4,upper_arm:44,forearm:74,thigh:120,shin:153};
const list=[],clip=k=>`<clipPath id="c"><polygon points="${SEG[k]}"/></clipPath>`;
const add=(n,g,o={})=>list.push({n,g,s:SCALE,...o});
const box=k=>{const p=SEG[k].split(' ').map(q=>q.split(',').map(Number)),x=p.map(q=>q[0]),y=p.map(q=>q[1]);return[Math.min(...x),Math.min(...y),Math.max(...x),Math.max(...y)]};
for(const k in SEG){const pl=a=>`<polygon points="${SEG[k]}" stroke-linejoin="round" ${a}/>`,[x,y]=CEN[k],by=k=='head'?8:y;
 add('fill_'+k,pl(''));add('line_'+k,pl(`fill="none" stroke="${W}"`));add('sel_'+k,pl(`fill="none" stroke="${W}" stroke-width="1.6"`));
 add('dash_'+k,pl(`fill="none" stroke="${W}" stroke-dasharray="2.4 1.8"`));add('bone_'+k,BONE[k]);
 add('mini_'+k,pl(`stroke="#14181b" stroke-width="1.7"`),{s:MINI});
 add('band_'+k,clip(k)+`<g clip-path="url(#c)"><rect x="${x-30}" y="${by-5}" width="60" height="10" fill="#e9e4d6"/><path d="M${x-30} ${by+1}l60-6M${x-30} ${by+5}l60-6" stroke="#b9b19c" stroke-width=".7"/></g>`,{b:box(k)});
 if(TQ[k])add('tq_'+k,clip(k)+`<g clip-path="url(#c)"><rect y="${TQ[k]}" width="120" height="4.6" fill="#e07b28"/><path d="M0 ${TQ[k]+2.3}h120" stroke="#8a4310" stroke-width=".7"/></g>`,{b:box(k)});
 if(box(k)[0]>60||k=='upper_arm'){const a={hand:7,foot:6}[k]||12;add('splint_'+k,`<path d="M${x-6} ${y-a}V${y+a}M${x+6} ${y-a}V${y+a}" stroke="#d9b98a" stroke-width="1.8"/><path d="M${x-6.6} ${y-a+3}h13.2M${x-6.6} ${y+a-3}h13.2" stroke="#e9e4d6" stroke-width="1.6"/>`)}}
for(const k in ORG)add('organ_'+k,ORG[k]);
for(const k in MARK)add('mark_'+k,MARK[k]);
for(const e of list){const s=document.createElementNS('http://www.w3.org/2000/svg','svg');s.innerHTML=`<g fill="${W}">${e.g}</g>`;document.body.append(s);let b=e.b;
 if(!b){const q=s.firstChild.getBBox();b=[q.x,q.y,q.x+q.width,q.y+q.height]}
 const m=e.b?.5:2;e.x0=Math.floor(b[0]-m);e.y0=Math.floor(b[1]-m);e.w=Math.ceil(b[2]+m)-e.x0;e.h=Math.ceil(b[3]+m)-e.y0;e.el=s;e.pw=Math.ceil(e.w*e.s);e.ph=Math.ceil(e.h*e.s)}
list.sort((a,b)=>b.ph-a.ph);let X=2,Y=2,row=0;
for(const e of list){if(X+e.pw+2>1024){X=2;Y+=row+3;row=0}e.px=X;e.py=Y;X+=e.pw+3;row=Math.max(row,e.ph);
 const s=e.el;s.setAttribute('width',e.pw);s.setAttribute('height',e.ph);s.setAttribute('viewBox',`${e.x0} ${e.y0} ${e.pw/e.s} ${e.ph/e.s}`);s.style.left=e.px+'px';s.style.top=e.py+'px'}
// Имя clipPath одинаковое у всех: развести.
list.forEach((e,i)=>{e.el.innerHTML=e.el.innerHTML.replaceAll('id="c"',`id="c${i}"`).replaceAll('url(#c)',`url(#c${i})`).replaceAll('url("#c")',`url(#c${i})`)});
document.getElementById('out').textContent=JSON.stringify({h:Y+row+2,cen:CEN,seg:SEG,s:list.map(e=>[e.n,e.px,e.py,e.pw,e.ph,e.x0,e.y0,e.s])});
</script>"""


def run(exe, *args):
    return subprocess.run([exe, "--headless", "--disable-gpu", "--hide-scrollbars", "--force-device-scale-factor=1", "--force-color-profile=srgb", *args],
                          capture_output=True, timeout=120).stdout.decode("utf-8", "replace")


def bleed(img, steps=6):
    """Цвет прозрачных точек берётся у соседей, иначе сглаживание тянет к краям чёрную кайму."""
    a = np.asarray(img.convert("RGBA")).astype(np.float32)
    rgb, known = a[..., :3].copy(), a[..., 3] > 0
    for _ in range(steps):
        tot, cnt = np.zeros_like(rgb), np.zeros(known.shape, np.float32)
        for dy, dx in ((0, 1), (0, -1), (1, 0), (-1, 0)):
            k = np.roll(known, (dy, dx), (0, 1))
            tot += np.roll(rgb, (dy, dx), (0, 1)) * k[..., None]
            cnt += k
        new = ~known & (cnt > 0)
        rgb[new] = tot[new] / cnt[new][:, None]
        known |= new
    return Image.fromarray(np.dstack([rgb, a[..., 3]]).round().astype(np.uint8), "RGBA")


def main():
    exe = next(b for b in BROWSERS if os.path.exists(b))
    with tempfile.TemporaryDirectory(ignore_cleanup_errors=True) as d:
        page, shot = os.path.join(d, "a.html"), os.path.join(d, "a.png")
        open(page, "w", encoding="utf-8").write(PAGE)
        url, prof = "file:///" + page.replace("\\", "/"), "--user-data-dir=" + os.path.join(d, "p")
        dom = run(exe, prof, "--dump-dom", url)
        t = json.loads(html.unescape(re.search(r'<pre id="out">(.*?)</pre>', dom, re.S).group(1)))
        height = (t["h"] + 63) // 64 * 64
        run(exe, prof, "--default-background-color=00000000", "--window-size=%d,%d" % (WIDTH, height), "--screenshot=" + shot, url)
        img = Image.open(shot)
        img.load()
    assert img.size == (WIDTH, height), img.size
    bleed(img).save(PNG, optimize=True)
    open(PNG + ".mcmeta", "w", newline="\n").write('{"texture": {"blur": true, "clamp": true}}\n')
    num = lambda v: ("%g" % v) + "f"
    out = ["package faygolover.rpmedicine.client;", "", "import java.util.HashMap;", "import java.util.Map;", "",
           "/** Таблица атласа textures/gui/body.png. Создаёт scripts/panel_art.py, руками не править. Единицы — поле 120×210. */",
           "final class BodySprites {", "    private BodySprites() {}", "",
           "    /** Прямоугольник атласа в точках, левый верхний угол на поле и точек атласа на единицу поля. */",
           "    record Sprite(int u, int v, int w, int h, float x, float y, float scale) {}", "",
           "    static final int WIDTH = %d, HEIGHT = %d;" % (WIDTH, height), "    static final Map<String, Sprite> ALL = new HashMap<>();",
           "    /** Контуры участков: x, y по очереди. Участки рук и ног — для левой стороны тела. */",
           "    static final Map<String, float[]> OUTLINES = new HashMap<>();", "    static final Map<String, float[]> CENTERS = new HashMap<>();", "",
           "    static {"]
    for n, u, v, w, h, x, y, s in sorted(t["s"]):
        out.append('        ALL.put("%s", new Sprite(%d, %d, %d, %d, %s, %s, %s));' % (n, u, v, w, h, num(x), num(y), num(s)))
    for k, p in t["seg"].items():
        out.append('        OUTLINES.put("%s", new float[]{%s});' % (k, ", ".join(num(float(c)) for c in re.split("[ ,]", p))))
    for k, (x, y) in t["cen"].items():
        out.append('        CENTERS.put("%s", new float[]{%s, %s});' % (k, num(x), num(y)))
    out += ["    }", "}", ""]
    open(JAVA, "w", encoding="utf-8", newline="\n").write("\n".join(out))
    print("спрайтов:", len(t["s"]), "высота:", t["h"], "png, байт:", os.path.getsize(PNG))


main()
