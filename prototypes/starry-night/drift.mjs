// Which way the sky's paint is carried when the scan itself is moved («Сдвиг скана»). The strokes have a sharper flow of their own (`prepare.mjs`):
// each of them goes along the painted ones and ends at a corner. The scan is moved as a whole, so what it needs is an even flow: one that bends
// and squeezes the paint as little as it can, comes together nowhere and is nowhere still. Which way it goes is the author's drawings (22.12.2026).
// Paint also goes under what stands before the sky, the stars, the cypress, the hills, and comes out from under it.

// Ways to go, in the drawing's pixels (`streams.mjs`); a stream is told what is written here and nothing else.
export const WAYS = {
  upper: [ // the dark sky, to the left; round the moon clockwise
    [[1470, 290], [1435, 245], [1340, 240], [1290, 262], [1214, 262], [1060, 245], [960, 215], [820, 190], [700, 175], [600, 150], [440, 147], [345, 145], [200, 140], [60, 110], [-60, 80]],
    [[1435, 245], [1395, 215], [1378, 160], [1350, 100], [1290, 45], [1200, 28], [1110, 32], [1000, 50], [895, 72], [760, 68], [590, 68], [510, 68], [386, 78], [326, 78], [200, 60], [-60, 30]],
    [[960, 215], [800, 200], [640, 225], [545, 265], [440, 320], [350, 330], [260, 312], [190, 280], [90, 200], [-60, 130]],
    [[2010, 380], [1940, 440], [1855, 485], [1780, 520], [1670, 520], [1600, 480], [1520, 400], [1470, 290], [1475, 190], [1505, 105], [1590, 50], [1704, 36], [1786, 44], [1855, 95], [1920, 150], [2000, 240]],
    [[1540, 30], [1640, 5], [1760, 5], [1870, 40]],
    [[1780, 520], [1675, 530], [1530, 532], [1430, 515], [1325, 488], [1270, 450], [1245, 400]], [[1890, 520], [1770, 565], [1700, 595], [1590, 600], [1520, 632]]],
  band: [[[-60, 350], [18, 400], [100, 465], [200, 505], [280, 512], [350, 505], [440, 468], [600, 390], [760, 310], [880, 300], [980, 345], [1050, 430], [1085, 520], [1070, 585], [1010, 595], [975, 560]]],
  light: [[[1990, 655], [1890, 660], [1750, 690], [1650, 760], [1550, 840], [1400, 885], [1180, 905], [900, 940], [630, 1008], [440, 1030], [290, 1028], [180, 1020], [60, 990], [-60, 960]]],
  lower: [
    [[-60, 720], [18, 745], [110, 785], [230, 805], [308, 806], [430, 806], [540, 806], [660, 800], [800, 812], [940, 832], [1060, 828], [1130, 780], [1190, 700], [1250, 685], [1295, 700], [1310, 740]],
    [[-60, 640], [110, 690], [240, 710], [400, 700], [480, 680], [560, 600], [620, 540], [690, 470], [780, 402], [880, 408], [950, 450], [968, 530]],
    [[430, 745], [510, 738], [590, 690], [650, 610], [700, 520]], [[430, 860], [540, 865], [660, 900], [800, 880]]],
  lobe: [ // out of the small swirl, to the left and up; over the top it goes on with the stream there
    [[1262, 770], [1280, 805], [1340, 820], [1390, 810], [1425, 750], [1420, 660], [1370, 615], [1280, 605], [1210, 620], [1100, 680], [1000, 708], [930, 700], [860, 650], [825, 580], [815, 510], [835, 465], [880, 450]],
    [[1000, 650], [930, 610], [880, 550], [862, 500], [880, 462]], [[900, 780], [820, 720], [765, 640], [745, 570], [765, 500], [815, 455]]],
};
// Where the painted strokes fall from one point, under the stream that goes over them. Carried up there they would run together, so they go on under
// that stream instead, side by side, and the point itself isn't seen: there is the paint of a little lower, where they are side by side already.
export const PEAKS = [{ x: 0.555, y: 0.284, stream: 'lobe', over: 'lower', near: 0.07, lower: [0.006, 0.042], wide: 0.062 }]; // in heights of the picture
const STREAMS = ['upper', 'light', 'lower', 'band', 'lobe']; // as `streams.mjs` numbers them
const clamp = (x, a = 0, b = 1) => Math.min(b, Math.max(a, x)), smooth = (a, b, x) => { const t = clamp((x - a) / (b - a)); return t * t * (3 - 2 * t); };

export function drift({ FW, FH, ASPECT, label, curves, uv, stars, jxx, jxy, jyy, blur, hidden, log = () => {} }) {
  const W = FW >> 1, H = FH >> 1, N = W * H, at = (x, y) => clamp(Math.round(y * 2 + 0.5), 0, FH - 1) * FW + clamp(Math.round(x * 2 + 0.5), 0, FW - 1), X = (x) => (x + 0.5) / W * ASPECT, Y = (y) => (y + 0.5) / H;
  const peakAt = (x, y) => PEAKS.find((c) => Math.hypot(x - c.x, y - c.y) < c.near);
  const outside = stars.filter((s) => !s.inMoon), moon = stars.find((s) => s.still), own = new Uint8Array(N); for (let i = 0; i < N; i++) own[i] = label[at(i % W, i / W | 0)];
  // The way each stream is told to go, here and there.
  const gx = new Float32Array(N), gy = new Float32Array(N), ways = STREAMS.map((n) => { const l = []; for (const w of WAYS[n]) { const p = uv('drawing', w).map(([u, v]) => [u * ASPECT, v]); for (let i = 0; i + 1 < p.length; i++) { const [a, b] = p[i], [c, d] = p[i + 1], far = Math.hypot(c - a, d - b) + 1e-9, n2 = Math.ceil(far / 0.01); for (let k = 0; k < n2; k++) { const t = (k + 0.5) / n2, m = 1 / n2 / 0.01; l.push(a + (c - a) * t, b + (d - b) * t, (c - a) * m, (d - b) * m); } } } return l; });
  for (let y = 0; y < H; y++) for (let x = 0; x < W; x++) {
    const i = y * W + x, l = ways[own[i]], px = X(x), py = Y(y); let a = 0, b = 0; for (let k = 0; k < l.length; k += 4) { const q = (l[k] - px) ** 2 + (l[k + 1] - py) ** 2 + 0.0003, w = 1 / (q * Math.sqrt(q)); a += l[k + 2] * w; b += l[k + 3] * w; }
    const m = Math.hypot(a, b) + 1e-9; gx[i] = a / m; gy[i] = b / m;
  }
  // The painted strokes, where they are clear and go about that way.
  const [xx, xy, yy] = [jxx, jxy, jyy].map((f) => blur(f, FW, FH, 9)), weight = new Float32Array(N), bx = new Float32Array(N), by = new Float32Array(N);
  for (let y = 0; y < H; y++) for (let x = 0; x < W; x++) {
    const i = y * W + x, j = at(x, y), th = 0.5 * Math.atan2(2 * xy[j], xx[j] - yy[j]) + Math.PI / 2; let tx = Math.cos(th), ty = Math.sin(th), d = tx * gx[i] + ty * gy[i]; if (d < 0) { tx = -tx; ty = -ty; d = -d; }
    const star = outside.some((s) => s !== moon && Math.hypot(X(x) - s.x, Y(y) - s.y) < s.r * 1.1), k = star || hidden[j] > 0.02 ? 0 : smooth(0.15, 0.5, Math.hypot(xx[j] - yy[j], 2 * xy[j]) / (xx[j] + yy[j] + 1e-5)) * smooth(0.5, 0.85, d);
    bx[i] = gx[i] * 0.006 + tx * k * 0.012; by[i] = gy[i] * 0.006 + ty * k * 0.012; weight[i] = 0.006 + 0.012 * k;
  }
  // Where two streams go by each other nothing is carried over: the border's own way is all that counts there.
  const right = new Uint8Array(N), below = new Uint8Array(N), edges = Object.values(curves).flatMap((c) => c.slice(1).map((p, i) => [(p[0] + c[i][0]) / 2, (p[1] + c[i][1]) / 2, p[0] - c[i][0], p[1] - c[i][1]])), rim = new Uint8Array(N);
  const parts = (i, j) => own[i] !== own[j] && gx[i] * gx[j] + gy[i] * gy[j] < -0.1, under = (i, j) => { const c = peakAt(X(i % W), Y(i / W | 0)); if (!c) return false; const p = STREAMS.indexOf(c.stream), q = STREAMS.indexOf(c.over); return own[i] === p && own[j] === q || own[i] === q && own[j] === p; }; // One goes under the other: nothing in common either, but it isn't turned aside.
  for (let y = 0; y < H; y++) for (let x = 0; x < W; x++) { const i = y * W + x; if (x + 1 < W) { const p = parts(i, i + 1), u = under(i, i + 1); right[i] = !p && !u; if (p && !u) rim[i] = rim[i + 1] = 1; } if (y + 1 < H) { const p = parts(i, i + W), u = under(i, i + W); below[i] = !p && !u; if (p && !u) rim[i] = rim[i + W] = 1; } }
  for (let y = 0; y < H; y++) for (let x = 0; x < W; x++) {
    const i = y * W + x; let near = 0; for (let b = -2; b <= 2; b++) for (let a = -2; a <= 2; a++) { const p = x + a, q = y + b; if (p >= 0 && q >= 0 && p < W && q < H && rim[q * W + p] && own[q * W + p] === own[i]) near = Math.max(near, Math.max(Math.abs(a), Math.abs(b)) < 2 ? 1 : 0.4); }
    if (!near) continue; let a = 0, b = 0, best = 1e9; for (const e of edges) { const q = (e[0] - X(x)) ** 2 + (e[1] - Y(y)) ** 2; if (q < best) best = q; const s = e[2] * gx[i] + e[3] * gy[i] < 0 ? -1 : 1, w = s / (q * q + 1e-9); a += e[2] * w; b += e[3] * w; }
    const m = Math.hypot(a, b) + 1e-12, w = 1.5 * near; bx[i] += a / m * w; by[i] += b / m * w; weight[i] += w;
  }
  // The evenest flow there is: as near to those as can be, its neighbours alike, and as much going out of every place as comes in.
  const EVEN = 1, SAME = 3, vx = new Float32Array(N), vy = new Float32Array(N), open = new Uint8Array(N);
  for (let y = 0; y < H - 1; y++) for (let x = 0; x < W - 1; x++) { const i = y * W + x; open[i] = right[i] && below[i] && right[i + W] && below[i + 1] ? 1 : 0; }
  const apply = (a, b, oa, ob) => {
    for (let i = 0; i < N; i++) { oa[i] = weight[i] * a[i]; ob[i] = weight[i] * b[i]; }
    for (let y = 0; y < H; y++) for (let x = 0; x < W; x++) {
      const i = y * W + x; if (right[i]) { const p = (a[i] - a[i + 1]) * EVEN, q = (b[i] - b[i + 1]) * EVEN; oa[i] += p; oa[i + 1] -= p; ob[i] += q; ob[i + 1] -= q; } if (below[i]) { const p = (a[i] - a[i + W]) * EVEN, q = (b[i] - b[i + W]) * EVEN; oa[i] += p; oa[i + W] -= p; ob[i] += q; ob[i + W] -= q; }
      if (open[i]) { const d = (a[i + 1] - a[i] + a[i + W + 1] - a[i + W] + b[i + W] - b[i] + b[i + W + 1] - b[i + 1]) * SAME / 4; oa[i + 1] += d; oa[i] -= d; oa[i + W + 1] += d; oa[i + W] -= d; ob[i + W] += d; ob[i] -= d; ob[i + W + 1] += d; ob[i + 1] -= d; }
    }
  };
  { // Conjugate gradients.
    const f = () => new Float64Array(N), a = f(), b = f(), ra = f(), rb = f(), pa = f(), pb = f(), qa = f(), qb = f(); for (let i = 0; i < N; i++) { a[i] = gx[i]; b[i] = gy[i]; } apply(a, b, qa, qb); let rr = 0;
    for (let i = 0; i < N; i++) { ra[i] = pa[i] = bx[i] - qa[i]; rb[i] = pb[i] = by[i] - qb[i]; rr += ra[i] ** 2 + rb[i] ** 2; } const first = rr;
    for (let t = 0; t < 900 && rr > first * 1e-9; t++) { apply(pa, pb, qa, qb); let pq = 0; for (let i = 0; i < N; i++) pq += pa[i] * qa[i] + pb[i] * qb[i]; const k = rr / pq; let next = 0; for (let i = 0; i < N; i++) { a[i] += k * pa[i]; b[i] += k * pb[i]; ra[i] -= k * qa[i]; rb[i] -= k * qb[i]; next += ra[i] ** 2 + rb[i] ** 2; } const g = next / rr; rr = next; for (let i = 0; i < N; i++) { pa[i] = ra[i] + g * pa[i]; pb[i] = rb[i] + g * pb[i]; } }
    for (let i = 0; i < N; i++) { vx[i] = a[i]; vy[i] = b[i]; }
  }
  log('drift solved');
  // It bends a little round the stars, but goes under them as well.
  for (const s of outside) if (s !== moon) { const far = s.r * 3.5; for (let y = 0; y < H; y++) for (let x = 0; x < W; x++) { const dx = X(x) - s.x, dy = Y(y) - s.y, r = Math.hypot(dx, dy) + 1e-6; if (r > far) continue; const i = y * W + x, k = 0.25 * Math.min(1, s.r ** 2 / (r * r)) * smooth(far, far * 0.6, r) * smooth(0, s.r * 0.5, r), o = (vx[i] * dx + vy[i] * dy) / r; vx[i] += k * (vx[i] - 2 * o * dx / r); vy[i] += k * (vy[i] - 2 * o * dy / r); } }
  for (let i = 0; i < N; i++) { const m = Math.hypot(vx[i], vy[i]) + 1e-6, s = 1.3 * m / (m + 0.3) / m; vx[i] *= s; vy[i] *= s; } // Slow only where it has to be.
  // What hides the sky, and the paint that comes out from under it: as far back outside along the way it goes as the place is inside, so that at the edge it goes on from what is seen.
  const of = (g, x, y) => { const p = clamp(x / ASPECT * W - 0.5, 0, W - 1.001), q = clamp(y * H - 0.5, 0, H - 1.001), i = p | 0, j = q | 0, a = p - i, b = q - j, o = j * W + i; return (g[o] * (1 - a) + g[o + 1] * a) * (1 - b) + (g[o + W] * (1 - a) + g[o + W + 1] * a) * b; };
  const covers = (x, y) => { const p = clamp(x / ASPECT * FW - 0.5, 0, FW - 1.001), q = clamp(y * FH - 0.5, 0, FH - 1.001), i = p | 0, j = q | 0, a = p - i, b = q - j, o = j * FW + i; let c = ((hidden[o] * (1 - a) + hidden[o + 1] * a) * (1 - b) + (hidden[o + FW] * (1 - a) + hidden[o + FW + 1] * a) * b - 0.04) * 0.02; for (const s of outside) if (s !== moon) c = Math.max(c, s.r * 1.03 - Math.hypot(x - s.x, y - s.y)); return c; }; // over 0: hidden; the moon turns the way the stream round it goes
  // One flow line, over a border where the streams go by or under each other too: it goes on the way it went.
  const walk = (x, y, step, n, see) => { let a = of(vx, x, y), b = of(vy, x, y); for (let k = 0; k < n; k++) { let c = of(vx, x + a * step / 2, y + b * step / 2), d = of(vy, x + a * step / 2, y + b * step / 2); const g = a * c + b * d < 0 ? -1 : 1, m = Math.hypot(c, d), t = smooth(0.1, 0.4, m) * smooth(0.1, 0.5, Math.abs(a * c + b * d) / (m * Math.hypot(a, b) + 1e-6)); c = a * (1 - t) + c * g * t; d = b * (1 - t) + d * g * t; const p = [x + c * step, y + d * step]; if (see && see(p, x, y, k)) break; [x, y] = p; a = c; b = d; } return [x, y]; };
  // Two for every place: for paint that comes to here from behind (it has to come out in front), and for paint that is still to go in. A star's is just across its edge.
  const from = new Float32Array(N * 4), depth = new Float32Array(N).fill(-1), STEP = 0.0025, across = (x, y) => { for (let t = 0; t < 5; t++) { const s = outside.find((q) => q !== moon && Math.hypot(x - q.x, y - q.y) < q.r * 1.03 - 1e-6); if (!s) return covers(x, y) > 0 ? null : [x, y]; const dx = x - s.x, dy = y - s.y, r = Math.hypot(dx, dy) + 1e-6, k = (2.06 * s.r - r) / r; x = s.x + dx * k; y = s.y + dy * k; } return null; };
  const out = (px, py, s) => {
    let edge = null, far = 0; walk(px, py, STEP * s, 64, ([a, b], u, v, k) => { if (covers(a, b) > 0) return false; let l = 0, h = 1; for (let t = 0; t < 7; t++) { const m = (l + h) / 2; if (covers(u + (a - u) * m, v + (b - v) * m) > 0) l = m; else h = m; } edge = [u + (a - u) * h, v + (b - v) * h]; far = k + h; return true; });
    if (!edge) return null; const line = [edge]; walk(edge[0], edge[1], STEP * s, Math.ceil(far) + 1, (p) => { if (covers(p[0], p[1]) > 0) return true; line.push(p); return false; });
    const n = line.length - 1; if (n < 2) return { at: edge }; const t = far % (2 * n), k = t < n ? t : 2 * n - t, i = Math.min(k | 0, n - 1), e = k - i; return { far, at: [0, 1].map((c) => line[i][c] * (1 - e) + line[i + 1][c] * e) }; // In a narrow gap it goes there and back.
  };
  for (let y = 0; y < H; y++) for (let x = 0; x < W; x++) {
    const px = X(x), py = Y(y), i = y * W + x, near = outside.find((q) => q !== moon && Math.abs(Math.hypot(px - q.x, py - q.y) - q.r * 1.03) < 0.009), peak = PEAKS.find((c) => Math.hypot(px - c.x, py - c.y) < c.wide * 2.4);
    if (near) depth[i] = clamp((near.r * 1.03 - Math.hypot(px - near.x, py - near.y)) / 0.009, -1, 1);
    if (peak) {
      const n = STREAMS.indexOf(peak.stream), u = clamp(px / ASPECT * FW | 0, 0, FW - 1), v = clamp(py * FH | 0, 0, FH - 1), mine = label[v * FW + u] === n; let far = 25; // how far the border is, in the field's places
      for (let b = -5; b <= 5; b++) for (let a = -5; a <= 5; a++) { const e = label[clamp(v + b, 0, FH - 1) * FW + clamp(u + a, 0, FW - 1)] === n; if (e !== mine) far = Math.min(far, a * a + b * b); }
      if (mine || far < 25) { const g = Math.exp(-(((px - peak.x) ** 2 + (py - peak.y) ** 2) / peak.wide ** 2)), [a, b] = peak.lower; depth[i] = (mine ? 1 : -1) * Math.sqrt(far) / 5; from.set([a * g, b * g, a * g, b * g], i * 4); continue; }
    }
    if (covers(px, py) <= 0) { if (near) { const dx = px - near.x, dy = py - near.y, r = Math.hypot(dx, dy) + 1e-6, k = 2 * (near.r * 1.03 - r) / r; from.set([dx * k, dy * k, dx * k, dy * k], i * 4); } continue; }
    if (!near) depth[i] = 1; const star = across(px, py), a = star ? { at: star } : out(px, py, 1), b = star ? a : out(px, py, -1);
    [a ?? b, b ?? a].forEach((e, k) => { if (e) { from[i * 4 + k * 2] = e.at[0] - px; from[i * 4 + k * 2 + 1] = e.at[1] - py; } });
  }
  log('drift: what is hidden');
  // Where the paint would be stretched on a long way, it goes a short one and is changed the more often: 0 to 1.
  const short = new Float32Array(N), E = 0.002, WAY = 0.046;
  for (let y = 0; y < H; y++) for (let x = 0; x < W; x++) {
    let most = 1; const px = X(x), py = Y(y), to = (a, b, g) => walk(a, b, WAY / 6 * g, 6), apart = (a, b, c, d) => of(vx, a, b) * of(vx, c, d) + of(vy, a, b) * of(vy, c, d) < 0; if (covers(px, py) > 0.004 || apart(px - E, py, px + E, py) || apart(px, py - E, px, py + E)) continue; // Streams that go by each other stretch nothing.
    for (const g of [-1, 1]) { const [a, b] = to(px + E, py, g), [c, d] = to(px - E, py, g), [e, f] = to(px, py + E, g), [u, v] = to(px, py - E, g), xx = (a - c) / 2 / E, xy = (b - d) / 2 / E, yx = (e - u) / 2 / E, yy = (f - v) / 2 / E, S = xx * xx + xy * xy + yx * yx + yy * yy, det = Math.abs(xx * yy - xy * yx), big = Math.sqrt((S + Math.sqrt(Math.max(0, S * S - 4 * det * det))) / 2); most = Math.max(most, big, big / (det + 0.05)); }
    short[y * W + x] = smooth(1.5, 2.2, most);
  }
  { let m = short; for (let t = 0; t < 2; t++) { const n = new Float32Array(N); for (let y = 0; y < H; y++) for (let x = 0; x < W; x++) { let v = 0; for (let b = -1; b <= 1; b++) for (let a = -1; a <= 1; a++) v = Math.max(v, m[clamp(y + b, 0, H - 1) * W + clamp(x + a, 0, W - 1)]); n[y * W + x] = v; } m = n; } short.set(blur(m, W, H, 3)); }
  log('drift: how far');
  // The way xy (speed 1 is the strokes' own), how short, how deep under something (-1 to 1, over 0 is hidden; it goes on evenly over a star's edge, and so does what follows, so that the edge is as fine as the screen), where a hidden place has its paint from: coming, going.
  const data = new Int16Array(N * 8); for (let i = 0; i < N; i++) [vx[i] / 2, vy[i] / 2, short[i], depth[i] / 2, ...from.subarray(i * 4, i * 4 + 4).map((v) => v * 2)].forEach((v, c) => { data[i * 8 + c] = Math.round(clamp(v, -1, 1) * 32767); });
  return { W, H, data, vx, vy, short, from };
}
