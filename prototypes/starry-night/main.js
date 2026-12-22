const $ = (id) => document.getElementById(id);
const MOTIONS = [['flow', 'Плавно текут'], ['repaint', 'Перерисовываются'], ['both', 'Текут и перерисовываются']];
const MOTION = { flow: [1, 0], repaint: [0, 1], both: [1, 0.4] }; // how much they flow, how much they are repainted
const OPTIONS = {
  motion: MOTIONS,
  paint: [['scan', 'Сдвиг скана'], ['strokes', 'Нарисованы заново'], ['mixed', 'Заново, краска скана']],
  relief: [['none', 'Без рельефа'], ['weak', 'Слабый'], ['strong', 'Заметный'], ['tilt', 'Заметный, свет от наклона']],
  view: [['phone', 'Телефон'], ['whole', 'Вся картина']],
  scroll: [['none', 'Нет'], ['usual', 'Как у других обоев'], ['whole', 'Вся картина']],
  react: [['none', 'Ничего'], ['swipe', 'Свайп как ветер'], ['touch', 'Касание']],
  fps: [['12', '12 к/с'], ['24', '24 к/с'], ['30', '30 к/с'], ['60', '60 к/с']],
};
const NOTES = {
  scan: 'Двигаются пиксели самого скана. Неподвижный кадр почти неотличим от картины.',
  strokes: 'Каждый мазок нарисован отдельно, цвет и направление взяты из картины.',
  mixed: 'Каждый мазок движется отдельно, но покрыт кусочком настоящей краски со скана.',
};
const DEFAULTS = { motion: 'flow', auto: false, paint: 'mixed', relief: 'tilt', sky: true, stars: true, trees: true, village: true, view: 'phone', scroll: 'usual', react: 'none', fps: '24', speed: 1, amount: 1, zoom: 1, arrows: false, cx: 0.423, cy: 0.602 };
const PAGES = 5, CYCLE = 5;
const clamp = (x, a = 0, b = 1) => Math.min(b, Math.max(a, x));

// ---------- the choices ----------
const state = { ...DEFAULTS };
for (const [k, v] of new URLSearchParams(location.hash.slice(1))) if (k in DEFAULTS) {
  if (typeof DEFAULTS[k] === 'boolean') state[k] = v === '1';
  else if (typeof DEFAULTS[k] === 'number') state[k] = Number.isFinite(+v) ? +v : DEFAULTS[k];
  else if (OPTIONS[k].some(([id]) => id === v)) state[k] = v;
}
let cycle = 0; // seconds the motion on the screen has been there
const link = () => new URLSearchParams(Object.entries(state).map(([k, v]) => [k, typeof v === 'boolean' ? +v : typeof v === 'number' ? +v.toFixed(3) : v])).toString();
function set(changes) {
  if ('motion' in changes) cycle = 0;
  Object.assign(state, changes); show(); history.replaceState(null, '', `#${link()}`);
}
for (const box of document.querySelectorAll('.seg')) for (const [id, name] of OPTIONS[box.dataset.key]) {
  const label = document.createElement('label'), input = Object.assign(document.createElement('input'), { type: 'radio', name: box.dataset.key, value: id });
  input.addEventListener('change', () => set({ [box.dataset.key]: id, ...(box.dataset.key === 'motion' ? { auto: false } : {}) })); label.append(input, name); box.append(label);
}
const relief = document.querySelector('select'); for (const [id, name] of OPTIONS.relief) relief.append(new Option(name, id));
relief.addEventListener('change', () => { set({ relief: relief.value }); if (relief.value === 'tilt') askForTilt(); });
for (const i of document.querySelectorAll('[data-bool]')) i.addEventListener('change', () => { if (i.dataset.bool === 'auto') cycle = 0; set({ [i.dataset.bool]: i.checked }); });
for (const i of document.querySelectorAll('[data-num]')) i.addEventListener('input', () => set({ [i.dataset.num]: +i.value }));
$('reset').addEventListener('click', () => { page = 2; set({ ...DEFAULTS }); });
$('copy').addEventListener('click', async () => {
  const name = (k) => OPTIONS[k].find(([id]) => id === state[k])[1], yes = (k, n) => (state[k] ? n : null);
  const text = [`Движение: ${name('motion')}`, `Мазки: ${name('paint')}`, `Рельеф: ${name('relief')}`, `Движется: ${[yes('sky', 'небо'), yes('stars', 'звёзды'), yes('trees', 'кипарис и деревья'), yes('village', 'деревня и холмы')].filter(Boolean).join(', ') || 'ничего'}`,
    `Скролл: ${name('scroll')}`, `Реакция: ${name('react')}`, `Скорость ${state.speed}, мазков ${Math.round(state.amount * 100)}%, ${name('fps')}`, `#${link()}`].join('\n');
  try { await navigator.clipboard.writeText(text); $('copy').textContent = 'Скопировано'; } catch { prompt('Скопируйте настройки', text.replaceAll('\n', '; ')); }
  setTimeout(() => { $('copy').textContent = 'Скопировать настройки'; }, 1600);
});
function show() {
  for (const box of document.querySelectorAll('.seg')) for (const i of box.querySelectorAll('input')) i.checked = i.value === state[box.dataset.key];
  relief.value = state.relief;
  for (const i of document.querySelectorAll('[data-bool]')) i.checked = state[i.dataset.bool];
  for (const i of document.querySelectorAll('[data-num]')) { i.value = state[i.dataset.num]; i.nextElementSibling.textContent = i.dataset.num === 'amount' ? `${Math.round(state.amount * 100)}%` : `${state[i.dataset.num].toFixed(2)}×`; }
  document.querySelector('[data-num=amount]').disabled = state.paint === 'scan';
  $('paintNote').textContent = NOTES[state.paint];
  const n = MOTIONS.findIndex(([id]) => id === state.motion);
  $('badgeNum').textContent = `${n + 1} из 3`; $('badgeMotion').textContent = MOTIONS[n][1]; $('badgePaint').textContent = OPTIONS.paint.find(([id]) => id === state.paint)[1];
  $('screen').classList.toggle('whole', state.view === 'whole');
  $('hint').textContent = state.react === 'touch' ? 'Ведите по картине, чтобы размазать краску. Столы листаются стрелками.' : state.view === 'whole' ? 'Показана вся картина: сдвиг столов здесь не виден.'
    : state.relief === 'tilt' ? 'Свет идёт за курсором. Потяните картину вбок, чтобы пролистать стол.' : 'Потяните картину вбок, чтобы пролистать стол.';
  $('dots').innerHTML = Array.from({ length: PAGES }, (_, i) => `<i class="${i === page ? 'on' : ''}"></i>`).join(''); $('dots').ariaLabel = `Рабочий стол ${page + 1} из ${PAGES}`;
}
addEventListener('keydown', (e) => { if (e.target.matches('input, select') || e.metaKey || e.ctrlKey) return; const i = +e.key; if (i >= 1 && i <= 3) set({ motion: MOTIONS[i - 1][0], auto: false }); });

// ---------- the launcher's pages, the finger, the tilt ----------
let page = 2, pageAt = 2, wind = 0, light = [-0.55, 0.6], drag = null;
$('prev').addEventListener('click', () => { page = Math.max(0, page - 1); show(); });
$('next').addEventListener('click', () => { page = Math.min(PAGES - 1, page + 1); show(); });
const canvas = $('view'), STIR = [64, 52], stirred = new Float32Array(STIR[0] * STIR[1] * 2);
const place = (e) => { const r = canvas.getBoundingClientRect(); return [(e.clientX - r.left) / r.width, (e.clientY - r.top) / r.height]; };
canvas.addEventListener('pointerdown', (e) => { canvas.setPointerCapture(e.pointerId); drag = { at: place(e), from: place(e), page: pageAt }; });
canvas.addEventListener('pointermove', (e) => {
  const q = place(e); if (state.relief === 'tilt' && e.pointerType === 'mouse') light = [(q[0] - 0.5) * 2.4, (0.5 - q[1]) * 2.4];
  if (!drag) return;
  if (state.react === 'touch') push(drag.at, q); else if (state.view === 'phone') pageAt = clamp(drag.page - (q[0] - drag.from[0]), -0.15, PAGES - 0.85);
  drag.at = q;
});
const drop = () => { if (drag && state.react !== 'touch' && state.view === 'phone') { const d = pageAt - drag.page; page = clamp(Math.round(drag.page) + (Math.abs(d) > 0.18 ? Math.sign(d) : 0), 0, PAGES - 1); show(); } drag = null; };
canvas.addEventListener('pointerup', drop); canvas.addEventListener('pointercancel', drop);
function push(a, b) { // A finger pushes the paint along and turns it a little on both sides.
  const v = view(), dx = (b[0] - a[0]) * v[2], dy = (b[1] - a[1]) * v[3], x = v[0] + b[0] * v[2], y = v[1] + b[1] * v[3], [w, h] = STIR, r = 0.055, speed = Math.hypot(dx, dy);
  for (let j = 0; j < h; j++) for (let i = 0; i < w; i++) {
    const px = (i + 0.5) / w * meta.aspect - x, py = (j + 0.5) / h - y, g = Math.exp(-(px * px + py * py) / (r * r)); if (g < 0.01) continue;
    const k = (j * w + i) * 2, turn = (dx * py - dy * px) / (speed + 1e-5) / r * speed * 0.9;
    stirred[k] += (dx * 0.85 + turn * py / r) * g; stirred[k + 1] += (dy * 0.85 - turn * px / r) * g;
    const n = Math.hypot(stirred[k], stirred[k + 1]); if (n > 0.075) { stirred[k] *= 0.075 / n; stirred[k + 1] *= 0.075 / n; }
  }
}
function askForTilt() { if (typeof DeviceOrientationEvent !== 'undefined' && DeviceOrientationEvent.requestPermission) DeviceOrientationEvent.requestPermission().catch(() => {}); }
addEventListener('deviceorientation', (e) => { if (state.relief === 'tilt' && e.beta != null && matchMedia('(pointer: coarse)').matches) light = [clamp(e.gamma / 30, -1.2, 1.2), clamp((45 - e.beta) / 30, -1.2, 1.2)]; });

// ---------- the part of the painting on the screen ----------
let meta = { aspect: 1.2464 };
function frame() { // The chosen crop: x, y, width, height.
  const A = meta.aspect; if (state.view === 'whole') return [0, 0, A, 1];
  const r = canvas.clientWidth / Math.max(1, canvas.clientHeight), h = Math.min(1, A / r) / state.zoom, w = h * r;
  return [clamp(state.cx * A - w / 2, 0, A - w), clamp(state.cy - h / 2, 0, 1 - h), w, h];
}
function view() {
  const f = frame(), t = pageAt / (PAGES - 1), room = meta.aspect - f[2]; if (state.view === 'whole' || state.scroll === 'none') return f;
  if (state.scroll === 'whole') return [clamp(t) * room, f[1], f[2], f[3]];
  const range = Math.min(room, f[2] * 0.5), first = clamp(f[0] - range / 2, 0, room - range); return [first + clamp(t) * range, f[1], f[2], f[3]]; // PageScroll's rule
}
const map = $('map'), mapPen = map.getContext('2d'), thumb = new Image(); thumb.src = 'data/thumb.jpg';
function drawMap() {
  const w = map.clientWidth * devicePixelRatio | 0, h = w / meta.aspect | 0; if (map.width !== w || map.height !== h) { map.width = w; map.height = h; }
  if (thumb.complete && thumb.naturalWidth) mapPen.drawImage(thumb, 0, 0, w, h);
  const v = view(), f = frame(), box = (q) => [q[0] * h, q[1] * h, q[2] * h, q[3] * h], [x, y, a, b] = box(v);
  mapPen.fillStyle = 'rgb(8 11 20 / .6)'; mapPen.beginPath(); mapPen.rect(0, 0, w, h); mapPen.rect(x, y, a, b); mapPen.fill('evenodd');
  mapPen.lineWidth = 2 * devicePixelRatio; mapPen.strokeStyle = '#f0c541'; mapPen.strokeRect(x + 1, y + 1, a - 2, b - 2);
  if (v[0] !== f[0]) { mapPen.setLineDash([6, 6]); mapPen.strokeStyle = 'rgb(255 255 255 / .6)'; mapPen.strokeRect(...box(f)); mapPen.setLineDash([]); }
}
// Which way the sky's strokes go, as arrows that move the same way.
const arrows = $('arrows'), arrowPen = arrows.getContext('2d'); let flowField = null;
function drawArrows() {
  arrows.hidden = !state.arrows; if (!state.arrows || !flowField) return;
  const r = devicePixelRatio, w = arrows.clientWidth * r | 0, h = arrows.clientHeight * r | 0; if (arrows.width !== w || arrows.height !== h) { arrows.width = w; arrows.height = h; }
  const v = view(), scale = h / v[3], gap = 0.034, [fw, fh] = meta.field; arrowPen.clearRect(0, 0, w, h); arrowPen.lineCap = arrowPen.lineJoin = 'round';
  for (let y = Math.floor(v[1] / gap) * gap; y < v[1] + v[3] + gap; y += gap) for (let x = Math.floor(v[0] / gap) * gap; x < v[0] + v[2] + gap; x += gap) {
    if (x < 0 || y < 0 || x >= meta.aspect || y >= 1) continue; const i = ((y * fh | 0) * fw + (x / meta.aspect * fw | 0)) * 4, m = ((y * meta.mask[1] | 0) * meta.mask[0] + (x / meta.aspect * meta.mask[0] | 0)) * 4;
    const [dw, dh, way] = flowField.drift, k = (Math.min(y * dh | 0, dh - 1) * dw + Math.min(x / meta.aspect * dw | 0, dw - 1)) * 4, own = state.paint === 'scan' && way[k + 3] <= 0; // the scan's own flow, but for the stars
    const dx = own ? way[k] : flowField.dir[i] / 127 - 1, dy = own ? way[k + 1] : flowField.dir[i + 1] / 127 - 1, n = Math.hypot(dx, dy); if (n < 0.25 || flowField.mask[m] > 100) continue;
    const a = dx / n, b = dy / n, along = (now.time * 0.35 + Math.abs(Math.sin(x * 127.1 + y * 311.7) * 43758.5)) % 1, l = 0.011 * scale, shift = (along - 0.5) * 0.016 * scale, X = (x - v[0]) * scale + a * shift, Y = (y - v[1]) * scale + b * shift;
    arrowPen.globalAlpha = Math.sin(along * Math.PI); arrowPen.beginPath(); arrowPen.moveTo(X - a * l, Y - b * l); arrowPen.lineTo(X + a * l, Y + b * l);
    arrowPen.moveTo(X + a * l - (a - b * 0.8) * l * 0.7, Y + b * l - (b + a * 0.8) * l * 0.7); arrowPen.lineTo(X + a * l, Y + b * l); arrowPen.lineTo(X + a * l - (a + b * 0.8) * l * 0.7, Y + b * l - (b - a * 0.8) * l * 0.7);
    arrowPen.lineWidth = 4.5 * r; arrowPen.strokeStyle = '#05070c'; arrowPen.stroke(); arrowPen.lineWidth = 2 * r; arrowPen.strokeStyle = '#ff7a3d'; arrowPen.stroke();
  }
}
const pick = (e) => { const r = map.getBoundingClientRect(); set({ cx: clamp((e.clientX - r.left) / r.width), cy: clamp((e.clientY - r.top) / r.height), view: 'phone' }); };
map.addEventListener('pointerdown', (e) => { map.setPointerCapture(e.pointerId); pick(e); }); map.addEventListener('pointermove', (e) => { if (e.buttons) pick(e); });
map.addEventListener('keydown', (e) => { const d = { ArrowLeft: [-0.02, 0], ArrowRight: [0.02, 0], ArrowUp: [0, -0.02], ArrowDown: [0, 0.02] }[e.key]; if (d) { e.preventDefault(); set({ cx: clamp(state.cx + d[0]), cy: clamp(state.cy + d[1]) }); } });

// ---------- GL ----------
const fail = (m) => { $('error').hidden = false; $('error').textContent = m; throw new Error(m); };
const gl = canvas.getContext('webgl2', { antialias: false, alpha: false, powerPreference: 'high-performance' }) ?? fail('В этом браузере нет WebGL 2.');
const text = async (u) => { const r = await fetch(u); if (!r.ok) fail(`Нет файла ${u}. Сначала запустите prepare.mjs.`); return r.text(); };
const bytes = async (u) => { const r = await fetch(u); if (!r.ok) fail(`Нет файла ${u}. Сначала запустите prepare.mjs.`); return r.arrayBuffer(); };
const picture = async (u) => createImageBitmap(new Blob([await bytes(u)], { type: 'image/jpeg' }), { colorSpaceConversion: 'none', premultiplyAlpha: 'none' });
function program(vert, frag, name) {
  const p = gl.createProgram();
  for (const [type, body] of [[gl.VERTEX_SHADER, vert], [gl.FRAGMENT_SHADER, frag]]) {
    const s = gl.createShader(type); gl.shaderSource(s, `#version 300 es\nprecision highp float; precision highp int; precision highp sampler2D;\n${common}\n${body}`); gl.compileShader(s);
    if (!gl.getShaderParameter(s, gl.COMPILE_STATUS)) fail(`${name}: ${gl.getShaderInfoLog(s)}`); gl.attachShader(p, s);
  }
  gl.linkProgram(p); if (!gl.getProgramParameter(p, gl.LINK_STATUS)) fail(`${name}: ${gl.getProgramInfoLog(p)}`);
  const at = new Map(); return { p, u: (n) => { if (!at.has(n)) at.set(n, gl.getUniformLocation(p, n)); return at.get(n); } };
}
function texture(unit, { inner, w, h, format, type, data, image, min = gl.LINEAR, mag = gl.LINEAR, wrap = gl.CLAMP_TO_EDGE, mips = false }) {
  const t = gl.createTexture(); gl.activeTexture(gl.TEXTURE0 + unit); gl.bindTexture(gl.TEXTURE_2D, t); gl.pixelStorei(gl.UNPACK_ALIGNMENT, 1);
  if (image) gl.texImage2D(gl.TEXTURE_2D, 0, inner, format, type, image); else gl.texImage2D(gl.TEXTURE_2D, 0, inner, w, h, 0, format, type, data);
  if (mips) gl.generateMipmap(gl.TEXTURE_2D);
  for (const [k, v] of [[gl.TEXTURE_MIN_FILTER, min], [gl.TEXTURE_MAG_FILTER, mag], [gl.TEXTURE_WRAP_S, wrap], [gl.TEXTURE_WRAP_T, wrap]]) gl.texParameteri(gl.TEXTURE_2D, k, v);
  return t;
}
show();
const [common, full, scanF, baseF, strokeV, strokeF, lightF, cellsF] = await Promise.all(['common', 'full.vert', 'scan.frag', 'base.frag', 'stroke.vert', 'stroke.frag', 'light.frag', 'cells.frag'].map((n) => text(`shaders/${n}.glsl`)));
const [metaText, field, mask, paths, strokes, drift, sky, ground] = await Promise.all([text('data/meta.json'), bytes('data/field.bin'), bytes('data/mask.bin'), bytes('data/paths.bin'), bytes('data/strokes.bin'), bytes('data/drift.bin'), picture('data/sky.jpg'), picture('data/ground.jpg')]);
meta = JSON.parse(metaText); flowField = { dir: new Uint8Array(field), mask: new Uint8Array(mask) }; $('screen').style.setProperty('--whole', meta.aspect);
const scan = program(full, scanF, 'scan'), base = program(full, baseF, 'base'), stroke = program(strokeV, strokeF, 'stroke'), lit = program(full, lightF, 'light'), cells = program(`#define CELLS\n${strokeV}`, cellsF, 'cells');

const UNIT = { uField: 0, uMask: 1, uStarMap: 2, uStir: 3, uSky: 4, uGround: 5, uPaths: 6, uBristles: 7, uPicture: 8, uHeight: 9, uCells: 10, uDrift: 11, uFrom: 12, uSide: 13 };
const aniso = gl.getExtension('EXT_texture_filter_anisotropic');
texture(0, { inner: gl.RGBA8, w: meta.field[0], h: meta.field[1], format: gl.RGBA, type: gl.UNSIGNED_BYTE, data: new Uint8Array(field) });
texture(1, { inner: gl.RGBA8, w: meta.mask[0], h: meta.mask[1], format: gl.RGBA, type: gl.UNSIGNED_BYTE, data: new Uint8Array(mask), min: gl.LINEAR_MIPMAP_LINEAR, mips: true });
{ // The stars: how much of a halo it is, which star, how much it glows; and the halo again for the scan, whose own flow goes round the moon as well: nearer to it.
  const w = 512, h = 411, d = new Uint8Array(w * h * 4), step = (a, b, x) => { const t = clamp((x - a) / (b - a)); return t * t * (3 - 2 * t); };
  for (let j = 0; j < h; j++) for (let i = 0; i < w; i++) {
    const x = (i + 0.5) / w * meta.aspect, y = (j + 0.5) / h, k = (j * w + i) * 4; let best = 9;
    meta.stars.forEach((s, n) => { const r = Math.hypot(x - s.x, y - s.y) / s.r; if (r < best) { best = r; d[k] = 255 * step(1.1, 0.9, r); d[k + 3] = s.still ? 255 * step(0.86, 0.72, r) : d[k]; d[k + 1] = 255 * n / meta.stars.length; d[k + 2] = 255 * step(1.25, 0.1, r); } });
  }
  texture(2, { inner: gl.RGBA8, w, h, format: gl.RGBA, type: gl.UNSIGNED_BYTE, data: d });
}
{ // The scan's own flow (`drift.mjs`): half as many places as the field has.
  const w = meta.field[0] >> 1, h = meta.field[1] >> 1, n = w * h, d = new Int16Array(drift), way = new Float32Array(n * 4), from = new Float32Array(n * 4);
  for (let i = 0; i < n; i++) { const v = (c) => d[i * 8 + c] / 32767; way.set([v(0) * 2, v(1) * 2, v(2), v(3) * 2], i * 4); from.set([v(4) / 2, v(5) / 2, v(6) / 2, v(7) / 2], i * 4); }
  flowField.drift = [w, h, way]; texture(11, { inner: gl.RGBA16F, w, h, format: gl.RGBA, type: gl.FLOAT, data: way }); texture(12, { inner: gl.RGBA16F, w, h, format: gl.RGBA, type: gl.FLOAT, data: from });
  texture(13, { inner: gl.R16F, w, h, format: gl.RED, type: gl.FLOAT, data: Float32Array.from(d.subarray(n * 8), (v) => v / 32767) });
}
texture(3, { inner: gl.RG16F, w: STIR[0], h: STIR[1], format: gl.RG, type: gl.FLOAT, data: stirred });
for (const [unit, image] of [[4, sky], [5, ground]]) { texture(unit, { inner: gl.RGBA8, format: gl.RGBA, type: gl.UNSIGNED_BYTE, image, min: gl.LINEAR_MIPMAP_LINEAR, wrap: gl.MIRRORED_REPEAT, mips: true }); if (aniso) gl.texParameterf(gl.TEXTURE_2D, aniso.TEXTURE_MAX_ANISOTROPY_EXT, 4); image.close(); }
texture(6, { inner: gl.RG16UI, w: 2048, h: meta.pathRows, format: gl.RG_INTEGER, type: gl.UNSIGNED_SHORT, data: new Uint16Array(paths), min: gl.NEAREST, mag: gl.NEAREST });
{ // Bristles: streaks along the stroke that change slowly on their way.
  const w = 128, h = 256, d = new Uint8Array(w * h); let s = 5; const rnd = () => (s = (s * 1664525 + 1013904223) >>> 0) / 4294967296;
  const wave = (n) => { const a = Array.from({ length: n * 8 }, rnd); return (x, y) => { const q = (i, j) => a[((i % 8 + 8) % 8) * n + ((j % n) + n) % n], i = Math.floor(x), j = Math.floor(y), e = (t) => t * t * (3 - 2 * t), u = e(x - i), v = e(y - j); return (q(i, j) * (1 - u) + q(i + 1, j) * u) * (1 - v) + (q(i, j + 1) * (1 - u) + q(i + 1, j + 1) * u) * v; }; };
  const [a, b, c] = [wave(24), wave(64), wave(128)];
  for (let j = 0; j < h; j++) for (let i = 0; i < w; i++) d[j * w + i] = 255 * clamp((a(i / w * 8, j / h * 24) * 0.4 + b(i / w * 8, j / h * 64) * 0.38 + c(i / w * 8, j / h * 128) * 0.22 - 0.5) * 1.7 + 0.5);
  texture(7, { inner: gl.R8, w, h, format: gl.RED, type: gl.UNSIGNED_BYTE, data: d, min: gl.LINEAR_MIPMAP_LINEAR, wrap: gl.REPEAT, mips: true });
}
const none = gl.createVertexArray(), vao = gl.createVertexArray(), buffer = gl.createBuffer();
gl.bindVertexArray(vao); gl.bindBuffer(gl.ARRAY_BUFFER, buffer); gl.bufferData(gl.ARRAY_BUFFER, strokes, gl.STATIC_DRAW);
for (let i = 0; i < 3; i++) { gl.enableVertexAttribArray(i); gl.vertexAttribDivisor(i, 1); }
const target = { fbo: gl.createFramebuffer(), w: 0, h: 0 };
function resize() {
  const r = Math.min(devicePixelRatio, 2.75), w = Math.max(2, Math.round(canvas.clientWidth * r)), h = Math.max(2, Math.round(canvas.clientHeight * r)); if (target.w === w && target.h === h) return;
  canvas.width = target.w = w; canvas.height = target.h = h; gl.deleteTexture(target.color); gl.deleteTexture(target.height);
  target.color = texture(8, { inner: gl.RGBA8, w, h, format: gl.RGBA, type: gl.UNSIGNED_BYTE, data: null }); target.height = texture(9, { inner: gl.R8, w, h, format: gl.RED, type: gl.UNSIGNED_BYTE, data: null });
  gl.bindFramebuffer(gl.FRAMEBUFFER, target.fbo); gl.framebufferTexture2D(gl.FRAMEBUFFER, gl.COLOR_ATTACHMENT0, gl.TEXTURE_2D, target.color, 0); gl.framebufferTexture2D(gl.FRAMEBUFFER, gl.COLOR_ATTACHMENT1, gl.TEXTURE_2D, target.height, 0);
  gl.drawBuffers([gl.COLOR_ATTACHMENT0, gl.COLOR_ATTACHMENT1]);
}

// ---------- frames ----------
const now = { flow: 1, boil: 0, on: [1, 1, 1, 1], relief: 1, time: 0, flowTime: 0, clock: [0, 0, 0, 0], starTime: 0, light: [...light] };
const query = gl.getExtension('EXT_disjoint_timer_query_webgl2'); let asked = null, gpu = 0;
let last = performance.now(), due = 0, drawn = 0, since = last, fps = 0, before = pageAt;
function use(pr, v) {
  gl.useProgram(pr.p); for (const [n, i] of Object.entries(UNIT)) if (pr.u(n)) gl.uniform1i(pr.u(n), i);
  const s = meta.sway; gl.uniform1f(pr.u('uAspect'), meta.aspect); gl.uniform4fv(pr.u('uView'), v); gl.uniform4fv(pr.u('uOn'), now.on); gl.uniform1f(pr.u('uFlowTime'), now.flowTime % 5040); gl.uniform1f(pr.u('uTime'), now.time % 3600); gl.uniform4fv(pr.u('uClock'), now.clock);
  gl.uniform1f(pr.u('uTick'), Math.floor(now.time * 9) % 4096); gl.uniform1f(pr.u('uFlow'), now.flow); gl.uniform1f(pr.u('uBoil'), now.boil); gl.uniform1f(pr.u('uWind'), wind); gl.uniform4f(pr.u('uSway'), s.x, s.half, s.top, s.base);
}
function drawStrokes(pr, isGround, amount) {
  for (const r of meta.ranges) if ((r.name === 'ground') === isGround) {
    for (let i = 0; i < 3; i++) gl.vertexAttribPointer(i, 4, gl.UNSIGNED_BYTE, true, meta.stroke, r.start * meta.stroke + i * 4);
    gl.uniform1i(pr.u('uFirst'), r.start); gl.drawArraysInstanced(gl.TRIANGLE_STRIP, 0, 16, Math.round(r.count * amount));
  }
}
{ // Which stroke of the painting a place belongs to, for the scan's paint: drawn once, the sky's into red and alpha, the ground's into green and blue.
  const [w, h] = meta.mask, fbo = gl.createFramebuffer(), t = texture(10, { inner: gl.RGBA8, w, h, format: gl.RGBA, type: gl.UNSIGNED_BYTE, data: null });
  gl.activeTexture(gl.TEXTURE10); gl.bindTexture(gl.TEXTURE_2D, null); gl.bindFramebuffer(gl.FRAMEBUFFER, fbo); gl.framebufferTexture2D(gl.FRAMEBUFFER, gl.COLOR_ATTACHMENT0, gl.TEXTURE_2D, t, 0);
  gl.viewport(0, 0, w, h); gl.disable(gl.BLEND); gl.clearColor(0.5, 0.5, 0, 0); gl.clear(gl.COLOR_BUFFER_BIT); gl.bindVertexArray(vao); gl.bindBuffer(gl.ARRAY_BUFFER, buffer);
  // Upside down, as the pictures are: a place's row in a texture goes down with the painting.
  use(cells, [0, 1, meta.aspect, -1]); for (const isGround of [false, true]) { gl.colorMask(!isGround, isGround, isGround, !isGround); drawStrokes(cells, isGround, 1); }
  gl.colorMask(true, true, true, true); gl.bindTexture(gl.TEXTURE_2D, t);
  gl.bindFramebuffer(gl.FRAMEBUFFER, null); gl.deleteFramebuffer(fbo);
}
function step(dt) {
  const near = (a, b, rate) => a + (b - a) * (1 - Math.exp(-dt * rate));
  if (state.auto) { cycle += dt; if (cycle >= CYCLE) set({ motion: MOTIONS[(MOTIONS.findIndex(([id]) => id === state.motion) + 1) % 3][0] }); }
  $('badgeBar').style.transform = `scaleX(${state.auto ? cycle / CYCLE : 0})`;
  if (!drag || state.react === 'touch') pageAt = Math.abs(page - pageAt) < 0.001 ? page : near(pageAt, page, 11);
  const speed = Math.abs(pageAt - before) / Math.max(dt, 1e-3); before = pageAt;
  wind = state.react === 'swipe' ? Math.max(wind * Math.exp(-dt / 1.1), Math.min(1, speed / 5)) : near(wind, 0, 6);
  const m = MOTION[state.motion]; now.flow = near(now.flow, m[0], 9); now.boil = near(now.boil, m[1], 9);
  now.on = ['sky', 'stars', 'trees', 'village'].map((k, i) => near(now.on[i], +state[k], 5)); now.relief = near(now.relief, { none: 0, weak: 0.3, strong: 1, tilt: 1 }[state.relief], 8);
  const to = state.relief === 'tilt' ? light : [-0.55, 0.6]; now.light = now.light.map((x, i) => near(x, to[i], 8));
  now.time += dt * state.speed; now.starTime += dt * state.speed; const went = dt * state.speed * (1 + wind * 6); now.flowTime += went;
  now.clock = now.clock.map((c, i) => (c + went * now.on[i] * now.flow + 5040) % 5040); // What is switched off stays where it has come to.
  const keep = Math.exp(-dt * 0.9); for (let i = 0; i < stirred.length; i++) stirred[i] *= keep;
}
function draw() {
  resize(); const v = view(), timed = query && !asked; if (timed) { asked = gl.createQuery(); gl.beginQuery(query.TIME_ELAPSED_EXT, asked); }
  gl.activeTexture(gl.TEXTURE3); gl.texSubImage2D(gl.TEXTURE_2D, 0, 0, 0, ...STIR, gl.RG, gl.FLOAT, stirred);
  gl.activeTexture(gl.TEXTURE8); gl.bindTexture(gl.TEXTURE_2D, null); gl.activeTexture(gl.TEXTURE9); gl.bindTexture(gl.TEXTURE_2D, null);
  gl.bindFramebuffer(gl.FRAMEBUFFER, target.fbo); gl.viewport(0, 0, target.w, target.h); gl.disable(gl.BLEND);
  if (state.paint === 'scan') { gl.bindVertexArray(none); use(scan, v); gl.drawArrays(gl.TRIANGLES, 0, 3); }
  else for (const isGround of [false, true]) {
    gl.enable(gl.BLEND); gl.blendFunc(gl.SRC_ALPHA, gl.ONE_MINUS_SRC_ALPHA);
    gl.bindVertexArray(none); use(base, v); gl.uniform1i(base.u('uIsGround'), +isGround); gl.drawArrays(gl.TRIANGLES, 0, 3);
    gl.bindVertexArray(vao); gl.bindBuffer(gl.ARRAY_BUFFER, buffer); use(stroke, v); gl.uniform1i(stroke.u('uIsGround'), +isGround); gl.uniform1i(stroke.u('uFromScan'), +(state.paint === 'mixed'));
    drawStrokes(stroke, isGround, state.amount);
  }
  gl.disable(gl.BLEND); gl.bindFramebuffer(gl.FRAMEBUFFER, null);
  gl.activeTexture(gl.TEXTURE8); gl.bindTexture(gl.TEXTURE_2D, target.color); gl.activeTexture(gl.TEXTURE9); gl.bindTexture(gl.TEXTURE_2D, target.height);
  gl.bindVertexArray(none); use(lit, v); gl.uniform2f(lit.u('uPixel'), 1 / target.w, 1 / target.h); gl.uniform1f(lit.u('uRelief'), now.relief < 0.005 ? 0 : now.relief); gl.uniform2fv(lit.u('uLight'), now.light);
  gl.uniform1f(lit.u('uSharp'), Math.max(1, target.h / v[3] / 1800)); gl.uniform1f(lit.u('uStarTime'), now.starTime % 3600); const moon = meta.stars.at(-1); gl.uniform3f(lit.u('uMoon'), moon.x, moon.y, moon.r); gl.drawArrays(gl.TRIANGLES, 0, 3);
  if (timed) gl.endQuery(query.TIME_ELAPSED_EXT);
  if (asked && gl.getQueryParameter(asked, gl.QUERY_RESULT_AVAILABLE)) { if (!gl.getParameter(query.GPU_DISJOINT_EXT)) gpu = gl.getQueryParameter(asked, gl.QUERY_RESULT) / 1e6; gl.deleteQuery(asked); asked = null; }
}
function loop(t) {
  requestAnimationFrame(loop); const gap = 1000 / +state.fps; if (t < due - 2) return; due = Math.max(due + gap, t);
  step(Math.min(0.1, (t - last) / 1000)); last = t; draw(); drawMap(); drawArrows(); drawn++;
  if (t - since > 700) { fps = drawn * 1000 / (t - since); drawn = 0; since = t; $('stats').textContent = `${fps.toFixed(0)} к/с, ${gpu ? `кадр ${gpu.toFixed(1)} мс на видеоядре, ` : ''}${target.w} × ${target.h}`; }
}
requestAnimationFrame(loop);
window.proto = { state, set, now, draw, step, drawArrows, gl, target, get gpu() { return gpu; }, set page(p) { page = p; show(); }, ready: true }; // for checks
