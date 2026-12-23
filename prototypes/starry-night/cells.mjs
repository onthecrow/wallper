// What tells the painting's own strokes apart: every stroke drawn where it was painted, in their order, as a number of its own, with the
// edges stroke.frag.glsl gives it. The scan's look needs of the strokes only this.
const TURN = 6.2831853, f = Math.fround, fract = (x) => f(x - Math.floor(x)), clamp = (x, a, b) => Math.min(b, Math.max(a, x));

// common.glsl's, in the GPU's own precision: a number that isn't rounded as there is another one.
function hash(x, y) {
  let a = fract(f(x * f(0.1031))), b = fract(f(y * f(0.1030))), c = fract(f(x * f(0.0973)));
  const d = f(f(f(a * f(b + f(33.33))) + f(b * f(c + f(33.33)))) + f(c * f(a + f(33.33))));
  a = f(a + d); b = f(b + d); c = f(c + d);
  return fract(f(f(a + b) * c));
}

// Bristles: streaks along the stroke that change slowly on their way. Its edge follows them.
const BRISTLES = [128, 256];
function bristles() {
  const [w, h] = BRISTLES, all = Buffer.alloc(w * h); let s = 5; const rnd = () => (s = (s * 1664525 + 1013904223) >>> 0) / 4294967296;
  const wave = (n) => { const a = Array.from({ length: n * 8 }, rnd); return (x, y) => { const q = (i, j) => a[((i % 8 + 8) % 8) * n + ((j % n) + n) % n], i = Math.floor(x), j = Math.floor(y), e = (t) => t * t * (3 - 2 * t), u = e(x - i), v = e(y - j); return (q(i, j) * (1 - u) + q(i + 1, j) * u) * (1 - v) + (q(i, j + 1) * (1 - u) + q(i + 1, j + 1) * u) * v; }; };
  const [a, b, c] = [wave(24), wave(64), wave(128)];
  for (let j = 0; j < h; j++) for (let i = 0; i < w; i++) all[j * w + i] = 255 * clamp((a(i / w * 8, j / h * 24) * 0.4 + b(i / w * 8, j / h * 64) * 0.38 + c(i / w * 8, j / h * 128) * 0.22 - 0.5) * 1.7 + 0.5, 0, 1);
  return all;
}

// The bristles with their smaller levels, smoothed between places and levels, over again past the edges.
function streaks(bytes, [w, h]) {
  const levels = [{ w, h, at: Float32Array.from(bytes, (x) => x / 255) }];
  for (let l = levels[0]; l.w > 1 || l.h > 1; l = levels.at(-1)) {
    const w = Math.max(1, l.w >> 1), h = Math.max(1, l.h >> 1), at = new Float32Array(w * h), a = l.w > 1 ? 1 : 0, b = l.h > 1 ? 1 : 0;
    for (let y = 0; y < h; y++) for (let x = 0; x < w; x++) { const X = x << a, Y = (y << b) * l.w; at[y * w + x] = (l.at[Y + X] + l.at[Y + X + a] + l.at[Y + b * l.w + X] + l.at[Y + b * l.w + X + a]) / 4; }
    levels.push({ w, h, at });
  }
  const level = ({ w, h, at }, u, v) => {
    const x = u * w - 0.5, y = v * h - 0.5, i = Math.floor(x), j = Math.floor(y), s = x - i, t = y - j, on = (n, size) => ((n % size) + size) % size, i0 = on(i, w), i1 = on(i + 1, w), j0 = on(j, h) * w, j1 = on(j + 1, h) * w;
    return (at[j0 + i0] * (1 - s) + at[j0 + i1] * s) * (1 - t) + (at[j1 + i0] * (1 - s) + at[j1 + i1] * s) * t;
  };
  return (u, v, lod) => { const l = clamp(lod, 0, levels.length - 1), k = Math.min(Math.floor(l), levels.length - 2), b = l - k; return level(levels[k], u, v) * (1 - b) + (b > 0 ? level(levels[k + 1], u, v) * b : 0); };
}

// A byte a place each: the numbers of the sky's strokes, of the land's and of the cypress's, each going on behind the next, 128 where none is, and 255 where a star's stroke is.
export function cells({ count, points, stroke: size, aspect, mask: [w, h] }, skyCount, strokes, paths) {
  const [sky, land, cypress] = [0, 1, 2].map(() => Buffer.alloc(w * h, 128)), star = Buffer.alloc(w * h), streak = streaks(bristles(), BRISTLES);
  const X = new Float64Array(16), Y = new Float64Array(16), out = [0, 0, 0, 0];
  for (let i = 0; i < count; i++) {
    const at = (j) => strokes[i * size + j], kind = at(3), half = at(4) / 255 * 0.012, total = at(8) / 255 * 0.32, seed = at(11) / 255 * 7 + at(10) / 255;
    const point = (k) => [paths[(i * points + k) * 2] / 65535 * 2 - 0.25, paths[(i * points + k) * 2 + 1] / 65535 * 2 - 0.25];
    if (kind === 1) {
      const [mx, my] = point(1), [x, y] = point(0), far = Math.max(Math.hypot(x - mx, y - my), 0.002), long = Math.min(at(5) / 255 * total, far * 2);
      for (let v = 0; v < 16; v++) { const angle = Math.atan2(y - my, x - mx) + ((v >> 1) / 7 - 0.5) * long / far, r = far - ((v & 1) * 2 - 1) * half; X[v] = mx + Math.cos(angle) * r; Y[v] = my + Math.sin(angle) * r; }
    } else {
      const end = at(6) / 255, long = Math.min(at(5) / 255, end), home = clamp(at(7) / 255 - long / 2, 0, end - long), last = Math.max(Math.floor(end * 15 + 0.5), 1);
      for (let v = 0; v < 16; v++) {
        const s = clamp(home + (v >> 1) / 7 * long, 0, end) * 15, k = clamp(Math.floor(s), 0, last - 1), t = s - k, b = point(k), c = point(k + 1);
        const a = k > 0 ? point(k - 1) : [2 * b[0] - c[0], 2 * b[1] - c[1]], d = k + 1 < last ? point(k + 2) : [2 * c[0] - b[0], 2 * c[1] - b[1]];
        for (let n = 0; n < 2; n++) { const m = (c[n] - a[n]) / 2, e = (d[n] - b[n]) / 2, u = c[n] - b[n], p = 3 * u - 2 * m - e, q = m + e - 2 * u; out[n] = b[n] + t * (m + t * (p + t * q)); out[n + 2] = m + t * (2 * p + 3 * t * q); }
        const side = ((v & 1) * 2 - 1) * half / (Math.hypot(out[2], out[3]) + 1e-6); X[v] = out[0] - out[3] * side; Y[v] = out[1] + out[2] * side;
      }
    }
    for (let v = 0; v < 16; v++) { X[v] = X[v] / aspect * w - 0.5; Y[v] = Y[v] * h - 0.5; }
    const isSky = i < skyCount, number = Math.round(hash(i, 5) * 255), to = isSky ? sky : kind === 2 ? cypress : land;
    for (let v = 0; v < 14; v++) {
      const [ax, ay, bx, by, cx, cy] = [X[v], Y[v], X[v + 1], Y[v + 1], X[v + 2], Y[v + 2]], area = (bx - ax) * (cy - ay) - (cx - ax) * (by - ay);
      if (Math.abs(area) < 1e-9) continue;
      // How far along the stroke and across it a place is: even over a triangle.
      const k = [v >> 1, (v + 1) >> 1, (v + 2) >> 1].map((x) => x / 7), e = [v & 1, (v + 1) & 1, v & 1].map((x) => x * 2 - 1);
      const plane = (q) => { const x = ((q[1] - q[0]) * (cy - ay) - (q[2] - q[0]) * (by - ay)) / area, y = ((q[2] - q[0]) * (bx - ax) - (q[1] - q[0]) * (cx - ax)) / area; return [x, y, q[0] - x * ax - y * ay]; };
      const [kx, ky, k0] = plane(k), [ex, ey, e0] = plane(e), [bw, bh] = BRISTLES;
      const lod = Math.log2(Math.max(Math.hypot(kx * 0.22 * bw, ex * 0.16 * bh), Math.hypot(ky * 0.22 * bw, ey * 0.16 * bh)));
      const x1 = Math.min(w - 1, Math.floor(Math.max(ax, bx, cx))), y1 = Math.min(h - 1, Math.floor(Math.max(ay, by, cy)));
      for (let y = Math.max(0, Math.ceil(Math.min(ay, by, cy))); y <= y1; y++) for (let x = Math.max(0, Math.ceil(Math.min(ax, bx, cx))); x <= x1; x++) {
        const p = ((bx - x) * (cy - y) - (cx - x) * (by - y)) / area, q = ((cx - x) * (ay - y) - (ax - x) * (cy - y)) / area;
        if (p < 0 || q < 0 || p + q > 1) continue;
        const along = kx * x + ky * y + k0, across = ex * x + ey * y + e0, b = streak(along * 0.22 + seed, across * 0.16 + seed * 3.7, lod);
        if (Math.min(along * 7, (1 - along) * 4.5) - b * 0.9 < 0.1 || Math.abs(across) + (b - 0.5) * 0.3 > 0.9) continue;
        const j = y * w + x; to[j] = number; if (isSky) star[j] = kind === 1 ? 255 : 0;
      }
    }
  }
  return { sky, land, cypress, star };
}
