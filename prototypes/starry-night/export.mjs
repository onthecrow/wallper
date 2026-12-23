// Packs what prepare.mjs made for the app: node export.mjs (about 20 s; needs ffmpeg and a C compiler, CC or clang).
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
const packer = join(temp, 'etc2'); execFileSync(process.env.CC ?? 'clang', ['-O3', join(here, 'tools/etc2.c'), '-o', packer]);
for (const name of ['sky', 'layers']) {
  const levels = [];
  for (let i = 0; i < LEVELS; i++) {
    const [w, h] = PICTURE.map((x) => Math.max(1, x >> i));
    const rgb = execFileSync('ffmpeg', ['-v', 'error', '-i', join(here, 'data', `${name}.jpg`), '-vf', `scale=${w}:${h}:flags=area`, '-f', 'rawvideo', '-pix_fmt', 'rgb24', '-'], { maxBuffer: 1 << 26 });
    levels.push(execFileSync(packer, [w, h].map(String), { input: rgb, maxBuffer: 1 << 26 }));
  }
  save(`${name}.etc2`, Buffer.concat(levels));
}

// ---------- the masks: the land in front of the sky, the lit windows ----------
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

// ---------- the scan's own flow, and what tells its strokes apart ----------
// Kept as how far each number is from the one before it, low bytes, then high ones, a kind of number after another: that packs smaller.
const planes = (count, row, get) => {
  const low = Buffer.alloc(count), high = Buffer.alloc(count);
  for (let i = 0; i < count; i++) { const d = ((get(i) - (i % row ? get(i - 1) : i ? get(i - row) : 0)) << 16) >> 16, z = ((d << 1) ^ (d >> 31)) & 0xffff; low[i] = z & 255; high[i] = z >> 8; }
  return [low, high];
};
const DRIFT = meta.field.map((x) => x >> 1), places = DRIFT[0] * DRIFT[1], driftRaw = data('drift.bin'), flow = new Int16Array(driftRaw.buffer.slice(driftRaw.byteOffset, driftRaw.byteOffset + driftRaw.length)), PART = 8; // an eighth of what drift.mjs gives: finer than the GPU keeps it
if (flow.length !== places * 9) throw new Error('The flow is packed another way now');
save('drift.bin', Buffer.concat(Array.from({ length: 9 }, (_, c) => planes(places, DRIFT[0], (i) => Math.round((c < 8 ? flow[i * 8 + c] : flow[places * 8 + i]) / PART))).flat()));

// Which way the stars' strokes go (xy), in and near them only, and those of the layers (zw); the land's trees, how much of a star's halo it is.
const field = data('field.bin'), [fw, fh] = meta.field, [mw, mh] = meta.mask, all = fw * fh, STILL = 127;
const nearStar = new Uint8Array(all), kinds = Buffer.alloc(all * 2);
for (let y = 0; y < fh; y++) for (let x = 0; x < fw; x++) {
  const i = y * fw + x, px = (x + 0.5) / fw * meta.aspect, py = (y + 0.5) / fh; let best = 9;
  for (const s of meta.stars) { const far = Math.hypot(px - s.x, py - s.y), r = far / s.r; if (far < s.r + 0.03) nearStar[i] = 1; if (r < best) { best = r; kinds[i * 2 + 1] = 255 * (s.still ? step(0.86, 0.72, r) : step(1.1, 0.9, r)); } }
  let trees = 0; for (const [a, b] of [[0, 0], [1, 0], [0, 1], [1, 1]]) trees += mask[(Math.min(mh - 1, y * 2 + b) * mw + Math.min(mw - 1, x * 2 + a)) * 4 + 1]; kinds[i * 2] = trees / 4;
}
save('field.bin', Buffer.concat([0, 1, 2, 3].map((c) => { const at = (i) => (c > 1 || nearStar[i] ? field[i * 4 + c] : STILL), o = Buffer.alloc(all); for (let i = 0; i < all; i++) o[i] = at(i) - (i % fw ? at(i - 1) : 0); return o; })));
save('kinds.rg8', kinds);

// ---------- which of the painting's strokes a place belongs to, and where the cypress and the village are ----------
// Some rows at a time, so that the app needn't hold all of it at once: the sky's numbers of them, the layers', how much of the cypress is there, whether a star's stroke is or, on the land, how much of the village.
// A file for each piece the app reads: it would have to unpack all that comes before one in the same file.
const cells = data('cells.bin'), CELL_ROWS = 822, some = [];
for (let y = 0; y < mh; y += CELL_ROWS) for (let c = 0; c < 4; c++) { const rows = Math.min(CELL_ROWS, mh - y), o = Buffer.alloc(rows * mw); for (let i = 0; i < o.length; i++) o[i] = cells[(y * mw + i) * 4 + c]; (some[y / CELL_ROWS] ??= []).push(o); }
some.forEach((columns, i) => save(`cells-${i}.bin`, Buffer.concat(columns)));

const moon = meta.stars.at(-1), round = (x) => +x.toFixed(6);
writeFileSync(join(to, 'painting.json'), `${JSON.stringify({
  aspect: round(meta.aspect), pictureWidth: PICTURE[0], pictureHeight: PICTURE[1], pictureLevels: LEVELS, maskWidth: meta.mask[0], maskHeight: meta.mask[1],
  glowWidth: GLOW[0], glowHeight: GLOW[1], fieldWidth: fw, fieldHeight: fh, driftWidth: DRIFT[0], driftHeight: DRIFT[1], cellRows: CELL_ROWS,
  moon: { x: round(moon.x), y: round(moon.y), radius: round(moon.r) }, cypress: { x: round(meta.sway.x), halfWidth: round(meta.sway.half), top: round(meta.sway.top), base: round(meta.sway.base) },
}, null, 2)}\n`);
rmSync(temp, { recursive: true });
console.log('all', ['sky.etc2', 'layers.etc2', 'masks.rg8', 'glow.rg8', 'drift.bin', 'field.bin', 'kinds.rg8', ...some.map((_, i) => `cells-${i}.bin`)].reduce((n, f) => n + statSync(join(to, f)).size, 0));
