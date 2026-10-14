// Галерея моделей предметов RP Medicine: вид в слоте, от 1-го и 3-го лица — по тем же преобразованиям, что в игре
// (ItemTransform, ItemInHandRenderer, ItemInHandLayer), правка display по контекстам и отметки «нравится / нет».
import * as THREE from 'three';
import { OrbitControls } from 'three/addons/controls/OrbitControls.js';

const CTX = ['gui', 'firstperson_righthand', 'thirdperson_righthand', 'ground'];
const DEF = {
  gui: { rotation: [0, 0, 0], translation: [0, 0, 0], scale: [1, 1, 1] },
  firstperson_righthand: { rotation: [0, -90, 25], translation: [1.13, 3.2, 1.13], scale: [0.68, 0.68, 0.68] },
  thirdperson_righthand: { rotation: [0, 0, 0], translation: [0, 3, 1], scale: [0.55, 0.55, 0.55] },
  ground: { rotation: [0, 0, 0], translation: [0, 2, 0], scale: [0.5, 0.5, 0.5] },
};

// entries — строки списка: предмет или группа (одна модель, разные текстуры). cur — показанный вариант, entry — его строка.
let items = [], entries = [], review = { items: {} }, cur = null, entry = null, ctx = 'gui', filter = 'all';
const texCache = new Map(), modelCache = new Map();
const $ = s => document.querySelector(s);

// ------------------------------------------------------------------ данные
async function load() {
  items = await (await fetch('data/items.json', { cache: 'no-store' })).json();
  const groups = await fetch('data/groups.json', { cache: 'no-store' }).then(r => r.ok ? r.json() : []).catch(() => []);
  review = await (await fetch('api/review', { cache: 'no-store' })).json();
  review.items ??= {};
  const byId = new Map(items.map(i => [i.id, i]));
  const inGroup = new Set();
  for (const g of groups) {
    const members = g.members.map(id => byId.get(id)).filter(Boolean);
    members.forEach(m => inGroup.add(m.id));
    entries.push({ key: 'g:' + g.key, name: g.name, members });
  }
  for (const it of items) if (!inGroup.has(it.id)) entries.push({ key: it.id, name: it.name, members: [it] });
  entries.sort((a, b) => a.name.localeCompare(b.name, 'ru'));
  renderList();
  const last = localStorage.getItem('rpm_gallery_item');
  const e = entries.find(x => x.members.some(m => m.id === last)) || entries[0];
  select(e, e.members.find(m => m.id === last));
}

// Сохраняем только изменённые предметы (заплаткой): галерею могут править несколько человек сразу.
let saveTimer = null;
const dirty = new Set();
function save() {
  clearTimeout(saveTimer);
  saveTimer = setTimeout(async () => {
    const patch = {};
    for (const id of dirty) patch[id] = review.items[id] || null;
    dirty.clear();
    $('#saved').textContent = 'сохраняю…';
    try {
      const r = await fetch('api/review', { method: 'POST', body: JSON.stringify({ patch }) });
      const j = await r.json();
      $('#saved').textContent = r.ok ? 'сохранено ' + j.saved_at : 'ошибка сохранения';
      if (r.ok) merge(j.items);
    } catch (e) {
      for (const id of Object.keys(patch)) dirty.add(id);
      $('#saved').textContent = 'нет связи — повторю';
      setTimeout(save, 3000);
    }
  }, 400);
}

/** Чужие правки с сервера — кроме того, что сами ещё не отправили. */
function merge(server) {
  let changedCur = false;
  const ids = new Set([...Object.keys(server), ...Object.keys(review.items)]);
  for (const id of ids) {
    if (dirty.has(id)) continue;
    const a = JSON.stringify(review.items[id] || null), b = JSON.stringify(server[id] || null);
    if (a === b) continue;
    if (server[id]) review.items[id] = server[id]; else delete review.items[id];
    if (entry && entry.members.some(m => m.id === id)) changedCur = true;
  }
  renderList();
  if (changedCur && document.activeElement?.tagName !== 'INPUT' && document.activeElement?.tagName !== 'TEXTAREA') {
    refreshDisplay();
    buildSliders();
    const r = review.items[cur.id] || {};
    document.querySelectorAll('#mark button').forEach(b => b.classList.toggle('on', (r.mark || '') === b.dataset.m && !!b.dataset.m));
    $('#comment').value = r.comment || '';
  }
}
setInterval(async () => {
  if (dirty.size) return;
  try {
    const r = await fetch('api/review', { cache: 'no-store' });
    if (r.ok) merge((await r.json()).items || {});
  } catch (e) { /* нет связи — попробуем позже */ }
}, 15000);

function rec(id) { return review.items[id] ??= {}; }

/** Правка для всей строки: в группе — каждому предмету одинаково. */
function forAll(fn) {
  for (const m of entry.members) {
    dirty.add(m.id);
    fn(rec(m.id), m);
    if (!Object.keys(review.items[m.id]).length) delete review.items[m.id];
  }
}

/** Текущий display: правка из отзыва, иначе исходный из модели, иначе ванильный по умолчанию. */
function disp(item, c) {
  const r = review.items[item.id];
  const d = r?.display?.[c] || item.display[c] || DEF[c];
  return {
    rotation: [...(d.rotation || [0, 0, 0])],
    translation: [...(d.translation || [0, 0, 0])],
    scale: [...(d.scale || [1, 1, 1])],
  };
}

function changed(item) {
  const r = review.items[item.id];
  return (!!r?.display && Object.keys(r.display).length > 0) || !!r?.hold;
}

// Хват: одной рукой (как обычно) или двумя (руки перед грудью, предмет между ними) — как в игре (client/HoldPoses).
const HOLD_DEF = { arms: [-48.7, 20.05], fp: { translation: [0, -1.92, -1.92], rotation: [0, 0, 0], scale: [0.55, 0.55, 0.55] } };
function hold(item) {
  const base = item.hold || { mode: 'one' };
  const r = review.items[item.id]?.hold || {};
  const fp = { ...HOLD_DEF.fp, ...(base.fp || {}), ...(r.fp || {}) };
  return {
    mode: r.mode || base.mode || 'one',
    arms: [...(r.arms || base.arms || HOLD_DEF.arms)],
    fp: { translation: [...fp.translation], rotation: [...fp.rotation], scale: [...fp.scale] },
  };
}
function twoHands() { return !!cur && hold(cur).mode === 'two'; }
/** Правки хвата — целиком (режим, руки, вид от 1-го лица), чтобы игра получила всё сразу. */
function setHold(fn) {
  const h = hold(cur);
  fn(h);
  forAll(r => { r.hold = structuredClone(h); });
  refreshDisplay();
  save();
  renderList();
}
function entryChanged(e) { return e.members.some(changed); }

// ------------------------------------------------------------------ список
function renderList() {
  const q = $('#search').value.trim().toLowerCase();
  const ul = $('#list');
  ul.innerHTML = '';
  let nLike = 0, nDis = 0;
  for (const e of entries) {
    const r = review.items[e.members[0].id] || {};
    if (r.mark === 'like') nLike++;
    if (r.mark === 'dislike') nDis++;
    const hay = [e.name, ...e.members.flatMap(m => [m.name, m.id])].join(' ').toLowerCase();
    if (q && !hay.includes(q)) continue;
    if (filter === 'like' && r.mark !== 'like') continue;
    if (filter === 'dislike' && r.mark !== 'dislike') continue;
    if (filter === 'none' && r.mark) continue;
    if (filter === 'changed' && !entryChanged(e)) continue;
    const li = document.createElement('li');
    li.dataset.key = e.key;
    const n = e.members.length;
    li.innerHTML = `<img src="${e.members[0].icon || ''}" alt=""><span>${e.name}${n > 1 ? ` <span class="grp">×${n}</span>` : ''}${entryChanged(e) ? ' <span class="ch">вид</span>' : ''}${r.comment ? ' 💬' : ''}</span>
      <span class="st">${r.mark === 'like' ? '👍' : r.mark === 'dislike' ? '👎' : ''}</span>`;
    if (entry && entry.key === e.key) li.classList.add('sel');
    li.onclick = () => select(e);
    ul.appendChild(li);
  }
  $('#stats').textContent = `${entries.length} строк (${items.length} предметов) · 👍 ${nLike} · 👎 ${nDis}`;
}

$('#search').oninput = renderList;
document.querySelectorAll('#filters button').forEach(b => b.onclick = () => {
  document.querySelectorAll('#filters button').forEach(x => x.classList.toggle('on', x === b));
  filter = b.dataset.f;
  renderList();
});

// ------------------------------------------------------------------ модель
function loadTex(url) {
  if (!texCache.has(url)) {
    texCache.set(url, new Promise(res => new THREE.TextureLoader().load(url, t => {
      t.flipY = false;
      t.magFilter = THREE.NearestFilter;
      t.minFilter = THREE.NearestFilter;
      t.colorSpace = THREE.SRGBColorSpace;
      res(t);
    }, undefined, () => res(null))));
  }
  return texCache.get(url);
}

/** Модель в пикселях блока (0–16) -> группа в блоках с началом в центре блока (как после translate(-0,5)). */
async function buildModel(item) {
  if (!modelCache.has(item.id)) {
    modelCache.set(item.id, (async () => {
      const quads = await (await fetch(`data/models/${item.id}.json`, { cache: 'no-store' })).json();
      const byTex = new Map();
      for (const q of quads) {
        if (!byTex.has(q.t)) byTex.set(q.t, []);
        byTex.get(q.t).push(q);
      }
      const proto = [];
      for (const [url, qs] of byTex) {
        const pos = [], uv = [], idx = [];
        for (const q of qs) {
          const b = pos.length / 3;
          for (let k = 0; k < 4; k++) { pos.push(...q.p[k]); uv.push(q.uv[k][0], q.uv[k][1]); }
          idx.push(b, b + 1, b + 2, b, b + 2, b + 3);
        }
        const g = new THREE.BufferGeometry();
        g.setAttribute('position', new THREE.Float32BufferAttribute(pos, 3));
        g.setAttribute('uv', new THREE.Float32BufferAttribute(uv, 2));
        g.setIndex(idx);
        g.computeVertexNormals();
        proto.push({ g, tex: await loadTex(url) });
      }
      return proto;
    })());
  }
  const proto = await modelCache.get(item.id);
  const inner = new THREE.Group();
  // Как в игре: JSON-модели и плоские иконки рисуются только снаружи (грани у выгрузки повёрнуты внутрь — BackSide),
  // client/geo — с обеих сторон. Иначе прижатые друг к другу грани мерцают только в галерее (Г2).
  const side = item.kind === 'geo' ? THREE.DoubleSide : THREE.BackSide;
  for (const { g, tex } of proto) {
    const m = new THREE.MeshLambertMaterial({ map: tex, side, alphaTest: 0.1, transparent: true });
    inner.add(new THREE.Mesh(g, m));
  }
  inner.scale.setScalar(1 / 16);
  inner.position.set(-0.5, -0.5, -0.5);
  const holder = new THREE.Group();
  holder.add(inner);
  return holder;
}

/** display Minecraft: translate(t/16) · rotationXYZ · scale. */
function applyDisplay(group, d) {
  group.position.set(d.translation[0] / 16, d.translation[1] / 16, d.translation[2] / 16);
  group.rotation.set(THREE.MathUtils.degToRad(d.rotation[0]), THREE.MathUtils.degToRad(d.rotation[1]),
    THREE.MathUtils.degToRad(d.rotation[2]), 'XYZ');
  group.scale.set(d.scale[0], d.scale[1], d.scale[2]);
}

// ------------------------------------------------------------------ сцены
function makeRenderer(canvas, alpha = false) {
  const r = new THREE.WebGLRenderer({ canvas, antialias: false, alpha });
  r.setPixelRatio(1);
  return r;
}

function lights(scene, flat) {
  if (flat) { scene.add(new THREE.AmbientLight(0xffffff, 2.6)); return; }
  scene.add(new THREE.AmbientLight(0xffffff, 1.2));
  const a = new THREE.DirectionalLight(0xffffff, 1.6); a.position.set(-0.6, 1, 0.9); scene.add(a);
  const b = new THREE.DirectionalLight(0xffffff, 0.5); b.position.set(0.7, 0.3, -0.6); scene.add(b);
}

// Слот: ортокамера ровно на 1 блок (= 16 px слота), как GuiGraphics.renderItem (scale 16).
const gui = { r: makeRenderer($('#v-gui')), r1: makeRenderer($('#v-gui1')), cam: new THREE.OrthographicCamera(-0.5, 0.5, 0.5, -0.5, -10, 10) };
gui.cam.position.z = 5;

// 1-е лицо: камера в глазу, FOV 70; предмет — translate(0,56; −0,52; −0,72) (ItemInHandRenderer.applyItemArmTransform).
const fp = { r: makeRenderer($('#v-fp')), cam: new THREE.PerspectiveCamera(70, 16 / 10, 0.01, 100) };

// 3-е лицо: игрок по HumanoidModel, предмет в правой руке (ItemInHandLayer).
const tp = { r: makeRenderer($('#v-tp')), cam: new THREE.PerspectiveCamera(45, 16 / 10, 0.05, 100) };
tp.cam.position.set(-1.9, 1.5, 2.6);
tp.ctl = new OrbitControls(tp.cam, $('#v-tp'));
tp.ctl.target.set(-0.2, 0.95, 0);
tp.ctl.update();

const free = { r: makeRenderer($('#v-free')), cam: new THREE.PerspectiveCamera(40, 16 / 10, 0.01, 100) };
free.cam.position.set(1.2, 0.9, 1.6);
free.ctl = new OrbitControls(free.cam, $('#v-free'));
free.ctl.target.set(0, 0, 0);
free.ctl.update();

function slotBackground() {
  const c = document.createElement('canvas');
  c.width = c.height = 18;
  const g = c.getContext('2d');
  g.fillStyle = '#373737'; g.fillRect(0, 0, 18, 18);
  g.fillStyle = '#ffffff'; g.fillRect(1, 17, 17, 1); g.fillRect(17, 1, 1, 17);
  g.fillStyle = '#8b8b8b'; g.fillRect(1, 1, 16, 16);
  const t = new THREE.CanvasTexture(c);
  t.magFilter = THREE.NearestFilter;
  return t;
}
const SLOT_BG = slotBackground();

function skyGround(scene) {
  scene.background = new THREE.Color(0x87b5ff);
  const ground = new THREE.Mesh(new THREE.PlaneGeometry(60, 60), new THREE.MeshLambertMaterial({ color: 0x6aa04a }));
  ground.rotation.x = -Math.PI / 2;
  return ground;
}

// Модель игрока: части HumanoidModel (пиксели, ось y вниз) — опора и куб.
const PARTS = {
  head: { pivot: [0, 0, 0], from: [-4, -8, -4], size: [8, 8, 8], color: 0xc69c7a },
  body: { pivot: [0, 0, 0], from: [-4, 0, -2], size: [8, 12, 4], color: 0x3d6fb0 },
  rightArm: { pivot: [-5, 2, 0], from: [-3, -2, -2], size: [4, 12, 4], color: 0xb88c6a, rot: [-Math.PI / 10, 0, 0] },
  leftArm: { pivot: [5, 2, 0], from: [-1, -2, -2], size: [4, 12, 4], color: 0xc69c7a },
  rightLeg: { pivot: [-1.9, 12, 0], from: [-2, 0, -2], size: [4, 12, 4], color: 0x2d3550 },
  leftLeg: { pivot: [1.9, 12, 0], from: [-2, 0, -2], size: [4, 12, 4], color: 0x2d3550 },
};

/** Матрица корня сущности: YP(180) · scale(−1,−1,1) · scale(0,9375) · translate(0, −1,501, 0) (LivingEntityRenderer). */
function entityMatrix() {
  const m = new THREE.Matrix4().makeRotationY(Math.PI);
  m.multiply(new THREE.Matrix4().makeScale(-1, -1, 1));
  m.multiply(new THREE.Matrix4().makeScale(0.9375, 0.9375, 0.9375));
  m.multiply(new THREE.Matrix4().makeTranslation(0, -1.501, 0));
  return m;
}

/** ModelPart.translateAndRotate: translate(pivot/16) · rotationZYX(z, y, x). */
function partMatrix(p) {
  const m = new THREE.Matrix4().makeTranslation(p.pivot[0] / 16, p.pivot[1] / 16, p.pivot[2] / 16);
  const r = p.rot || [0, 0, 0];
  m.multiply(new THREE.Matrix4().makeRotationFromEuler(new THREE.Euler(r[0], r[1], r[2], 'ZYX')));
  return m;
}

/** Руки по хвату: одной — правая чуть вперёд (ванильная поза с предметом), двумя — обе вперёд и внутрь. */
function armParts(h) {
  const parts = structuredClone(PARTS);
  if (h.mode === 'two') {
    const x = THREE.MathUtils.degToRad(h.arms[0]), y = THREE.MathUtils.degToRad(h.arms[1]);
    parts.rightArm.rot = [x, -y, 0];
    parts.leftArm.rot = [x, y, 0];
  }
  return parts;
}

function buildPlayer(parts = PARTS) {
  const root = new THREE.Group();
  const em = entityMatrix();
  for (const p of Object.values(parts)) {
    const geo = new THREE.BoxGeometry(p.size[0] / 16, p.size[1] / 16, p.size[2] / 16);
    geo.translate((p.from[0] + p.size[0] / 2) / 16, (p.from[1] + p.size[1] / 2) / 16, (p.from[2] + p.size[2] / 2) / 16);
    const mesh = new THREE.Mesh(geo, new THREE.MeshLambertMaterial({ color: p.color }));
    mesh.matrixAutoUpdate = false;
    mesh.matrix.copy(em.clone().multiply(partMatrix(p)));
    root.add(mesh);
  }
  return root;
}

/** Предмет в правой руке: рука · XP(−90) · YP(180) · translate(1/16; 0,125; −0,625), дальше display. */
function handMatrix(parts = PARTS) {
  const m = entityMatrix().multiply(partMatrix(parts.rightArm));
  m.multiply(new THREE.Matrix4().makeRotationX(-Math.PI / 2));
  m.multiply(new THREE.Matrix4().makeRotationY(Math.PI));
  m.multiply(new THREE.Matrix4().makeTranslation(1 / 16, 0.125, -0.625));
  return m;
}

let scenes = null;

/** Рука игрока (ModelPart без поворота, как PlayerRenderer.renderRightHand/LeftHand): пиксели модели, ось y вниз. */
function fpArm(right) {
  const p = right ? PARTS.rightArm : PARTS.leftArm;
  const geo = new THREE.BoxGeometry(p.size[0] / 16, p.size[1] / 16, p.size[2] / 16);
  geo.translate((p.pivot[0] + p.from[0] + p.size[0] / 2) / 16, (p.pivot[1] + p.from[1] + p.size[1] / 2) / 16,
    (p.pivot[2] + p.from[2] + p.size[2] / 2) / 16);
  const mesh = new THREE.Mesh(geo, new THREE.MeshLambertMaterial({ color: p.color }));
  mesh.matrixAutoUpdate = false;
  const f = right ? 1 : -1;
  const m = new THREE.Matrix4().makeRotationY(THREE.MathUtils.degToRad(90));
  m.multiply(new THREE.Matrix4().makeRotationY(THREE.MathUtils.degToRad(92)));
  m.multiply(new THREE.Matrix4().makeRotationX(THREE.MathUtils.degToRad(45)));
  m.multiply(new THREE.Matrix4().makeRotationZ(THREE.MathUtils.degToRad(f * -41)));
  m.multiply(new THREE.Matrix4().makeTranslation(f * 0.3, -1.1, 0.45));
  mesh.matrix.copy(m);
  return mesh;
}

/** Корень вида двумя руками от 1-го лица (взгляд прямо): translate(0; −0,46; −0,72) · XP(−85). */
function fpTwoRoot() {
  const g = new THREE.Group();
  g.matrixAutoUpdate = false;
  g.matrix.copy(new THREE.Matrix4().makeTranslation(0, 0.04 - 0.5, -0.72)
    .multiply(new THREE.Matrix4().makeRotationX(THREE.MathUtils.degToRad(-85))));
  g.add(fpArm(true), fpArm(false));
  return g;
}

/** Предмет между руками: сдвиг/поворот/размер хвата, дальше display «fixed» (renderStatic FIXED). */
function fixedDisplay(item) {
  const d = item.display.fixed || { rotation: [0, 180, 0], translation: [0, 0, 0], scale: [1, 1, 1] };
  return { rotation: d.rotation || [0, 0, 0], translation: d.translation || [0, 0, 0], scale: d.scale || [1, 1, 1] };
}

async function show(item) {
  // Слот
  const gs = new THREE.Scene();
  lights(gs, item.light === 'front');
  const bg = new THREE.Mesh(new THREE.PlaneGeometry(18 / 16, 18 / 16), new THREE.MeshBasicMaterial({ map: SLOT_BG }));
  bg.position.z = -3;
  gs.add(bg);
  const gm = await buildModel(item);
  gs.add(gm);

  // 1-е лицо
  const fs = new THREE.Scene();
  lights(fs, false);
  const fground = skyGround(fs);
  fground.position.y = -1.62;
  fs.add(fground);
  const fm = await buildModel(item);
  const fpRoot = new THREE.Group();
  fpRoot.position.set(0.56, -0.52, -0.72);
  fpRoot.add(fm);
  fs.add(fpRoot);
  // Двумя руками: руки и предмет (внутри — holdFp: сдвиг хвата, в нём — модель с display «fixed»).
  const two = fpTwoRoot();
  const holdFp = new THREE.Group();
  const fm2 = await buildModel(item);
  holdFp.add(fm2);
  two.add(holdFp);
  fs.add(two);

  // 3-е лицо
  const ts = new THREE.Scene();
  lights(ts, false);
  ts.add(skyGround(ts));
  const player = new THREE.Group();
  ts.add(player);
  const tm = await buildModel(item);
  const handRoot = new THREE.Group();
  handRoot.matrixAutoUpdate = false;
  handRoot.add(tm);
  ts.add(handRoot);

  // Модель сама по себе
  const xs = new THREE.Scene();
  lights(xs, false);
  xs.background = new THREE.Color(0x2a2d35);
  const xm = await buildModel(item);
  xs.add(xm);
  xs.add(new THREE.GridHelper(1, 16, 0x555555, 0x3a3a3a)).position.y = -0.5;

  scenes = { gs, gm, fs, fm, fpRoot, two, holdFp, fm2, ts, tm, player, handRoot, xs };
  refreshDisplay();
}

function refreshDisplay() {
  if (!scenes || !cur) return;
  applyDisplay(scenes.gm, disp(cur, 'gui'));
  applyDisplay(scenes.fm, disp(cur, 'firstperson_righthand'));
  applyDisplay(scenes.tm, disp(cur, 'thirdperson_righthand'));
  const h = hold(cur);
  scenes.fpRoot.visible = h.mode !== 'two';
  scenes.two.visible = h.mode === 'two';
  applyDisplay(scenes.holdFp, h.fp);
  applyDisplay(scenes.fm2, fixedDisplay(cur));
  // 3-е лицо: игрок с руками по хвату, предмет — в правой руке.
  const parts = armParts(h);
  scenes.player.clear();
  scenes.player.add(buildPlayer(parts));
  scenes.handRoot.matrix.copy(handMatrix(parts));
  document.querySelectorAll('#hold button').forEach(b => b.classList.toggle('on', b.dataset.h === h.mode));
  $('#holdhint').textContent = h.mode === 'two'
    ? '1-е лицо — где предмет между руками; 3-е лицо — наклон и разведение рук.'
    : '';
}

function fit(r, w, h) {
  const c = r.domElement;
  if (c.width !== w || c.height !== h) r.setSize(w, h, false);
}

function loop() {
  requestAnimationFrame(loop);
  if (!scenes) return;
  fit(gui.r, 240, 240); gui.r.render(scenes.gs, gui.cam);
  fit(gui.r1, 36, 36); gui.r1.render(scenes.gs, gui.cam);
  for (const [v, s, el] of [[fp, scenes.fs, '#v-fp'], [tp, scenes.ts, '#v-tp'], [free, scenes.xs, '#v-free']]) {
    const c = $(el);
    const w = c.clientWidth || 400, h = c.clientHeight || Math.round(w / 1.6);
    if (v.cam.aspect !== w / h) { v.cam.aspect = w / h; v.cam.updateProjectionMatrix(); }
    fit(v.r, w, h);
    v.r.render(s, v.cam);
  }
}
loop();

// ------------------------------------------------------------------ выбор и правка
async function select(e, variant) {
  if (!e) return;
  entry = e;
  const item = variant || e.members[0];
  cur = item;
  localStorage.setItem('rpm_gallery_item', item.id);
  $('#name').textContent = e.name;
  const grp = e.members.length > 1;
  $('#kind').textContent = `${grp ? item.name + ' · ' : ''}${item.id} · ${{ geo: '3D (client/geo)', json: '3D (JSON)', flat: 'плоская' }[item.kind] || item.kind}`;
  // Варианты группы: та же модель, другая текстура.
  const vb = $('#variants');
  vb.innerHTML = '';
  vb.hidden = !grp;
  if (grp) {
    const hint = document.createElement('span');
    hint.className = 'hint';
    hint.textContent = `Группа: одна модель, ${e.members.length} текстур. Вид, отметка и комментарий — сразу для всех.`;
    vb.appendChild(hint);
    for (const m of e.members) {
      const b = document.createElement('button');
      b.innerHTML = `<img src="${m.icon || ''}" alt="">${m.name}`;
      b.classList.toggle('on', m === item);
      b.onclick = () => select(e, m);
      vb.appendChild(b);
    }
  }
  const r = review.items[item.id] || {};
  document.querySelectorAll('#mark button').forEach(b => b.classList.toggle('on', (r.mark || '') === b.dataset.m && !!b.dataset.m));
  $('#comment').value = r.comment || '';
  document.querySelectorAll('#list li').forEach(li => li.classList.toggle('sel', li.dataset.key === e.key));
  const kind = $('#kind').textContent;
  $('#kind').textContent = kind + ' · загрузка…';
  try {
    await show(item);
    if (cur === item) $('#kind').textContent = kind;
  } catch (err) {
    console.error(err);
    $('#kind').textContent += ' · ошибка: ' + err;
  }
  buildSliders();
}

document.querySelectorAll('#mark button').forEach(b => b.onclick = () => {
  forAll(r => { if (b.dataset.m) r.mark = b.dataset.m; else delete r.mark; });
  document.querySelectorAll('#mark button').forEach(x => x.classList.toggle('on', x === b && !!b.dataset.m));
  save();
  renderList();
});
$('#comment').oninput = () => {
  const c = $('#comment').value;
  forAll(r => { if (c) r.comment = c; else delete r.comment; });
  save();
};

document.querySelectorAll('#ctxtabs button').forEach(b => b.onclick = () => {
  document.querySelectorAll('#ctxtabs button').forEach(x => x.classList.toggle('on', x === b));
  ctx = b.dataset.c;
  buildSliders();
});

const AXES = [
  ['rotation', 'Поворот', -180, 180, 1],
  ['translation', 'Сдвиг', -16, 16, 0.25],
  ['scale', 'Размер', 0.05, 3, 0.01],
];

function setValue(kind, axis, v) {
  if (kind === 'arms') return setHold(h => { h.arms[axis] = v; });
  if (twoHands() && ctx === 'firstperson_righthand') {
    return setHold(h => {
      if (kind === 'scale' && axis === 3) h.fp.scale = [v, v, v];
      else h.fp[kind][axis] = v;
    });
  }
  const d = disp(cur, ctx);
  if (kind === 'scale' && axis === 3) d.scale = [v, v, v];
  else d[kind][axis] = v;
  forAll(r => { r.display ??= {}; r.display[ctx] = structuredClone(d); });
  refreshDisplay();
  save();
}

function buildSliders() {
  const box = $('#sliders');
  box.innerHTML = '';
  const fpTwo = twoHands() && ctx === 'firstperson_righthand';
  const h = hold(cur);
  const baseHold = { ...HOLD_DEF, ...(cur.hold || {}) };
  const d = fpTwo ? h.fp : disp(cur, ctx);
  const orig = fpTwo ? { ...HOLD_DEF.fp, ...(baseHold.fp || {}) } : cur.display[ctx] || DEF[ctx];
  if (fpTwo) box.insertAdjacentHTML('beforeend', '<div class="sep">Предмет между руками (двумя руками)</div>');
  for (const [kind, label, min, max, step] of AXES) {
    const axes = kind === 'scale' ? [3, 0, 1, 2] : [0, 1, 2];
    for (const a of axes) {
      const name = a === 3 ? `${label} (всё)` : `${label} ${'XYZ'[a]}`;
      const val = a === 3 ? d.scale[0] : d[kind][a];
      const o = a === 3 ? (orig.scale || [1])[0] : (orig[kind] || [0, 0, 0])[a];
      const row = document.createElement('div');
      row.className = 'row' + (Math.abs(val - o) > 1e-6 ? ' changed' : '');
      row.innerHTML = `<label title="исходное: ${o}">${name}</label><input type="range" min="${min}" max="${max}" step="${step}" value="${val}">
        <input type="number" min="${min}" max="${max}" step="${step}" value="${val}">`;
      const [rng, num] = row.querySelectorAll('input');
      rng.oninput = () => { num.value = rng.value; setValue(kind, a, +rng.value); row.classList.toggle('changed', Math.abs(+rng.value - o) > 1e-6); };
      num.onchange = () => { rng.value = num.value; setValue(kind, a, +num.value); row.classList.toggle('changed', Math.abs(+num.value - o) > 1e-6); };
      box.appendChild(row);
    }
  }
  if (twoHands() && ctx === 'thirdperson_righthand') {
    box.insertAdjacentHTML('beforeend', '<div class="sep">Руки (двумя руками)</div>');
    [['Наклон рук вперёд', -120, 30], ['Разведение рук', -30, 60]].forEach(([name, min, max], a) => {
      const val = h.arms[a], o = (baseHold.arms || HOLD_DEF.arms)[a];
      const row = document.createElement('div');
      row.className = 'row' + (Math.abs(val - o) > 1e-6 ? ' changed' : '');
      row.innerHTML = `<label title="исходное: ${o}">${name}</label><input type="range" min="${min}" max="${max}" step="0.5" value="${val}">
        <input type="number" min="${min}" max="${max}" step="0.5" value="${val}">`;
      const [rng, num] = row.querySelectorAll('input');
      rng.oninput = () => { num.value = rng.value; setValue('arms', a, +rng.value); row.classList.toggle('changed', Math.abs(+rng.value - o) > 1e-6); };
      num.onchange = () => { rng.value = num.value; setValue('arms', a, +num.value); row.classList.toggle('changed', Math.abs(+num.value - o) > 1e-6); };
      box.appendChild(row);
    });
  }
}

document.querySelectorAll('#hold button').forEach(b => b.onclick = () => {
  setHold(h => { h.mode = b.dataset.h; });
  buildSliders();
});

$('#reset').onclick = () => {
  const resetHold = twoHands() && (ctx === 'firstperson_righthand' || ctx === 'thirdperson_righthand');
  forAll(r => {
    if (resetHold) delete r.hold;
    if (r.display) {
      delete r.display[ctx];
      if (!Object.keys(r.display).length) delete r.display;
    }
  });
  refreshDisplay();
  buildSliders();
  save();
  renderList();
};
$('#copyfp').onclick = () => {
  const d = disp(cur, 'firstperson_righthand');
  forAll(r => { r.display ??= {}; r.display[ctx] = structuredClone(d); });
  refreshDisplay();
  buildSliders();
  save();
};

load();
