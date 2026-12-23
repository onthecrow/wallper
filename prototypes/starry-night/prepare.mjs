// Makes the prototype's data out of the scan: node prepare.mjs <scan.jpg> [folder for debug pictures]
// Needs ffmpeg and macOS's sips. Units: x is 0..ASPECT, y is 0..1 (the picture's height), y goes down.
import { execFile, execFileSync } from 'node:child_process';
import { promisify } from 'node:util';
import { existsSync, readFileSync, mkdirSync, writeFileSync, mkdtempSync, rmSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { dirname, join } from 'node:path';
import { fileURLToPath } from 'node:url';
import { cells } from './cells.mjs';
import { cypress } from './cypress.mjs';
import { borders, drift, NAMES, partOf } from './drift.mjs';
import { ASIDE, CYPRESS as TREE, LAND, LAND_ASIDE, layers, VILLAGE } from './layers.mjs';
import { BORDERS, DRAWING, ORDER, SMOOTH, STREAMS } from './streams.mjs';
import { village } from './village.mjs';

const [scan, debugDir] = process.argv.slice(2);
const out = join(dirname(fileURLToPath(import.meta.url)), 'data');
mkdirSync(out, { recursive: true });
const tmp = mkdtempSync(join(tmpdir(), 'starry-'));
const big = 1 << 30, QUICK = !!process.env.QUICK; // QUICK=1, while only the strokes change: the scan and the filled-in pictures come from the last quick run; end with a run without it
const t0 = Date.now();
const log = (m) => console.log(`${((Date.now() - t0) / 1000).toFixed(1)}s ${m}`);

// ---------- the picture, without the bare canvas round it ----------
const SCAN = { w: 4400, h: 3484 };
const CROP = { x: 50, y: 8, w: 4300, h: 3450 };
const W = 4096, H = 3286, ASPECT = CROP.w / CROP.h;
if (!(QUICK && existsSync(join(tmpdir(), 'starry-decoded-1024.rgb')))) execFileSync('sips', ['-Z', String(SCAN.w), '-s', 'format', 'bmp', scan, '--out', join(tmp, 'mid.bmp')], { stdio: 'ignore' });
const run = promisify(execFile), decode = async (w, h) => new Uint8Array((await run('ffmpeg', ['-v', 'error', '-i', join(tmp, 'mid.bmp'), '-vf',
  `crop=${CROP.w}:${CROP.h}:${CROP.x}:${CROP.y},scale=${w}:${h}:flags=lanczos`, '-f', 'rawvideo', '-pix_fmt', 'rgb24', '-'], { maxBuffer: big, encoding: 'buffer' })).stdout);
const encoding = []; // Pictures are encoded beside the rest of the work.
const encode = (rgb, w, h, file, args = ['-q:v', '3', '-pix_fmt', 'yuvj444p']) => {
  const raw = join(tmp, `${encoding.length}.rgb`); writeFileSync(raw, rgb);
  encoding.push(run('ffmpeg', ['-v', 'error', '-y', '-f', 'rawvideo', '-pix_fmt', 'rgb24', '-s', `${w}x${h}`, '-i', raw, ...args, file]));
};
const MW = 2048, MH = 1643, FW = 1024, FH = 822;
const kept = QUICK && [[W, H], [MW, MH], [FW, FH]].map(([w]) => join(tmpdir(), `starry-decoded-${w}.rgb`));
const [full, mid, low] = kept && kept.every(existsSync) ? kept.map((f) => new Uint8Array(readFileSync(f))) : await Promise.all([decode(W, H), decode(MW, MH), decode(FW, FH)]);
if (kept && !kept.every(existsSync)) [full, mid, low].forEach((p, i) => writeFileSync(kept[i], p));
log('decoded');

// ---------- small tools ----------
const clamp = (x, a = 0, b = 1) => Math.min(b, Math.max(a, x));
const smooth = (a, b, x) => { const t = clamp((x - a) / (b - a)); return t * t * (3 - 2 * t); };
function box(src, w, h, r) {
  const a = new Float32Array(src.length), b = new Float32Array(src.length), n = 1 / (2 * r + 1);
  for (let y = 0; y < h; y++) {
    let s = 0; const o = y * w;
    for (let i = -r; i <= r; i++) s += src[o + clamp(i, 0, w - 1)];
    for (let x = 0; x < w; x++) { a[o + x] = s * n; s += src[o + Math.min(w - 1, x + r + 1)] - src[o + Math.max(0, x - r)]; }
  }
  for (let x = 0; x < w; x++) {
    let s = 0;
    for (let i = -r; i <= r; i++) s += a[clamp(i, 0, h - 1) * w + x];
    for (let y = 0; y < h; y++) { b[y * w + x] = s * n; s += a[Math.min(h - 1, y + r + 1) * w + x] - a[Math.max(0, y - r) * w + x]; }
  }
  return b;
}
const blur = (src, w, h, sigma) => { const r = Math.max(1, Math.round(sigma * 0.95)); return box(box(box(src, w, h, r), w, h, r), w, h, r); };
const bilinear = (f, w, h, u, v) => {
  const x = clamp(u * w - 0.5, 0, w - 1.001), y = clamp(v * h - 0.5, 0, h - 1.001), i = x | 0, j = y | 0, a = x - i, b = y - j, o = j * w + i;
  return (f[o] * (1 - a) + f[o + 1] * a) * (1 - b) + (f[o + w] * (1 - a) + f[o + w + 1] * a) * b;
};
let seed = 7; const rnd = () => { seed = (seed * 1664525 + 1013904223) >>> 0; return seed / 4294967296; };
// Points were read off three pictures of the scan; all go to 0..1 of the crop.
const from = { drawing: ([x, y]) => [(x - DRAWING.x) / DRAWING.w * SCAN.w, (y - DRAWING.y) / DRAWING.h * SCAN.h], scan: (p) => p, view: ([x, y]) => [x * SCAN.w / 2158, y * SCAN.h / 1708], cyp: ([x, y]) => [400 + x * 2.1, 120 + y * 2.1], land: ([x, y]) => [1500 + x * 1.8125, 1700 + y * 1.8125] };
const uv = (kind, pts) => pts.map((p) => { const [x, y] = from[kind](p); return [(x - CROP.x) / CROP.w, (y - CROP.y) / CROP.h]; });
function polygon(pts, w, h) {
  const m = new Float32Array(w * h);
  for (let y = 0; y < h; y++) {
    const v = (y + 0.5) / h, xs = [];
    for (let i = 0; i < pts.length; i++) {
      const [ax, ay] = pts[i], [bx, by] = pts[(i + 1) % pts.length];
      if ((ay > v) !== (by > v)) xs.push(ax + (v - ay) / (by - ay) * (bx - ax));
    }
    xs.sort((a, b) => a - b);
    for (let i = 0; i + 1 < xs.length; i += 2) for (let x = Math.max(0, Math.round(xs[i] * w)); x < Math.min(w, Math.round(xs[i + 1] * w)); x++) m[y * w + x] = 1;
  }
  return m;
}

// ---------- what is where ----------
const landPts = [...uv('scan', [[-200, 2510], [20, 2518], [122, 2528], [245, 2549], [408, 2545], [526, 2535], [662, 2545], [1607, 2535]]),
  ...uv('land', [[85, 455], [130, 420], [180, 392], [230, 380], [290, 385], [330, 405], [350, 425], [400, 415], [470, 385], [540, 350], [600, 318], [660, 285], [720, 268], [780, 262], [850, 265],
    [890, 280], [910, 270], [1000, 258], [1080, 245], [1150, 232], [1230, 210], [1290, 185], [1290, 150], [1320, 130], [1400, 118], [1410, 105], [1385, 85], [1395, 62], [1450, 50], [1500, 32],
    [1560, 28], [1700, 40]]), [1.2, 1.2], [-0.2, 1.2]];
const steeplePts = uv('land', [[540, 282], [548, 282], [560, 430], [578, 578], [592, 575], [606, 640], [530, 640], [528, 585], [538, 560], [537, 430]]);
const treePts = [
  uv('land', [[285, 480], [330, 470], [480, 505], [530, 540], [600, 510], [700, 520], [880, 500], [870, 450], [1050, 415], [1200, 425], [1370, 435], [1600, 520], [1600, 690], [1320, 700], [1310, 745],
    [1230, 740], [1220, 690], [1080, 690], [1070, 610], [960, 610], [880, 590], [800, 600], [790, 690], [700, 690], [690, 610], [600, 590], [400, 575], [300, 545]]),
  uv('land', [[215, 720], [300, 730], [440, 730], [490, 760], [420, 800], [400, 840], [310, 840], [250, 780]]),
  uv('land', [[890, 790], [990, 755], [1080, 790], [1180, 830], [1190, 940], [1060, 940], [1020, 830], [930, 870]]),
  uv('land', [[1360, 790], [1450, 760], [1610, 790], [1610, 950], [1340, 950]]),
  uv('view', [[0, 1560], [90, 1510], [200, 1520], [270, 1540], [390, 1660], [390, 1720], [-20, 1720], [-20, 1560]]),
];
// Everything the village has that isn't a bush: stands still.
const housePts = [uv('land', [[150, 620], [370, 610], [450, 585], [530, 620], [620, 620], [700, 620], [830, 640], [960, 610], [1070, 620], [1080, 700], [1220, 700], [1320, 740], [1600, 730], [1600, 780],
  [1350, 800], [1340, 960], [280, 960], [300, 850], [400, 850], [440, 790], [500, 760], [360, 730], [200, 720]]), steeplePts];

const halved = (f) => { const m = new Float32Array(MW * MH); for (let y = 0; y < MH; y++) for (let x = 0; x < MW; x++) { const i = (y * W + x) * 2; m[y * MW + x] = (f[i] + f[i + 1] + f[i + W] + f[i + W + 1]) / 4; } return m; };
const cypressFull = cypress(full, W, H, polygon, blur), cyp = halved(cypressFull), villageFull = village(full, W, H, polygon, blur), vil = halved(villageFull); // the village only for the scan's own look: the strokes have `houses`
const soft = (pts, s = 1) => blur(polygon(pts, MW, MH), MW, MH, s);
const landM = soft(landPts), steeple = soft(steeplePts);
const trees = new Float32Array(MW * MH), houses = new Float32Array(MW * MH);
for (const p of treePts) { const m = soft(p, 5); for (let i = 0; i < m.length; i++) trees[i] = Math.max(trees[i], m[i]); }
for (const p of housePts) { const m = soft(p, 3); for (let i = 0; i < m.length; i++) houses[i] = Math.max(houses[i], m[i]); }
const front = new Float32Array(MW * MH), land0 = new Float32Array(MW * MH), landTrees = new Float32Array(MW * MH); // the last two without the cypress, as if it weren't there
for (let i = 0; i < front.length; i++) {
  land0[i] = Math.max(landM[i], steeple[i]); front[i] = Math.max(cyp[i], land0[i]);
  landTrees[i] = trees[i] * landM[i];
  trees[i] = Math.max(cyp[i], trees[i] * landM[i]);
  houses[i] = Math.max(houses[i] * landM[i], steeple[i]) * (1 - trees[i]);
}
const windows = new Float32Array(MW * MH);
for (let i = 0; i < windows.length; i++) {
  const y = i / MW | 0, r = mid[i * 3], g = mid[i * 3 + 1], b = mid[i * 3 + 2];
  if (y > MH * 0.805 && i % MW > MW * 0.44) windows[i] = clamp((r + g - 2.2 * b - 110) / 60) * clamp((r - 130) / 40) * (1 - trees[i] * 0.7);
}
const lit = blur(windows, MW, MH, 1.5);

// The stars and the moon: centre, the halo's radius, how much of the middle doesn't turn. All of them turn clockwise.
const stars = [[232, 78, 104], [497, 60, 54], [745, 72, 88], [886, 112, 58], [512, 298, 80], [1318, 148, 112], [1523, 398, 102], [704, 558, 64], [98, 772, 48], [286, 822, 64], [768, 905, 150], [1952, 295, 250, 128]]
  .map(([x, y, r, still = 0]) => { const [[u, v]] = uv('view', [[x, y]]); return { x: u * ASPECT, y: v, r: r * SCAN.h / 1708 / CROP.h, still: still * SCAN.h / 1708 / CROP.h }; });
const moon = stars[11]; moon.hole = 0.03; // Its halo goes on under the disc and the crescent.
{ const [[u, v]] = uv('drawing', [[1744, 262]]); stars.push({ x: u * ASPECT, y: v, r: 0.047, still: 0, inMoon: true }); } // the pale disc the crescent holds
const outside = stars.filter((q) => !q.inMoon);
log('masks');

// ---------- which way the strokes go ----------
const down = (m) => { const f = new Float32Array(FW * FH); for (let y = 0; y < FH; y++) for (let x = 0; x < FW; x++) f[y * FW + x] = bilinear(m, MW, MH, (x + 0.5) / FW, (y + 0.5) / FH); return f; };
const F = (m, u, v) => bilinear(m, FW, FH, u, v), M = (m, u, v) => bilinear(m, MW, MH, u, v);
const frontF = down(front), treesF = down(trees), cypF = down(cyp), housesF = down(houses);
const N = FW * FH, jxx = new Float32Array(N), jxy = new Float32Array(N), jyy = new Float32Array(N);
for (let c = 0; c < 3; c++) {
  const ch = new Float32Array(N); for (let i = 0; i < N; i++) ch[i] = low[i * 3 + c] / 255;
  const s = blur(ch, FW, FH, 1);
  for (let y = 1; y < FH - 1; y++) for (let x = 1; x < FW - 1; x++) {
    const i = y * FW + x, gx = s[i + 1] - s[i - 1], gy = s[i + FW] - s[i - FW];
    jxx[i] += gx * gx; jxy[i] += gx * gy; jyy[i] += gy * gy;
  }
}
for (let i = 0; i < N; i++) { const n = 1 / (jxx[i] + jyy[i] + 0.002); jxx[i] *= n; jxy[i] *= n; jyy[i] *= n; }

const crescent = new Float32Array(N); // the moon's orange paint
for (let y = 0; y < FH; y++) for (let x = 0; x < FW; x++) { const i = y * FW + x; if (Math.hypot((x + 0.5) / FW * ASPECT - moon.x, (y + 0.5) / FH - moon.y) < moon.still * 1.05) crescent[i] = smooth(95, 135, low[i * 3] - low[i * 3 + 2]); }
{ const c = blur(crescent, FW, FH, 1.2); for (let i = 0; i < N; i++) crescent[i] = c[i]; }

// The borders between the streams: a smooth curve through each one's points, moved a little to lie along the painting's own strokes.
const curves = {};
{
  const DENSE = 0.005, SHIFT = 0.0015, MOST = 7, [xx, xy, yy] = [jxx, jxy, jyy].map((f) => blur(f, FW, FH, 4));
  const across = ([x, y], tx, ty) => { const [a, b, c] = [xx, xy, yy].map((f) => bilinear(f, FW, FH, clamp(x / ASPECT), clamp(y))); return x < 0 || x > ASPECT || y < 0 || y > 1 || bilinear(frontF, FW, FH, clamp(x / ASPECT), clamp(y)) > 0.02 ? 0 : (a * tx * tx + 2 * b * tx * ty + c * ty * ty) / (a + b * 0 + c + 1e-5); }; // how much of the paint's edges a way crosses
  for (const chain of SMOOTH) {
    const parts = chain.map((k) => { const p = uv('drawing', BORDERS[k.replace('-', '')]).map(([u, v]) => [u * ASPECT, v]); return k[0] === '-' ? p.reverse() : p; });
    const all = parts.flatMap((p, i) => (i ? p.slice(1) : p)), end = (a, b) => [2 * a[0] - b[0], 2 * a[1] - b[1]], pts = [end(all[0], all[1]), ...all, end(all.at(-1), all.at(-2))]; let at = 0;
    chain.forEach((k, i) => {
      let line = []; for (let g = at; g < at + parts[i].length - 1; g++) { // centripetal Catmull-Rom: no loops, no overshoot
        const [a, b, c, d] = pts.slice(g, g + 4), t = [0]; for (const [p, q] of [[a, b], [b, c], [c, d]]) t.push(t.at(-1) + Math.sqrt(Math.hypot(q[0] - p[0], q[1] - p[1])) + 1e-6);
        const mix = (p, q, u, v, x) => [0, 1].map((n) => (p[n] * (v - x) + q[n] * (x - u)) / (v - u)), n = Math.max(2, Math.round(Math.hypot(c[0] - b[0], c[1] - b[1]) / DENSE));
        for (let m = 0; m < n; m++) { const x = t[1] + (t[2] - t[1]) * m / n, e = mix(a, b, t[0], t[1], x), f = mix(b, c, t[1], t[2], x), h = mix(c, d, t[2], t[3], x); line.push(mix(mix(e, f, t[0], t[2], x), mix(f, h, t[1], t[3], x), t[1], t[2], x)); }
      }
      at += parts[i].length - 1; line.push(pts[at + 1]);
      // The cheapest way along it, each point a little to a side or where it was; its ends stay.
      const n = line.length, side = line.map((p, m) => { const a = line[Math.max(0, m - 2)], b = line[Math.min(n - 1, m + 2)], l = Math.hypot(b[0] - a[0], b[1] - a[1]); return [-(b[1] - a[1]) / l, (b[0] - a[0]) / l]; }), W2 = 2 * MOST + 1, cost = [], from = [];
      const place = (m, o) => [line[m][0] + side[m][0] * (o - MOST) * SHIFT, line[m][1] + side[m][1] * (o - MOST) * SHIFT];
      for (let m = 0; m < n; m++) { cost.push(new Float32Array(W2).fill(1e9)); from.push(new Int8Array(W2)); for (let o = 0; o < W2; o++) {
        if ((m === 0 || m === n - 1) && o !== MOST) continue; if (!m) { cost[0][o] = 0; continue; }
        for (let e = Math.max(0, o - 1); e <= Math.min(W2 - 1, o + 1); e++) { const p = place(m - 1, e), q = place(m, o), l = Math.hypot(q[0] - p[0], q[1] - p[1]) + 1e-6, c = cost[m - 1][e] + across([(p[0] + q[0]) / 2, (p[1] + q[1]) / 2], (q[0] - p[0]) / l, (q[1] - p[1]) / l) + 0.12 * ((o - MOST) / MOST) ** 2 + 0.04 * (o - e) ** 2; if (c < cost[m][o]) { cost[m][o] = c; from[m][o] = e; } }
      } }
      let o = MOST; const off = new Float32Array(n); for (let m = n - 1; m >= 0; m--) { off[m] = (o - MOST) * SHIFT; o = from[m][o]; }
      for (let t = 0; t < 12; t++) for (let m = 1; m < n - 1; m++) off[m] = (off[m - 1] + 2 * off[m] + off[m + 1]) / 4;
      line = line.map((p, m) => [p[0] + side[m][0] * off[m], p[1] + side[m][1] * off[m]]); curves[k.replace('-', '')] = k[0] === '-' ? line.reverse() : line;
    });
  }
}
const curve = (k) => (k[0] === '-' ? [...curves[k.slice(1)]].reverse() : curves[k]);

// Which stream each point of the sky belongs to.
const label = new Uint8Array(N);
STREAMS.forEach((s, n) => {
  if (!s.area) return; const m = polygon(s.area.flatMap((k) => (typeof k === 'string' ? curve(k).map(([x, y]) => [x / ASPECT, y]) : uv('drawing', [k]))), FW, FH); for (let i = 0; i < N; i++) if (m[i]) label[i] = n;
});
// The silhouettes' dark outlines stay out of the sky: a few pixels more than the mask are painted over. The cypress has its own in its mask.
const wide = blur(land0, MW, MH, 4); blur(cyp, MW, MH, 2).forEach((v, i) => { wide[i] = Math.max(wide[i], v); });
const wideF = down(wide);
// The even flow the scan itself is moved by. Which way everything goes, and which streams are one, the strokes have from it too.
const drifting = drift({ FW, FH, ASPECT, label, curves, stars, jxx, jxy, jyy, blur, hidden: wideF, log });
writeFileSync(join(out, 'drift.bin'), drifting.data);
if (process.env.DRIFT) { log('only drift.bin'); rmSync(tmp, { recursive: true }); process.exit(); } // while only that changes
for (let i = 0; i < N; i++) label[i] = partOf(label[i], (i % FW + 0.5) / FW * ASPECT, ((i / FW | 0) + 0.5) / FH);
const guide = new Float32Array(N * 2), told = new Float32Array(N * 2); // the even flow, and what its stream was told, each from its own side of a border only
{
  const { W: w, H: h, own, vx, vy, gx, gy } = drifting;
  for (let y = 0; y < FH; y++) for (let x = 0; x < FW; x++) {
    const i = y * FW + x, u = clamp((x + 0.5) / FW * w - 0.5, 0, w - 1), v = clamp((y + 0.5) / FH * h - 0.5, 0, h - 1), g = [0, 0, 0, 0]; let near = 1e9, k = 0;
    for (let b = -2; b <= 2; b++) for (let a = -2; a <= 2; a++) { const p = Math.round(u) + a, q = Math.round(v) + b, j = q * w + p; if (p < 0 || q < 0 || p >= w || q >= h) continue; const d = (p - u) ** 2 + (q - v) ** 2 + (own[j] === label[i] ? 0 : 100); if (d < near) { near = d; k = j; } if (own[j] === label[i] && d < 1) { const s = 1 - Math.sqrt(d) + 1e-3; g[0] += vx[j] * s; g[1] += vy[j] * s; } }
    if (!g[0] && !g[1]) { g[0] = vx[k]; g[1] = vy[k]; } const m = Math.hypot(g[0], g[1]) + 1e-9, n = Math.hypot(gx[k], gy[k]) + 1e-9; guide[i * 2] = g[0] / m; guide[i * 2 + 1] = g[1] / m; told[i * 2] = gx[k] / n; told[i * 2 + 1] = gy[k] / n;
  }
}
// Two places of the sky with a border between them that no paint goes over: the streams go by each other there, or one comes out from under the other.
const half = (i) => ((i / FW | 0) >> 1) * drifting.W + ((i % FW) >> 1), parted = (i, j) => label[i] !== label[j] && (told[i * 2] * told[j * 2] + told[i * 2 + 1] * told[j * 2 + 1] < -0.1 || comesOut(i, j));
const comesOut = (i, j) => label[i] !== label[j] && drifting.source(...(drifting.own[half(i)] !== drifting.own[half(j)] ? [half(i), half(j)] : [half(i), sideOf(half(i))]));
const sideOf = (i) => [i + 1, i - 1, i + drifting.W, i - drifting.W].find((j) => drifting.own[j] !== undefined && drifting.own[j] !== drifting.own[i]) ?? i;
const rim = new Float32Array(N); // how far the nearest border is that streams go along
{
  const g = new Float32Array(N), f = new Float32Array(Math.max(FW, FH)), v = new Int32Array(Math.max(FW, FH)), z = new Float32Array(Math.max(FW, FH) + 1), by = (i, j) => parted(i, j) && !comesOut(i, j);
  for (let y = 0; y < FH; y++) for (let x = 0; x < FW; x++) { const i = y * FW + x; g[i] = (x + 1 < FW && by(i, i + 1)) || (y + 1 < FH && by(i, i + FW)) || (x && by(i, i - 1)) || (y && by(i, i - FW)) ? 0 : 1e9; }
  const line = (at, step, m) => { let k = 0; v[0] = 0; z[0] = -1e9; z[1] = 1e9; for (let q = 0; q < m; q++) f[q] = g[at + q * step];
    for (let q = 1; q < m; q++) { let c; while ((c = (f[q] + q * q - f[v[k]] - v[k] * v[k]) / (2 * q - 2 * v[k])) <= z[k]) k--; v[++k] = q; z[k] = c; z[k + 1] = 1e9; }
    k = 0; for (let q = 0; q < m; q++) { while (z[k + 1] < q) k++; g[at + q * step] = (q - v[k]) ** 2 + f[v[k]]; } };
  for (let y = 0; y < FH; y++) line(y * FW, 1, FW); for (let x = 0; x < FW; x++) line(x, FW, FH);
  for (let i = 0; i < N; i++) rim[i] = Math.sqrt(Math.min(g[i], 1e8)) / FH;
}
const starAt = (x, y) => { let n = 0; stars.forEach((q, i) => { if (Math.hypot(x - q.x, y - q.y) < q.r) n = i + 1; }); return n; }, starOf = new Uint8Array(N); // The star whose halo a point is in, from 1; the streams go round them.
for (let y = 0; y < FH; y++) for (let x = 0; x < FW; x++) starOf[y * FW + x] = starAt((x + 0.5) / FW * ASPECT, (y + 0.5) / FH);
const labelAt = (x, y) => label[clamp(y * FH | 0, 0, FH - 1) * FW + clamp(x / ASPECT * FW | 0, 0, FW - 1)];
const streams = {}; // The sky's flow without the stars' own.
const RIM = 0.035; // how near a border begins to turn the strokes along itself
function skyFlow(weight) {
  // The paint says how the strokes lie, the even flow which end is the front. A stream takes nothing from those that go by it the other way.
  const vx = new Float32Array(N), vy = new Float32Array(N), sp = new Float32Array(N).fill(1), px = new Float32Array(N), py = new Float32Array(N);
  NAMES.forEach((_, n) => {
    const own = new Float32Array(N); for (let i = 0; i < N; i++) if (label[i] === n && !starOf[i]) own[i] = weight[i];
    const levels = [4, 9, 22].map((q) => { const take = (f) => blur(f.map((v, i) => v * own[i]), FW, FH, q); return { m: blur(own, FW, FH, q), a: take(jxx), b: take(jxy), c: take(jyy) }; });
    for (let i = 0; i < N; i++) {
      if (label[i] !== n) continue;
      const q = levels.find((k) => k.m[i] > 0.3) ?? levels[2], m = q.m[i] + 1e-6, a = q.a[i] / m, b = q.b[i] / m, c = q.c[i] / m, th = 0.5 * Math.atan2(2 * b, a - c) + Math.PI / 2, ax = guide[i * 2], ay = guide[i * 2 + 1];
      const tx = Math.cos(th), ty = Math.sin(th), d = tx * ax + ty * ay, sign = d < 0 ? -1 : 1;
      const k = smooth(0.05, 0.35, Math.hypot(a - c, 2 * b) / (a + c + 1e-5)) * smooth(0.02, 0.15, m) * smooth(0.15, 0.6, Math.abs(d)); // Paint that lies across the stream isn't followed.
      px[i] = tx * sign * k + ax * (1.05 - k); py[i] = ty * sign * k + ay * (1.05 - k);
    }
  });
  const near = []; for (let b = -8; b <= 8; b += 2) for (let a = -8; a <= 8; a += 2) near.push([a, b, Math.exp(-(a * a + b * b) / 24)]);
  for (let y = 0; y < FH; y++) for (let x = 0; x < FW; x++) { // Over a border where the streams are one as well.
    const i = y * FW + x; let a = 0, b = 0; for (const [u, v, w] of near) { const X = x + u, Y = y + v; if (X < 0 || Y < 0 || X >= FW || Y >= FH) continue; const j = Y * FW + X; if (label[j] !== label[i] && guide[i * 2] * guide[j * 2] + guide[i * 2 + 1] * guide[j * 2 + 1] < 0.2) continue; a += px[j] * w; b += py[j] * w; }
    const m = Math.hypot(a, b) + 1e-6; vx[i] = a / m; vy[i] = b / m;
  }
  for (const q of outside) { // Round a star as water goes round a stone: at its edge nothing goes in or out.
    const R = q.r * 0.98, far = R * 4, x0 = Math.max(0, (q.x - far) / ASPECT * FW | 0), x1 = Math.min(FW, (q.x + far) / ASPECT * FW + 1 | 0), y0 = Math.max(0, (q.y - far) * FH | 0), y1 = Math.min(FH, (q.y + far) * FH + 1 | 0);
    for (let y = y0; y < y1; y++) for (let x = x0; x < x1; x++) {
      const i = y * FW + x, dx = (x + 0.5) / FW * ASPECT - q.x, dy = (y + 0.5) / FH - q.y, r = Math.hypot(dx, dy) + 1e-6, k = Math.min(1, R * R / (r * r)) * smooth(far, far * 0.6, r), rx = dx / r, ry = dy / r;
      const out = vx[i] * rx + vy[i] * ry, a = vx[i] + k * (vx[i] - 2 * out * rx), b = vy[i] + k * (vy[i] - 2 * out * ry), m = Math.hypot(a, b); if (m > 1e-4) { vx[i] = a / m; vy[i] = b / m; }
    }
  }
  // Where the strokes would turn on the spot, between two stars or where a stream splits, the turn is spread over more room.
  for (let turn = 0; turn < 40; turn++) {
    const tx = vx.slice(), ty = vy.slice(), D = turn < 20 ? 5 : 3;
    for (let y = D; y < FH - D; y++) for (let x = D; x < FW - D; x++) {
      const i = y * FW + x; if (starOf[i]) continue; let a = tx[i], b = ty[i], least = 1;
      for (const j of [i + D, i - D, i + D * FW, i - D * FW]) { if (starOf[j] || label[j] !== label[i] && parted(i, j)) continue; least = Math.min(least, tx[i] * tx[j] + ty[i] * ty[j]); a += tx[j]; b += ty[j]; }
      const m = Math.hypot(a, b); if (least > 1 - 0.011 * (D / 5) ** 2 || m < 1e-3) continue; vx[i] = a / m; vy[i] = b / m; // a radius of 0.04 is left as it is
    }
  }
  // By a border the strokes go along it and nowhere else: none crosses it, none runs into it.
  const at = (x, y) => clamp(y * FH | 0, 0, FH - 1) * FW + clamp(x / ASPECT * FW | 0, 0, FW - 1), edges = borders(curves).flatMap((c) => c.slice(1).map((p, i) => { const [a, b] = c[i], dx = p[0] - a, dy = p[1] - b, l = Math.hypot(dx, dy) + 1e-9, x = a + dx / 2, y = b + dy / 2; return [x, y, dx, dy, [0.003, 0.006].some((e) => parted(at(x - dy / l * e, y + dx / l * e), at(x + dy / l * e, y - dx / l * e)))]; })).filter((e) => e[4]);
  for (let y = 0; y < FH; y++) for (let x = 0; x < FW; x++) {
    const i = y * FW + x; if (rim[i] > RIM) continue; const X = (x + 0.5) / FW * ASPECT, Y = (y + 0.5) / FH; let a = 0, b = 0, m = 0;
    for (const e of edges) { const dx = e[0] - X, dy = e[1] - Y, q = dx * dx + dy * dy + 0.00002; if (q > 0.012) continue; const w = (e[2] * guide[i * 2] + e[3] * guide[i * 2 + 1] < 0 ? -1 : 1) / (q * q); a += e[2] * w; b += e[3] * w; m += Math.abs(w) * Math.hypot(e[2], e[3]); }
    const sure = Math.hypot(a, b) / (m + 1e-9), star = outside.reduce((t, q) => t * smooth(1, 1.2, Math.hypot(X - q.x, Y - q.y) / q.r), 1), k = smooth(RIM, RIM * 0.3, rim[i]) * smooth(0.1, 0.5, sure) * star, n = Math.hypot(a, b) + 1e-9;
    const p = vx[i] * (1 - k) + a / n * k, q = vy[i] * (1 - k) + b / n * k, z = Math.hypot(p, q); if (z > 1e-4) { vx[i] = p / z; vy[i] = q / z; }
  }
  streams.vx = vx.slice(); streams.vy = vy.slice();
  for (let y = 0; y < FH; y++) for (let x = 0; x < FW; x++) { // Clockwise: over the top to the right.
    const i = y * FW + x; if (!starOf[i]) continue; const q = stars[starOf[i] - 1], dx = (x + 0.5) / FW * ASPECT - q.x, dy = (y + 0.5) / FH - q.y, r = Math.hypot(dx, dy) + 1e-5;
    vx[i] = -dy / r; vy[i] = dx / r; sp[i] = q.inMoon ? 0 : q.still ? smooth(q.still, q.still * 1.3, r) : smooth(0, q.r * 0.3, r);
  }
  return { vx, vy, sp };
}
const frontGuide = (x, y, i) => (treesF[i] > 0.4 ? [0.05, -1] : [1, -0.2]);

function flow(weight, guide, houses = housesF) {
  // The strokes' direction from this layer's own paint only, carried on past its edge.
  const take = (f, s) => { const m = new Float32Array(N); for (let i = 0; i < N; i++) m[i] = f[i] * weight[i]; return blur(m, FW, FH, s); };
  const levels = [2, 4, 9, 22, 60].map((s) => ({ m: blur(weight, FW, FH, s), a: take(jxx, s), b: take(jxy, s), c: take(jyy, s) }));
  const vx = new Float32Array(N), vy = new Float32Array(N), sp = new Float32Array(N);
  for (let y = 0; y < FH; y++) for (let x = 0; x < FW; x++) {
    const i = y * FW + x, px = (x + 0.5) / FW * ASPECT, py = (y + 0.5) / FH;
    const l = levels.slice(houses[i] > 0.4 ? 0 : 1).find((k) => k.m[i] > 0.3) ?? levels[4], m = l.m[i] + 1e-6, a = l.a[i] / m, b = l.b[i] / m, c = l.c[i] / m;
    const th = 0.5 * Math.atan2(2 * b, a - c) + Math.PI / 2, coh = Math.hypot(a - c, 2 * b) / (a + c + 1e-5);
    let tx = Math.cos(th), ty = Math.sin(th); let [gx, gy] = guide(px, py, i); const gl = Math.hypot(gx, gy) + 1e-6; gx /= gl; gy /= gl;
    const d = tx * gx + ty * gy, s = d < 0 ? -1 : 1, k = smooth(0.05, 0.4, coh) * (0.35 + 0.65 * smooth(0, 0.25, Math.abs(d)));
    tx = tx * s * k + gx * (0.15 + 0.85 * (1 - k)); ty = ty * s * k + gy * (0.15 + 0.85 * (1 - k));
    vx[i] = tx; vy[i] = ty; sp[i] = 1;
  }
  const bx = blur(vx, FW, FH, 2.5), by = blur(vy, FW, FH, 2.5), bs = blur(sp, FW, FH, 2);
  for (let i = 0; i < N; i++) { const n = Math.hypot(bx[i], by[i]) + 1e-6, q = Math.min(1, n * 1.4) * bs[i]; vx[i] = bx[i] / n; vy[i] = by[i] / n; sp[i] = q; }
  return { vx, vy, sp };
}
const inv = frontF.map((v) => (v < 0.02 ? 1 : 0)), own = frontF.map((v) => (v > 0.98 ? 1 : 0));
const sky = skyFlow(inv), ground = flow(own, frontGuide);
{ // The crescent's strokes lie as they are painted and go clockwise too.
  const t = [jxx, jxy, jyy].map((f) => blur(f, FW, FH, 2));
  for (let y = 0; y < FH; y++) for (let x = 0; x < FW; x++) { const i = y * FW + x; if (Math.hypot((x + 0.5) / FW * ASPECT - moon.x, (y + 0.5) / FH - moon.y) < moon.still) { const th = 0.5 * Math.atan2(2 * t[1][i], t[0][i] - t[2][i]) + Math.PI / 2; const dx = (x + 0.5) / FW * ASPECT - moon.x, dy = (y + 0.5) / FH - moon.y, s = -Math.cos(th) * dy + Math.sin(th) * dx < 0 ? -1 : 1; const r = Math.hypot(dx, dy) + 1e-6, a = Math.cos(th) * s * 0.5 - dy / r, b = Math.sin(th) * s * 0.5 + dx / r, m = Math.hypot(a, b); sky.vx[i] = a / m; sky.vy[i] = b / m; } }
}
for (let i = 0; i < N; i++) ground.sp[i] *= 1 - housesF[i];
// The scan's own layers (`layers.mjs`): the land's strokes as if there were no cypress and no village, the cypress's by its edge along it and nowhere else.
const landF = down(landM), landTreesF = down(landTrees), covered = down(blur(cyp.map((v, i) => Math.max(v, vil[i])), MW, MH, 3)), onlyLand = landF.map((v, i) => (v > 0.98 && covered[i] < 0.02 ? 1 : 0));
const landFlow = flow(onlyLand, (x, y, i) => (landTreesF[i] > 0.4 ? [0.05, -1] : [1, -0.2]), new Float32Array(N));
const treeFlow = flow(cypF.map((v) => (v > 0.98 ? 1 : 0)), () => [0.05, -1], new Float32Array(N));
{
  const wide = blur(cypF, FW, FH, 5), thin = blur(cypF, FW, FH, 2);
  for (let y = 1; y < FH - 1; y++) for (let x = 1; x < FW - 1; x++) {
    const i = y * FW + x, gx = thin[i + 1] - thin[i - 1], gy = thin[i + FW] - thin[i - FW], g = Math.hypot(gx, gy), k = smooth(0.02, 0.12, g) * smooth(0.45, 0.3, Math.abs(wide[i] - 0.5)); if (!k) continue;
    const s = (-gy * treeFlow.vx[i] + gx * treeFlow.vy[i] < 0 ? -1 : 1) / g, a = treeFlow.vx[i] * (1 - k) - gy * s * k, b = treeFlow.vy[i] * (1 - k) + gx * s * k, n = Math.hypot(a, b) + 1e-6; treeFlow.vx[i] = a / n; treeFlow.vy[i] = b / n;
  }
}
log('flow');

const dirAt = (f, x, y) => { if (f === sky || f === streams) { const i = clamp(y * FH | 0, 0, FH - 1) * FW + clamp(x / ASPECT * FW | 0, 0, FW - 1); return [f.vx[i], f.vy[i]]; } const u = x / ASPECT; const a = bilinear(f.vx, FW, FH, u, y), b = bilinear(f.vy, FW, FH, u, y), n = Math.hypot(a, b) + 1e-6; return [a / n, b / n]; };
function trace(f, x, y, step) { // One midpoint step along the strokes.
  const [a, b] = dirAt(f, x, y), [c, d] = dirAt(f, x + a * step / 2, y + b * step / 2); return [x + c * step, y + d * step];
}

// ---------- the sky behind the cypress and the hills, the ground's paint a little past its edge ----------
const skyOnly = (x, y) => bilinear(wide, MW, MH, x / ASPECT, y) < 0.04;
const sample = (img, x, y, o) => {
  let u = x / ASPECT, v = y; u = u < 0 ? -u : u > 1 ? 2 - u : u; v = v < 0 ? -v : v > 1 ? 2 - v : v;
  const fx = clamp(u * W - 0.5, 0, W - 1.001), fy = clamp(v * H - 0.5, 0, H - 1.001), i = fx | 0, j = fy | 0, a = fx - i, b = fy - j, k = (j * W + i) * 3;
  for (let c = 0; c < 3; c++) o[c] = (img[k + c] * (1 - a) + img[k + 3 + c] * a) * (1 - b) + (img[k + W * 3 + c] * (1 - a) + img[k + W * 3 + 3 + c] * a) * b;
};
// Where each hidden point takes its paint from: the strokes' line back out to the open sky and as far again.
const srcX = new Float32Array(N), srcY = new Float32Array(N), known = new Float32Array(N);
const filled = QUICK && ['sky', 'ground'].map((n) => join(tmpdir(), `starry-filled-${n}.rgb`)), again = !(filled && filled.every(existsSync));
if (again) for (let y = 0; y < FH; y++) for (let x = 0; x < FW; x++) {
  const i = y * FW + x, px = (x + 0.5) / FW * ASPECT, py = (y + 0.5) / FH; srcX[i] = px; srcY[i] = py;
  if (wideF[i] < 0.02) { known[i] = 1; continue; }
  let best = null;
  for (const s of [-1, 1]) {
    let q = [px, py], n = 0; const st = 0.0025 * s;
    while (n < 150 && !(q[0] > 0 && q[0] < ASPECT && q[1] > 0 && q[1] < 1 && skyOnly(q[0], q[1]))) { q = trace(sky, q[0], q[1], st); n++; if (q[1] > 1 || q[1] < 0) n = 999; }
    if (n < 150 && (!best || n < best.n)) { let r = q; for (let k = 0; k < Math.min(n, 60) + 3; k++) { const t = trace(sky, r[0], r[1], st); if (!skyOnly(t[0], t[1])) break; r = t; } best = { n, r }; }
  }
  if (best) { srcX[i] = best.r[0]; srcY[i] = best.r[1]; known[i] = 1; }
}
// A smooth fill under it for what no line reaches (deep behind the hills: never seen).
const fillLow = [0, 1, 2].map((c) => { const f = new Float32Array(N); for (let i = 0; i < N; i++) f[i] = low[i * 3 + c] * inv[i]; const a = blur(f, FW, FH, 40), b = blur(inv, FW, FH, 40); return a.map((v, i) => v / (b[i] + 1e-3)); });
const [skyFull, groundFull] = again ? [new Uint8Array(full), new Uint8Array(full)] : filled.map((f) => new Uint8Array(readFileSync(f))), tmpc = [0, 0, 0];
const groundLow = [0, 1, 2].map((c) => { const f = new Float32Array(N); for (let i = 0; i < N; i++) f[i] = low[i * 3 + c] * own[i]; const a = blur(f, FW, FH, 5), b = blur(own, FW, FH, 5); return a.map((v, i) => v / (b[i] + 1e-3)); });
if (again) for (let y = 0; y < H; y++) for (let x = 0; x < W; x++) {
  const k = (y * W + x) * 3, q = (y * FH / H | 0) * FW + (x * FW / W | 0);
  if (wideF[q] === 0) { groundFull[k] = groundLow[0][q]; groundFull[k + 1] = groundLow[1][q]; groundFull[k + 2] = groundLow[2][q]; continue; }
  const u = (x + 0.5) / W, v = (y + 0.5) / H, f = bilinear(front, MW, MH, u, v);
  if (bilinear(wide, MW, MH, u, v) > 0.04) {
    const fi = Math.min(FH - 1, v * FH | 0) * FW + Math.min(FW - 1, u * FW | 0);
    if (known[fi]) { // Offsets, not places, are interpolated: neighbours may come from different sides.
      const ox = srcX[fi] - ((fi % FW) + 0.5) / FW * ASPECT, oy = srcY[fi] - ((fi / FW | 0) + 0.5) / FH; sample(full, u * ASPECT + ox, v + oy, tmpc);
      for (let c = 0; c < 3; c++) skyFull[k + c] = tmpc[c];
    } else for (let c = 0; c < 3; c++) skyFull[k + c] = bilinear(fillLow[c], FW, FH, u, v);
  }
  if (f < 0.98) for (let c = 0; c < 3; c++) { const g = bilinear(groundLow[c], FW, FH, u, v); groundFull[k + c] = f > 0.6 ? groundFull[k + c] : g; }
}
if (filled && again) [skyFull, groundFull].forEach((p, i) => writeFileSync(filled[i], p));
// The scan's layers. Where the land's own edge is, over the hills, its paint goes on smeared.
const { whose, from: paintOf, inSky: villageOf } = layers(cypressFull, villageFull, (x, y) => dirAt(landFlow, x / W * ASPECT, y / H)), layered = new Uint8Array(full.length), DARK = [22, 30, 30], BLUE = [40, 48, 78]; // where nobody looks
{
  const only = onlyLand, under = blur(only, FW, FH, 5), smeared = [0, 1, 2].map((c) => { const f = new Float32Array(N); for (let i = 0; i < N; i++) f[i] = low[i * 3 + c] * only[i]; return blur(f, FW, FH, 5).map((v, i) => v / (under[i] + 1e-3)); });
  for (let i = 0; i < W * H; i++) {
    const q = paintOf[i], k = i * 3; if (q < 0) { layered.set(whose[i] ? BLUE : DARK, k); continue; }
    const u = (q % W + 0.5) / W, v = ((q / W | 0) + 0.5) / H, real = whose[i] === TREE || whose[i] === VILLAGE || bilinear(landM, MW, MH, u, v) > 0.6;
    for (let c = 0; c < 3; c++) layered[k + c] = real ? full[q * 3 + c] : bilinear(smeared[c], FW, FH, u, v);
  }
}
const skyLayer = skyFull.slice(); for (let i = 0; i < W * H; i++) if (villageOf[i] >= 0) for (let c = 0; c < 3; c++) skyLayer[i * 3 + c] = full[villageOf[i] * 3 + c];
log('layers');
if (!QUICK) { encode(layered, W, H, join(out, 'layers.jpg')); encode(full, W, H, join(out, 'thumb.jpg'), ['-vf', 'scale=640:-1', '-q:v', '4']); encode(skyLayer, W, H, join(out, 'sky.jpg')); encode(groundFull, W, H, join(out, 'ground.jpg')); }

// ---------- textures of numbers ----------
const byte = (v) => Math.round(clamp(v) * 255);
const field = new Uint8Array(N * 4).fill(127); // sky xy, and xy of the layer that is there in the picture of the layers, each times its speed
const whoseAt = (u, v) => whose[(v * H | 0) * W + (u * W | 0)], at = (m, u, v) => bilinear(m, FW, FH, Math.abs(u), v > 1 ? 2 - v : v);
for (let i = 0; i < N; i++) {
  const u = (i % FW + 0.5) / FW, v = ((i / FW | 0) + 0.5) / FH, is = whoseAt(u, v), f = is === TREE ? treeFlow : landFlow, put = (c, x) => { field[i * 4 + c] = Math.round(clamp(x * 0.5 + 0.5) * 254); };
  put(0, sky.vx[i] * sky.sp[i]); put(1, sky.vy[i] * sky.sp[i]); if (!is || is === VILLAGE) continue;
  const [a, b] = is === LAND_ASIDE ? [u - ASIDE[0] / W, v - ASIDE[1] / H] : [u, v]; if (is === LAND && b < 0.45) continue; // only the sky there
  put(2, at(f.vx, a, b) * at(f.sp, a, b)); put(3, at(f.vy, a, b) * at(f.sp, a, b));
}
writeFileSync(join(out, 'field.bin'), field);
const mask = new Uint8Array(MW * MH * 4); // the land in front of the sky, its trees, the land with the steeple, for the strokes' look, lit windows; the cypress and the village are in cells.bin
for (let i = 0; i < MW * MH; i++) { mask[i * 4] = byte(landM[i]); mask[i * 4 + 1] = byte(landTrees[i]); mask[i * 4 + 2] = byte(land0[i]); mask[i * 4 + 3] = byte(lit[i]); }
writeFileSync(join(out, 'mask.bin'), mask);

// ---------- the strokes: a colour, a size and the line each goes along ----------
const placeOf = ([x, y]) => clamp(y * FH | 0, 0, FH - 1) * FW + clamp(x / ASPECT * FW | 0, 0, FW - 1);
const POINTS = 16;
const skyMid = new Uint8Array(MW * MH * 3), groundMid = new Uint8Array(MW * MH * 3);
for (let y = 0; y < MH; y++) for (let x = 0; x < MW; x++) for (let c = 0; c < 3; c++) {
  const i = (y * MW + x) * 3 + c, a = (Math.min(H - 1, y * 2) * W + x * 2) * 3 + c; skyMid[i] = (skyFull[a] + skyFull[a + 3] + skyFull[Math.min(a + W * 3, skyFull.length - 1)]) / 3; groundMid[i] = (groundFull[a] + groundFull[a + 3] + groundFull[Math.min(a + W * 3, groundFull.length - 1)]) / 3;
}
const chans = (img) => [0, 1, 2].map((c) => { const f = new Float32Array(MW * MH); for (let i = 0; i < f.length; i++) f[i] = img[i * 3 + c]; return f; });
const skyC = chans(skyMid), groundC = chans(groundMid);
const lum = new Float32Array(N); for (let i = 0; i < N; i++) lum[i] = (low[i * 3] + low[i * 3 + 1] + low[i * 3 + 2]) / 765;
const mean = blur(lum, FW, FH, 5), detail = blur(lum.map((v, i) => Math.abs(v - mean[i])), FW, FH, 4);
const paths = [], params = [], ranges = [], wideOf = new Map([[skyC, 0], [groundC, 0]]); for (const k of wideOf.keys()) wideOf.set(k, Object.assign(k.map((c) => blur(c, MW, MH, 22)), { name: k === skyC ? 's' : 'g' }));
// A stroke only rides along its line: how fast is the shader's SPEED, so the longer the way, the rarer it has to come and go.
const BLEND = 0.55; // A stroke of the sky has this much of the colour its whole way has, so that it is at home all along it.
const SETTLE = 0.0204; // how far a stroke goes while it comes or goes: the shader's 2.4 s
const softened = new Map(), softly = (img, q) => { const k = `${wideOf.get(img).name}${q}`; if (!softened.has(k)) softened.set(k, img.map((c) => blur(c, MW, MH, q))); return softened.get(k); };
const always = () => 1, byStar = ([a, b]) => outside.some((q) => Math.hypot(a - q.x, b - q.y) < q.r + 0.011), inStar = ([a, b]) => outside.some((q) => Math.hypot(a - q.x, b - q.y) < q.r * 0.97);
const painter = (img, size) => { // The colour of the paint at some places, stronger against what is round it.
  const around = wideOf.get(img), soften = softly(img, Math.max(1, size * MH * 0.35)), at = (m, [x, y]) => bilinear(m, MW, MH, clamp(x / ASPECT), clamp(y));
  return (home, places = [home], share = 1) => [0, 1, 2].map((c) => { const s = at(soften[c], home) * (1 - share) + places.reduce((t, p) => t + at(soften[c], p), 0) / places.length * share, m = at(around[c], home); return m + (s - m) * 1.35; });
};
function add(name, list) {
  const start = params.length; for (let i = list.length - 1; i > 0; i--) { const j = rnd() * (i + 1) | 0; [list[i], list[j]] = [list[j], list[i]]; }
  for (const s of list) { paths.push(s.line); params.push(s); } ranges.push({ name, start, count: list.length });
}
const bends = new Float32Array(N); // the radius the sky's strokes turn on, or run together on; a stream's border isn't a bend
for (let y = 0; y < FH; y++) for (let x = 0; x < FW; x++) {
  const i = y * FW + x, a = streams.vx[i], b = streams.vy[i]; let most = 0;
  for (const [dx, dy] of [[7, 0], [-7, 0], [0, 7], [0, -7]]) { const j = clamp(y + dy, 0, FH - 1) * FW + clamp(x + dx, 0, FW - 1); if (!parted(i, j) && !starOf[j] && !starOf[i]) most = Math.max(most, Math.abs(Math.atan2(a * streams.vy[j] - b * streams.vx[j], a * streams.vx[j] + b * streams.vy[j]))); }
  bends[i] = 0.0085 / (most + 1e-3);
}
const bendAt = (x, y) => bends[clamp(y * FH | 0, 0, FH - 1) * FW + clamp(x / ASPECT * FW | 0, 0, FW - 1)];
// Strokes that ride along lines. One comes and goes in its place, wherever its line begins and ends; only under what lies over the
// streams anyway, a star, the hills, the cypress, does a line go on until nothing of its stroke is seen.
const LEAST = 0.05; // There is no stroke with less way than this: it would only blink.
function layer(name, { f, img, size, len, gap, travel, within, chance = always, part = always, goes = (a, b) => a === b, kind, fine = 0, more = false }) {
  const paint = painter(img, size), list = [], under = f === streams, of = under ? (x, y) => labelAt(x, y) : (x, y) => part(clamp(x / ASPECT), clamp(y)), opens = (p, q) => !parted(placeOf(p), placeOf(q)); // over a border where two streams are one a line goes on
  for (let gy = -gap; gy < 1 + gap; gy += gap) for (let gx = -gap; gx < ASPECT + gap; gx += gap) for (let again = 0; again < (more ? 2 : 1); again++) {
    const x = gx + rnd() * gap, y = gy + rnd() * gap, u = clamp(x / ASPECT), v = clamp(y); if (under && starAt(x, y)) continue;
    const half = size * (0.7 + rnd() * 0.6), room = under && !fine ? half * 0.6 : 0; // A broad stroke keeps off the border by half of itself.
    const mine = of(x, y), sees = (p) => within(clamp(p[0] / ASPECT), clamp(p[1])) && !(under && inStar(p)), ok = (p, from) => sees(p) && (from && under ? opens(from, p) : goes(mine, of(p[0], p[1]))) && !(under && (!fine && (bendAt(p[0], p[1]) < 0.05 || rimAt(p[0], p[1]) < room))); if (!ok([x, y]) || rnd() > chance(u, v)) continue;
    const long = Math.min(len * (0.75 + rnd() * 0.6), under ? Math.max(0.015, bendAt(x, y) * 1.1) : 1), far = typeof travel === 'function' ? travel(u, v) : travel;
    const ride = (total) => {
      const step = total / (POINTS - 1), hidden = Math.ceil((long + SETTLE) / step);
      const walk = (s) => {
        const pts = []; let q = [x, y], end = 0;
        while (pts.length < POINTS && !end) {
          let n = q; for (let j = 0; j < 3 && !end; j++) {
            let m = trace(f, n[0], n[1], s / 3); const lower = under && !opens(n, m) && isUnder(n, m); if (under && !lower && sees(m) && !opens(n, m)) m = beside(m, of(n[0], n[1]), step / 5) ?? m; // It slides along a border.
            if (!sees(m) || lower) end = 2; else if (!ok(m, n) || under && turned(n, m, s) < 0.5) end = 1; n = m;
          }
          if (!end) { pts.push(n); q = n; }
        }
        const real = pts.length;
        if (end === 2 && under) { let [a, b] = dirAt(f, q[0], q[1]); a *= Math.sign(s); b *= Math.sign(s); const star = outside.find((o) => Math.hypot(q[0] - o.x, q[1] - o.y) < o.r * 1.15); for (let k = 0; k < hidden && k < POINTS; k++) {
          if (star) { const X = star.x - q[0], Y = star.y - q[1], r = Math.hypot(X, Y) + 1e-6; if (r > star.r * 0.6) { a += X / r * 1.2; b += Y / r * 1.2; const l = Math.hypot(a, b) + 1e-6; a /= l; b /= l; } } // It stays under its star, however small that is.
          q = [q[0] + a * step, q[1] + b * step]; pts.push(q); } }
        return { pts, real, hidden: end === 2 && under, end };
      };
      const back = walk(-step), fore = walk(step), all = [...back.pts.reverse(), [x, y], ...fore.pts], mid = back.pts.length, first = mid - back.real, last = mid + fore.real;
      // All of the hidden part or none of it: a stroke never comes or goes half out of what hides it.
      let a = Math.max(0, Math.min(mid - (POINTS >> 1), all.length - POINTS)), z = Math.min(all.length, a + POINTS) - 1;
      const intoStart = back.hidden && a < first + 3, intoEnd = fore.hidden && z > last - 3;
      if (intoStart && (!intoEnd || mid - first < last - mid)) { a = 0; z = Math.min(all.length - 1, Math.max(mid, POINTS - 1)); if (z > POINTS - 1) a = z - POINTS + 1; if (fore.hidden && z < all.length - 1 && z > last - 3) z = Math.max(mid, last - 3); }
      else if (intoEnd) { z = all.length - 1; a = Math.max(0, z - POINTS + 1); if (a > mid) { a = mid; z = Math.min(z, a + POINTS - 1); } if (back.hidden && a > 0 && a < first + 3) a = Math.min(mid, first + 3); }
      return { line: all.slice(a, z + 1), seen: all.slice(Math.max(a, first), Math.min(z, last) + 1), home: mid - a, total, step, near: Math.min(back.end === 1 ? back.real * step : 1, fore.end === 1 ? fore.real * step : 1) };
    };
    const way = ride(long + far); if (under && (way.line.length - 1) * way.step - long < LEAST) continue;
    if (again && rnd() > smooth(0.07, 0.02, way.near)) continue; // Where lines end strokes are half gone, so there are more of them.
    const { line, home, total } = way, n = line.length; if (n < 3) continue;
    const seen = way.seen.filter((p) => !byStar(p)), rgb = !under ? paint([x, y]) : paint([x, y], seen.length ? seen : [[x, y]], byStar([x, y]) ? 1 : BLEND); // A star's paint isn't carried away.
    while (line.length < POINTS) line.push(line[n - 1]);
    list.push({ line, rgb, half, len: Math.min(1, long / total), usable: (n - 1) / (POINTS - 1), home: home / (POINTS - 1), total, kind: typeof kind === 'function' ? kind(u, v) : kind, stream: under ? mine : 0 });
  }
  if (name === 'star') add(name, list); return list;
}
const rimAt = (x, y) => rim[clamp(y * FH | 0, 0, FH - 1) * FW + clamp(x / ASPECT * FW | 0, 0, FW - 1)];
// One stream comes out from under another there: its line goes on beneath.
const isUnder = (p, q) => { const i = placeOf(p), j = placeOf(q); return label[i] === NAMES.indexOf('aside') && comesOut(i, j); };
// The nearest place of the same stream, if a line has only just slipped over its border.
function beside([x, y], mine, most) {
  const i = x / ASPECT * FW | 0, j = y * FH | 0; let best = null, near = most;
  for (let b = -4; b <= 4; b++) for (let a = -4; a <= 4; a++) { const X = (i + a + 0.5) / FW * ASPECT, Y = (j + b + 0.5) / FH, d = Math.hypot(X - x, Y - y); if (d < near && labelAt(X, Y) === mine) { near = d; best = [X, Y]; } }
  return best;
}
// How much a step goes the way the strokes lie where it comes to: less than a half is a corner, no stroke bends round it.
const turned = (p, q, s) => { const [a, b] = dirAt(streams, q[0], q[1]), dx = q[0] - p[0], dy = q[1] - p[1]; return (dx * a + dy * b) * Math.sign(s) / (Math.hypot(dx, dy) + 1e-9); };
// Strokes that turn with their star for good: where one is, what it turns about and where its paint is are all it needs.
function halo(which, { size, len, gap, chance = always }) {
  const paint = painter(skyC, size), list = [];
  for (const q of which) for (let gy = q.y - q.r; gy < q.y + q.r; gy += gap) for (let gx = q.x - q.r; gx < q.x + q.r; gx += gap) {
    const x = gx + rnd() * gap, y = gy + rnd() * gap, dx = x - q.x, dy = y - q.y, off = Math.hypot(dx, dy) / q.r; if (off > 1 || off * q.r < (q.hole ?? 0)) continue;
    if (!q.inMoon && off > 0.9 && rnd() < smooth(0.9, 1.08, off)) continue; // A halo thins out at its edge, over the stream round it.
    // What is off the picture, behind the cypress or under the crescent comes into sight too: it has the paint of its ring's other side.
    const open = ([a, b]) => { const far = Math.hypot(a - q.x, b - q.y) + 1e-6, tx = -(b - q.y) / far * len * 0.6, ty = (a - q.x) / far * len * 0.6; return [-1, 0, 1].every((k) => { const e = a + tx * k, g = b + ty * k; return e > 0.006 && e < ASPECT - 0.006 && g > 0.006 && g < 0.994 && F(wideF, e / ASPECT, g) < 0.02 && F(crescent, e / ASPECT, g) < 0.15; }); };
    const from = Array.from({ length: 24 }, (_, k) => { const t = (k % 2 ? 1 : -1) * (12 - (k >> 1)) * Math.PI / 12; return [q.x + dx * Math.cos(t) - dy * Math.sin(t), q.y + dx * Math.sin(t) + dy * Math.cos(t)]; }), own = open([x, y]) ? [x, y] : from.find(open) ?? [x, y];
    if (rnd() > chance(clamp(own[0] / ASPECT), clamp(own[1]))) continue;
    const long = len * (0.75 + rnd() * 0.6), total = long + 0.02, line = Array(POINTS).fill([q.x, q.y]); line[0] = [x, y]; line[2] = own;
    list.push({ line, rgb: paint(own), half: size * (0.7 + rnd() * 0.6), len: long / total, usable: 1, home: 0, total, kind: 1, turns: starTurns(q), stream: 0 });
  }
  add('star', list);
}
// How many times a halo turns in the 5040 s the clock starts over after: its middle goes as fast as the streams.
const starTurns = (q) => 2 * Math.round(5040 * 0.0085 / ((q.still ? (q.r + q.still) / 2 : q.r * 0.65) * 2 * Math.PI) / 2);
const nearSky = blur(inv, FW, FH, 14), inSky = (u, v) => F(nearSky, u, v) > 0.06, inGround = (u, v) => M(front, u, v) > 0.5;
const d = (u, v, a, b) => smooth(a, b, F(detail, u, v));
const BIG = { size: 0.0072, len: 0.05, gap: 0.0095 }, MIDDLE = { size: 0.0036, len: 0.036, gap: 0.0058 }, SMALL = { size: 0.0024, len: 0.024, gap: 0.0068, chance: (u, v) => d(u, v, 0.03, 0.07) };
const inSkyStreams = { f: streams, img: skyC, travel: 0.17, within: inSky, kind: 0 };
const sky4 = [ // from the broad strokes to the fine ones
  layer('sky', { ...inSkyStreams, ...BIG, more: true }),
  layer('sky', { ...inSkyStreams, size: 0.0034, len: 0.024, gap: 0.0040, chance: (u, v) => Math.max(smooth(0.062, 0.05, bendAt(u * ASPECT, v)), smooth(0.009, 0.004, rimAt(u * ASPECT, v))), fine: 1, more: true }), // instead of the broad ones, which stay out of a swirl's eye and off the borders
  layer('sky', { ...inSkyStreams, ...MIDDLE, fine: 1, more: true }), layer('sky', { ...inSkyStreams, ...SMALL, fine: 2 })];
// How many strokes lie over a place, on the average of their way: where lines run together or begin there are too few, whatever comes and goes.
const thick = new Float32Array(N), press = (q) => {
  const len = Math.min(q.len, q.usable), room = q.usable - len, way = room * q.total, moves = way > 0.004, soft = Math.min(SETTLE / way, 0.5), times = moves ? 10 : 1, start = clamp(q.home - len / 2, 0, room), one = len * q.total * 2 * q.half * FH * FH / (times * 18);
  for (let t = 0; t < times; t++) { const age = (t + 0.5) / times, there = moves ? smooth(0, soft, age) * smooth(0, soft, 1 - age) : 1; for (let k = 0; k < 6; k++) {
    const at = (moves ? room * age : start) + (k + 0.5) / 6 * len, e = clamp(at) * (POINTS - 1), i = Math.min(e | 0, POINTS - 2), f = e - i, [ax, ay] = q.line[i], [bx, by] = q.line[i + 1], l = Math.hypot(bx - ax, by - ay) + 1e-9;
    for (const o of [-0.6, 0, 0.6]) { const x = (ax + (bx - ax) * f - (by - ay) / l * o * q.half) / ASPECT * FW | 0, y = (ay + (by - ay) * f + (bx - ax) / l * o * q.half) * FH | 0; if (x >= 0 && y >= 0 && x < FW && y < FH) thick[y * FW + x] += one * there; }
  } }
};
for (const l of sky4) l.forEach(press);
for (let turn = 0; turn < 4; turn++) { const has = blur(thick, FW, FH, 2.5), more = layer('sky', { ...inSkyStreams, size: 0.0030, len: 0.022, gap: 0.0036, chance: (u, v) => smooth(7, 4.5, F(has, u, v)), fine: 1 }); more.forEach(press); sky4.push(more); }
// Where even so the canvas would show, at the ends where nothing can ride: strokes that lie still, under all the others.
const ENOUGH = 2.8, still = [];
for (let turn = 0; turn < 4; turn++) {
  const has = blur(thick, FW, FH, 1.5), paint = painter(skyC, 0.003);
  for (let j = 0; j < FH; j += 3) for (let i = 0; i < FW; i += 3) {
    const o = j * FW + i; if (has[o] >= ENOUGH || rnd() > 0.5 || starOf[o] || !inSky((i + 0.5) / FW, (j + 0.5) / FH) || frontF[o] > 0.9) continue;
    const x = (i + rnd()) / FW * ASPECT, y = (j + rnd()) / FH, mine = labelAt(x, y), long = 0.012 + rnd() * 0.012, step = long / (POINTS - 1), go = (dir) => { const pts = []; let q = [x, y]; for (let k = 0; k < POINTS >> 1; k++) { const p = trace(streams, q[0], q[1], dir * step); if (parted(placeOf(q), placeOf(p)) || inStar(p) || turned(q, p, dir) < 0.5) break; pts.push(p); q = p; } return pts; };
    const back = go(-1).reverse(), line = [...back, [x, y], ...go(1)].slice(0, POINTS), n = line.length; if (n < 5) { const [a, b] = dirAt(streams, x, y); line.length = 0; for (let k = 0; k < POINTS; k++) line.push([x + a * step * 0.7 * (k - 7.5), y + b * step * 0.7 * (k - 7.5)]); back.length = 7; } while (line.length < POINTS) line.push(line[n - 1]);
    const q = { line, rgb: paint([x, y]), half: 0.0015 + rnd() * 0.0012, len: 1, usable: n < 5 ? 1 : (n - 1) / (POINTS - 1), home: Math.min(back.length, POINTS - 1) / (POINTS - 1), total: long, kind: 0, stream: mine }; still.push(q); press(q);
  }
}
log(`lying still: ${still.length}`);
if (debugDir) { // How strictly the strokes keep to a border: the angle between a stroke's way and the border, no farther from it than 0.008.
  const count = [0, 0, 0, 0]; let crossed = 0, all = 0;
  for (const l of sky4) for (const q of l) { const n = Math.round(q.usable * (POINTS - 1)); all++; if (q.stream !== NAMES.indexOf('aside') && q.line.slice(0, n + 1).some(([x, y], k) => k && parted(placeOf(q.line[k - 1]), placeOf([x, y])) && !inStar([x, y]) && inSky(clamp(x / ASPECT), clamp(y)) && x > 0 && x < ASPECT && y > 0 && y < 1 && F(frontF, x / ASPECT, y) < 0.02)) crossed++;
    for (let k = 0; k < n; k++) { const [ax, ay] = q.line[k], [bx, by] = q.line[k + 1], x = (ax + bx) / 2, y = (ay + by) / 2, i = x / ASPECT * FW | 0, j = y * FH | 0; if (i < 4 || j < 4 || i > FW - 5 || j > FH - 5 || byStar([x, y]) || frontF[j * FW + i] > 0.02) continue; const o = j * FW + i, d = rim[o]; if (d > 0.008 || d < 0.003) continue;
      let gx = 0, gy = 0; for (let e = -3; e <= 3; e++) { gx += rim[o + 3 + e * FW] - rim[o - 3 + e * FW]; gy += rim[o + 3 * FW + e] - rim[o - 3 * FW + e]; } const a = Math.asin(clamp(Math.abs(gx * (bx - ax) + gy * (by - ay)) / (Math.hypot(gx, gy) * Math.hypot(bx - ax, by - ay) + 1e-12))) * 57.3; count[a < 5 ? 0 : a < 15 ? 1 : a < 30 ? 2 : 3]++; } }
  const t = count.reduce((a, b) => a + b); log(`by a border the strokes go along it within 5 degrees ${(count[0] / t * 100).toFixed(1)} %, 15 ${(count[1] / t * 100).toFixed(1)} %, 30 ${(count[2] / t * 100).toFixed(1)} %, more ${(count[3] / t * 100).toFixed(1)} %; leave their stream: ${crossed} of ${all}`);
  writeFileSync(join(debugDir, 'rim.bin'), Uint8Array.from(rim, (v) => Math.min(255, v * 5000)));
}
// A stream lies whole over the one before it: on a border it is always the same one that is on top, however the strokes pass.
for (const over of ORDER) for (const l of [still, ...sky4]) add('sky', l.filter((q) => q.stream === NAMES.indexOf(over)));
seed = 4036645966; // The stars and the ground were approved with the chances these give their strokes: they stay, whatever changes in the streams.
for (const brush of [BIG, MIDDLE, SMALL]) halo(outside, brush);
for (const brush of [MIDDLE, { size: 0.0022, len: 0.022, gap: 0.0042 }]) halo([stars[12]], brush);
{ // The crescent: its own strokes lie still, others go along it from horn to horn over them.
  const own = { f: sky, img: skyC, within: (u, v) => F(crescent, u, v) > 0.5 };
  layer('star', { ...own, size: 0.0036, len: 0.024, gap: 0.0045, travel: 0.02, kind: 6 }); layer('star', { ...own, size: 0.0018, len: 0.016, gap: 0.0032, travel: 0.02, kind: 6 });
  layer('star', { ...own, size: 0.0032, len: 0.026, gap: 0.0045, travel: 0.09, kind: 7 }); layer('star', { ...own, size: 0.0018, len: 0.018, gap: 0.0034, travel: 0.09, kind: 7 });
}
// The ground lies in layers, as it was painted: the hills, the trees on them, the houses, the cypress before all. What is under another
// goes on a little beneath it. The hills and the trees rock in the wind and never come or go; the paint of the cypress climbs it.
const [CYPRESS, TREES, HILLS, HOUSES] = [2, 3, 4, 5], land = (u, v) => F(cypF, u, v) > 0.5 ? CYPRESS : F(treesF, u, v) > 0.5 ? TREES : F(housesF, u, v) > 0.4 ? HOUSES : HILLS;
const beneath = { [HILLS]: [HILLS, TREES, HOUSES, CYPRESS], [TREES]: [TREES, HOUSES, CYPRESS], [HOUSES]: [HOUSES, HILLS], [CYPRESS]: [CYPRESS] }, ROOM = 0.036; // how much longer than its stroke a line is, to rock on
const onLand = { f: ground, img: groundC, within: inGround, part: land, goes: (a, b) => beneath[a].includes(b), kind: land }, way = (houses) => (u, v) => ({ [CYPRESS]: 0.05, [HOUSES]: houses })[land(u, v)] ?? ROOM;
seed = 3770308047;
const land4 = [
  layer('ground', { ...onLand, size: 0.0036, len: 0.022, gap: 0.0052, travel: 0.002, chance: (u, v) => (land(u, v) === CYPRESS ? 1 : 0) }), // They lie still under those that climb: where these come and go the canvas would show.
  layer('ground', { ...onLand, size: 0.0055, len: 0.03, gap: 0.0078, travel: way(0.02) }),
  layer('ground', { ...onLand, size: 0.0028, len: 0.02, gap: 0.0050, travel: way(0.016), chance: (u, v) => 0.45 + 0.55 * d(u, v, 0.02, 0.06) }),
  layer('ground', { ...onLand, size: 0.0015, len: 0.011, gap: 0.0036, travel: way(0.008), chance: (u, v) => Math.max(d(u, v, 0.03, 0.08) * 0.35, F(housesF, u, v)) }),
  layer('ground', { ...onLand, size: 0.0010, len: 0.0065, gap: 0.0027, travel: way(0.004), chance: (u, v) => F(housesF, u, v) * d(u, v, 0.02, 0.05) })];
for (const over of [HILLS, TREES, HOUSES, CYPRESS]) for (const l of land4) add('ground', l.filter((q) => q.kind === over));
seed = 2918467122; // The sky was approved with the chances this gives its strokes: they stay, whatever changes on the ground.
const count = params.length, rows = Math.ceil(count / 128), pathBin = new Uint16Array(2048 * rows * 2), SIZE = 12, paramBin = new Uint8Array(count * SIZE);
const U = (v) => Math.round(clamp(v) * 65535);
params.forEach((s, i) => { // Paths: 128 strokes a row, 16 points each; places are (-0.25..1.75) of the height so that they may leave the picture.
  const o = ((i >> 7) * 2048 + (i & 127) * POINTS) * 2;
  s.line.forEach(([x, y], k) => { pathBin[o + k * 2] = U((x + 0.25) / 2); pathBin[o + k * 2 + 1] = U((y + 0.25) / 2); });
  paramBin.set([...s.rgb.map((c) => clamp(c, 0, 255)), s.kind, byte(s.half / 0.012), byte(s.len), byte(s.usable), byte(s.home), byte(s.total / 0.32), s.turns ? s.turns / 2 : rnd() * 256, rnd() * 256, rnd() * 256], i * SIZE);
});
writeFileSync(join(out, 'paths.bin'), pathBin); writeFileSync(join(out, 'strokes.bin'), paramBin);
writeFileSync(join(out, 'meta.json'), JSON.stringify({ aspect: ASPECT, field: [FW, FH], mask: [MW, MH], pathRows: rows, points: POINTS, stroke: SIZE, stars: outside, ranges, count,
  sway: { x: uv('view', [[560, 0]])[0][0] * ASPECT, half: 0.27, top: uv('view', [[0, 85]])[0][1], base: uv('view', [[0, 1560]])[0][1] } }, null, 1));
{ // What tells the scan's strokes apart: the sky's number of every place, the number of the layer that is there in the picture of the layers, how much of the cypress is there, whether a star's stroke is, and under LOW, where there are no stars, how much of the village.
  const LOW = 0.632;
  const map = cells({ count, points: POINTS, stroke: SIZE, aspect: ASPECT, mask: [MW, MH] }, ranges.find((r) => r.name === 'ground').start, paramBin, pathBin), c = new Uint8Array(MW * MH * 4);
  for (let y = 0; y < MH; y++) for (let x = 0; x < MW; x++) {
    const i = y * MW + x, j = (y * W + x) * 2, q = paintOf[j], number = whose[j] === TREE ? map.cypress : map.land, low = y > LOW * MH;
    c[i * 4] = map.sky[i]; c[i * 4 + 1] = q < 0 || whose[j] === VILLAGE ? 128 : number[((q / W | 0) >> 1) * MW + ((q % W) >> 1)]; c[i * 4 + 2] = byte(cyp[i]); c[i * 4 + 3] = low ? byte(vil[i]) : map.star[i];
    if (low ? map.star[i] : vil[i]) throw new Error('A star is under LOW, or the village over it');
  }
  writeFileSync(join(out, 'cells.bin'), c);
}
log(`strokes: ${ranges.map((r) => `${r.name} ${r.count}`).join(', ')}; ${count} in all`);

if (debugDir) {
  writeFileSync(join(debugDir, 'borders.json'), JSON.stringify(curves));
  { const t = blur(thick, FW, FH, 2.5), c = new Uint8Array(N * 3); for (let i = 0; i < N; i++) { const v = clamp(t[i] / 8) * 255; c[i * 3] = t[i] < ENOUGH ? 255 : v; c[i * 3 + 1] = v; c[i * 3 + 2] = v; } for (const q of still) { const [x, y] = q.line[0]; c[((y * FH | 0) * FW + (x / ASPECT * FW | 0)) * 3 + 1] = 255; } encode(c, FW, FH, join(debugDir, 'dbg_thick.png'), []); }
  const show = new Uint8Array(N * 3);
  for (let i = 0; i < N; i++) { show[i * 3] = low[i * 3] * 0.4 + 150 * treesF[i]; show[i * 3 + 1] = low[i * 3 + 1] * 0.4 + 150 * housesF[i]; show[i * 3 + 2] = low[i * 3 + 2] * 0.4 + 150 * (frontF[i] > 0.5 ? 1 : 0); }
  encode(show, FW, FH, join(debugDir, 'dbg_mask.png'), []);
  const noise = new Float32Array(N).map(() => rnd() * 255), lic = new Uint8Array(N * 3); // The flow's lines, brighter towards where they go.
  for (let y = 0; y < FH; y++) for (let x = 0; x < FW; x++) {
    const i = y * FW + x, f = frontF[i] > 0.5 ? ground : sky; let s = 0, w = 0;
    for (const dir of [-1, 1]) { let q = [(x + 0.5) / FW * ASPECT, (y + 0.5) / FH]; for (let k = 0; k < 14; k++) { const a = 1 - k / 14; s += bilinear(noise, FW, FH, clamp(q[0] / ASPECT), clamp(q[1])) * a; w += a; q = trace(f, q[0], q[1], dir * 1 / FH); } }
    const l = clamp((s / w - 128) / 40 + 0.5), sp = 0.25 + 0.75 * f.sp[i], ang = Math.atan2(f.vy[i], f.vx[i]);
    for (let c = 0; c < 3; c++) lic[i * 3 + c] = 255 * l * sp * (0.55 + 0.45 * Math.cos(ang - c * 2.094));
  }
  encode(lic, FW, FH, join(debugDir, 'dbg_flow.png'), []);
  for (const [n, img] of [['sky', skyFull], ['ground', groundFull]]) { encode(img, W, H, join(debugDir, `dbg_${n}.jpg`), ['-vf', 'scale=1400:-1', '-q:v', '3']); }
}
await Promise.all(encoding); rmSync(tmp, { recursive: true });
log('done');
