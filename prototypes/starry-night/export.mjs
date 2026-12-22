// Packs what prepare.mjs made for the app: node export.mjs (about 15 s; needs ffmpeg and clang).
// Writes the assets of :feature:starrynight:logic-impl. Everything is little-endian and read by PaintingLoader.
import { execFileSync } from 'node:child_process';
import { mkdirSync, mkdtempSync, readFileSync, rmSync, statSync, writeFileSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { dirname, join } from 'node:path';
import { fileURLToPath } from 'node:url';
import { deflateSync } from 'node:zlib';

const here = dirname(fileURLToPath(import.meta.url)), data = (n) => readFileSync(join(here, 'data', n));
const to = join(here, '../../feature/starrynight/logic-impl/src/main/assets/starry-night'); mkdirSync(to, { recursive: true });
const temp = mkdtempSync(join(tmpdir(), 'starry-')), meta = JSON.parse(data('meta.json'));
const clamp = (x, a = 0, b = 1) => Math.min(b, Math.max(a, x));
const save = (name, bytes) => { writeFileSync(join(to, name), bytes); console.log(name.padEnd(14), String(bytes.length).padStart(9), 'packed', deflateSync(bytes, { level: 9 }).length); };

// ---------- the painting: ETC2, every level one after another ----------
const PICTURE = [3072, 2464], LEVELS = 8; // about a phone's height; ETC2 takes an eighth of the memory plain pixels do
const packer = join(temp, 'etc2'); execFileSync('clang', ['-O3', join(here, 'tools/etc2.c'), '-o', packer]);
for (const name of ['sky', 'ground']) {
  const levels = [];
  for (let i = 0; i < LEVELS; i++) {
    const [w, h] = PICTURE.map((x) => Math.max(1, x >> i));
    const rgb = execFileSync('ffmpeg', ['-v', 'error', '-i', join(here, 'data', `${name}.jpg`), '-vf', `scale=${w}:${h}:flags=area`, '-f', 'rawvideo', '-pix_fmt', 'rgb24', '-'], { maxBuffer: 1 << 26 });
    levels.push(execFileSync(packer, [w, h].map(String), { input: rgb, maxBuffer: 1 << 26 }));
  }
  save(`${name}.etc2`, Buffer.concat(levels));
}

// ---------- the masks: the ground in front of the sky, the lit windows ----------
const mask = data('mask.bin'), pixels = mask.length / 4, two = Buffer.alloc(pixels * 2);
for (let i = 0; i < pixels; i++) { two[i * 2] = mask[i * 4]; two[i * 2 + 1] = mask[i * 4 + 3]; }
save('masks.rg8', two);

// ---------- the stars' halos: which star, how much it glows ----------
const GLOW = [512, 411], glow = Buffer.alloc(GLOW[0] * GLOW[1] * 2), step = (a, b, x) => { const t = clamp((x - a) / (b - a)); return t * t * (3 - 2 * t); };
for (let j = 0; j < GLOW[1]; j++) for (let i = 0; i < GLOW[0]; i++) {
  const x = (i + 0.5) / GLOW[0] * meta.aspect, y = (j + 0.5) / GLOW[1], k = (j * GLOW[0] + i) * 2; let best = 9;
  meta.stars.forEach((s, n) => { const r = Math.hypot(x - s.x, y - s.y) / s.r; if (r < best) { best = r; glow[k] = 255 * n / meta.stars.length; glow[k + 1] = 255 * step(1.25, 0.1, r); } });
}
save('glow.rg8', glow);

// ---------- the bristles: streaks along the stroke that change slowly on their way ----------
const BRISTLES = [128, 256], bristles = Buffer.alloc(BRISTLES[0] * BRISTLES[1]);
{
  const [w, h] = BRISTLES; let s = 5; const rnd = () => (s = (s * 1664525 + 1013904223) >>> 0) / 4294967296;
  const wave = (n) => { const a = Array.from({ length: n * 8 }, rnd); return (x, y) => { const q = (i, j) => a[((i % 8 + 8) % 8) * n + ((j % n) + n) % n], i = Math.floor(x), j = Math.floor(y), e = (t) => t * t * (3 - 2 * t), u = e(x - i), v = e(y - j); return (q(i, j) * (1 - u) + q(i + 1, j) * u) * (1 - v) + (q(i, j + 1) * (1 - u) + q(i + 1, j + 1) * u) * v; }; };
  const [a, b, c] = [wave(24), wave(64), wave(128)];
  for (let j = 0; j < h; j++) for (let i = 0; i < w; i++) bristles[j * w + i] = 255 * clamp((a(i / w * 8, j / h * 24) * 0.4 + b(i / w * 8, j / h * 64) * 0.38 + c(i / w * 8, j / h * 128) * 0.22 - 0.5) * 1.7 + 0.5);
}
save('bristles.r8', bristles);

// ---------- the strokes ----------
const { count, points, stroke: size } = meta, strokes = data('strokes.bin'), raw = data('paths.bin'), paths = new Uint16Array(raw.buffer, raw.byteOffset, raw.length / 2);
if (points !== 16 || size !== 12) throw new Error('The strokes are packed another way now');
const sky = meta.ranges.findIndex((r) => r.name === 'ground'), skyCount = meta.ranges[sky].start;
if (meta.ranges.some((r, i) => (r.name === 'ground') !== (i >= sky))) throw new Error('The sky is not all before the ground');
const byColumn = Buffer.alloc(strokes.length); for (let i = 0; i < count; i++) for (let j = 0; j < size; j++) byColumn[j * count + i] = strokes[i * size + j];
save('strokes.bin', byColumn); // one byte of every stroke, then the next one
// The lines: how far each point is from where the two before it point to, low bytes, then high ones. A point the shader never reads is just there.
const last = (i) => (strokes[i * size + 3] === 1 ? 2 : Math.max(Math.floor(Math.fround(strokes[i * size + 6] / 255) * 15 + 0.5), 1));
const line = Buffer.alloc(count * points * 4), half = line.length / 2; let k = 0;
for (let c = 0; c < points; c++) for (let axis = 0; axis < 2; axis++) for (let i = 0; i < count; i++) {
  const at = (j) => paths[(i * points + j) * 2 + axis], d = c > last(i) ? 0 : ((c === 0 ? at(0) : c === 1 ? at(1) - at(0) : at(c) - 2 * at(c - 1) + at(c - 2)) << 16) >> 16, z = ((d << 1) ^ (d >> 31)) & 0xffff;
  line[k] = z & 255; line[half + k] = z >> 8; k++;
}
save('lines.bin', line);

const moon = meta.stars.at(-1), round = (x) => +x.toFixed(6);
writeFileSync(join(to, 'painting.json'), `${JSON.stringify({
  aspect: round(meta.aspect), pictureWidth: PICTURE[0], pictureHeight: PICTURE[1], pictureLevels: LEVELS, maskWidth: meta.mask[0], maskHeight: meta.mask[1],
  glowWidth: GLOW[0], glowHeight: GLOW[1], bristlesWidth: BRISTLES[0], bristlesHeight: BRISTLES[1], strokes: count, skyStrokes: skyCount,
  moon: { x: round(moon.x), y: round(moon.y), radius: round(moon.r) }, cypress: { x: round(meta.sway.x), halfWidth: round(meta.sway.half), top: round(meta.sway.top), base: round(meta.sway.base) },
}, null, 2)}\n`);
rmSync(temp, { recursive: true });
console.log('all', ['sky.etc2', 'ground.etc2', 'masks.rg8', 'glow.rg8', 'bristles.r8', 'strokes.bin', 'lines.bin'].reduce((n, f) => n + statSync(join(to, f)).size, 0));
