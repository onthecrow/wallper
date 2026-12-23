// Which way the sky's paint is carried when the scan itself is moved («Сдвиг скана»). The strokes have a sharper flow of their own (`prepare.mjs`):
// each of them goes along the painted ones and ends at a corner. The scan is moved as a whole, so what it needs is an even flow: one that bends
// and squeezes the paint as little as it can and is nowhere still, along the painted strokes. Which way it goes is the author's drawings (22.12.2026):
// the great wave and both swirls are one stream, down into the big swirl, back up along its left side, over the top to the left, down, and under it
// all to the right into the small swirl. What lies below goes the other way, out of the middle of both swirls to the left, and the light
// band over the hills to the right again. Paint also goes under what stands before the sky, the stars, the cypress, the hills, and comes out from under it.

// Ways to go, in heights of the picture; a stream is told what is written here and nothing else.
export const WAYS = {
  upper: [ // the dark sky, to the left; round the moon clockwise
    [[0.975, 0.182], [0.951, 0.151], [0.886, 0.148], [0.852, 0.163], [0.8, 0.163], [0.695, 0.151], [0.627, 0.131], [0.532, 0.114], [0.45, 0.103], [0.382, 0.086], [0.273, 0.084], [0.208, 0.083], [0.109, 0.079], [0.014, 0.059], [-0.068, 0.039]],
    [[0.951, 0.17], [0.93, 0.157], [0.9, 0.14], [0.87, 0.12], [0.845, 0.109], [0.815, 0.1], [0.77, 0.085], [0.72, 0.06], [0.654, 0.026], [0.583, 0.033], [0.491, 0.03], [0.375, 0.03], [0.321, 0.03], [0.236, 0.037], [0.195, 0.037], [0.109, 0.025], [-0.068, 0.004]],
    [[0.86, -0.004], [0.83, 0.007], [0.79, 0.01], [0.76, 0.007], [0.72, 0.01], [0.654, 0.018]],
    [[0.627, 0.131], [0.518, 0.12], [0.409, 0.137], [0.345, 0.165], [0.273, 0.202], [0.212, 0.209], [0.15, 0.197], [0.103, 0.175], [0.035, 0.12], [-0.068, 0.073]],
    [[1.343, 0.243], [1.295, 0.284], [1.237, 0.315], [1.186, 0.338], [1.111, 0.338], [1.063, 0.311], [1.009, 0.257], [0.975, 0.182], [0.978, 0.114], [0.999, 0.056], [1.056, 0.018], [1.134, 0.009], [1.19, 0.014], [1.237, 0.049], [1.281, 0.086], [1.336, 0.148]],
    [[1.022, 0.005], [1.091, -0.013], [1.172, -0.013], [1.247, 0.011]],
    [[1.186, 0.338], [1.114, 0.345], [1.016, 0.347], [0.947, 0.335], [0.876, 0.317], [0.838, 0.291], [0.821, 0.257]], [[1.261, 0.338], [1.179, 0.369], [1.131, 0.39], [1.056, 0.393], [1.009, 0.415]]],
  aside: [ // between the last star and the moon, up and to the right as the strokes lie
    [[0.826, 0.1], [0.84, 0.08], [0.862, 0.056], [0.888, 0.032], [0.908, 0.01], [0.92, -0.01]], [[0.898, 0.13], [0.902, 0.105], [0.918, 0.065], [0.94, 0.028], [0.96, 0], [0.97, -0.01]],
    [[0.935, 0.155], [0.94, 0.115], [0.955, 0.075], [0.98, 0.035], [1.01, 0.003], [1.02, -0.01]], [[0.815, 0.037], [0.845, 0.022], [0.88, 0.004], [0.9, -0.01]]],
  band: [ // the great wave; at the big swirl's bottom it turns back to the left
    [[-0.068, 0.223], [-0.015, 0.257], [0.041, 0.301], [0.109, 0.328], [0.164, 0.333], [0.212, 0.328], [0.273, 0.303], [0.382, 0.25], [0.436, 0.205], [0.51, 0.187], [0.586, 0.183], [0.65, 0.193], [0.695, 0.22], [0.715, 0.27], [0.71, 0.335], [0.69, 0.368], [0.655, 0.383], [0.628, 0.374], [0.61, 0.355]],
    [[0.7, 0.18], [0.752, 0.215], [0.785, 0.265], [0.795, 0.32], [0.783, 0.362], [0.74, 0.392], [0.69, 0.405], [0.645, 0.4], [0.618, 0.378], [0.604, 0.352]]],
  rise: [ // back up along the big swirl's left side
    [[0.785, 0.385], [0.75, 0.403], [0.7, 0.42], [0.65, 0.422], [0.615, 0.405], [0.592, 0.378], [0.575, 0.345], [0.565, 0.322], [0.553, 0.312], [0.54, 0.317]], [[0.655, 0.41], [0.618, 0.382], [0.6, 0.345], [0.582, 0.315], [0.565, 0.3], [0.547, 0.297], [0.525, 0.302]]],
  lobe: [ // over the top to the left, down and round into the small swirl
    [[0.56, 0.297], [0.54, 0.297], [0.522, 0.308], [0.512, 0.335], [0.514, 0.365], [0.527, 0.407], [0.555, 0.445], [0.6, 0.463], [0.65, 0.463], [0.689, 0.45], [0.753, 0.42], [0.823, 0.394], [0.88, 0.394], [0.922, 0.433], [0.932, 0.477], [0.906, 0.522], [0.874, 0.535], [0.842, 0.525], [0.819, 0.49], [0.822, 0.47], [0.838, 0.464]],
    [[0.55, 0.29], [0.51, 0.3], [0.48, 0.33], [0.466, 0.37], [0.472, 0.42], [0.5, 0.47], [0.545, 0.508], [0.61, 0.525], [0.67, 0.513], [0.725, 0.478], [0.77, 0.443], [0.82, 0.417], [0.865, 0.413], [0.9, 0.442], [0.908, 0.48], [0.89, 0.512], [0.862, 0.522]],
    [[0.553, 0.312], [0.543, 0.322], [0.538, 0.345], [0.545, 0.38], [0.565, 0.415], [0.6, 0.443], [0.65, 0.45], [0.7, 0.44], [0.75, 0.412], [0.8, 0.385], [0.85, 0.37], [0.91, 0.382], [0.955, 0.425], [0.967, 0.475], [0.945, 0.522], [0.9, 0.55], [0.855, 0.547], [0.815, 0.52], [0.803, 0.49]]],
  lower: [ // under it, to the left: out of the small swirl, and out of the big one over the left half as an arch; past the big star and the cypress
    [[0.842, 0.472], [0.84, 0.49], [0.852, 0.508], [0.872, 0.506], [0.882, 0.48], [0.862, 0.452], [0.825, 0.445], [0.784, 0.461], [0.743, 0.516], [0.695, 0.548], [0.614, 0.551], [0.518, 0.537], [0.423, 0.529], [0.341, 0.533], [0.266, 0.533], [0.183, 0.533], [0.13, 0.533], [0.048, 0.519], [-0.015, 0.492], [-0.068, 0.475]],
    [[0.65, 0.35], [0.643, 0.335], [0.636, 0.314], [0.622, 0.293], [0.6, 0.275], [0.56, 0.258], [0.505, 0.262], [0.443, 0.304], [0.396, 0.352], [0.355, 0.393], [0.3, 0.447], [0.246, 0.461], [0.137, 0.468], [0.048, 0.454], [-0.068, 0.42]],
    [[0.624, 0.36], [0.62, 0.344], [0.614, 0.325], [0.603, 0.305], [0.585, 0.287], [0.555, 0.273], [0.52, 0.275], [0.488, 0.297]],
    [[0.852, 0.55], [0.836, 0.544], [0.818, 0.537], [0.798, 0.535], [0.77, 0.541], [0.735, 0.55]], [[0.81, 0.455], [0.797, 0.468], [0.788, 0.485], [0.775, 0.503], [0.755, 0.52], [0.725, 0.535]],
    [[0.606, 0.357], [0.602, 0.341], [0.592, 0.319], [0.577, 0.298], [0.555, 0.284]], [[0.45, 0.338], [0.416, 0.4], [0.375, 0.454], [0.321, 0.487], [0.266, 0.492]], [[0.518, 0.584], [0.423, 0.597], [0.341, 0.573], [0.266, 0.57]]],
  light: [ // the light band over the hills, to the right and up
    [[-0.068, 0.638], [0.014, 0.659], [0.082, 0.679], [0.158, 0.685], [0.26, 0.686], [0.389, 0.671], [0.573, 0.625], [0.764, 0.601], [0.914, 0.587], [1.016, 0.557], [1.084, 0.502], [1.152, 0.454], [1.247, 0.434], [1.317, 0.43]]],
};
// Where a stream (`streams.mjs`) has a part that goes a way of its own: the part's name, and round it a line; only what is of that stream inside it.
export const PARTS = [
  { name: 'rise', of: 'lobe', area: [[0.8, 0.373], [0.765, 0.398], [0.73, 0.42], [0.69, 0.436], [0.65, 0.437], [0.615, 0.428], [0.585, 0.407], [0.565, 0.38], [0.556, 0.355], [0.552, 0.332], [0.552, 0.28], [0.66, 0.28], [0.8, 0.34]], edge: 9 }, // the first so many of its points: a border like the others
  { name: 'aside', of: 'upper', area: [[0.89, -0.01], [0.87, 0.001], [0.848, 0.011], [0.828, 0.021], [0.805, 0.031], [0.822, 0.1], [0.834, 0.1035], [0.849, 0.106], [0.868, 0.11], [0.885, 0.119], [0.901, 0.131], [0.916, 0.143], [0.93, 0.153], [0.955, 0.16], [0.975, 0.13], [0.99, 0.08], [1.03, 0.03], [1.06, -0.01]], edge: 0 },
];
// Where a stream comes out from under another, not along the border but across it.
export const SOURCES = [{ part: 'aside', line: [[0.822, 0.1], [0.834, 0.1035], [0.849, 0.106], [0.868, 0.11], [0.885, 0.119], [0.901, 0.131], [0.916, 0.143], [0.93, 0.153]] }, { part: 'aside', line: [[0.89, -0.01], [0.87, 0.001], [0.848, 0.011], [0.828, 0.021], [0.805, 0.031]] }];
export const NAMES = ['upper', 'light', 'lower', 'band', 'lobe', 'rise', 'aside']; // the first five as `streams.mjs` numbers them
const inside = (l, x, y) => { let c = false; for (let i = 0, k = l.length - 1; i < l.length; k = i++) { const [a, b] = l[i], [d, e] = l[k]; if (b > y !== e > y && x < (d - a) * (y - b) / (e - b) + a) c = !c; } return c; };
// The stream or the part of one a place is in, of [stream] by the borders alone.
export const partOf = (stream, x, y) => { let n = stream; for (const p of PARTS) if (n === NAMES.indexOf(p.of) && inside(p.area, x, y)) n = NAMES.indexOf(p.name); return n; };
const clamp = (x, a = 0, b = 1) => Math.min(b, Math.max(a, x)), smooth = (a, b, x) => { const t = clamp((x - a) / (b - a)); return t * t * (3 - 2 * t); };

// Every line that parts two streams, those of the parts too.
export const borders = (curves) => [...Object.values(curves), ...PARTS.map((p) => p.area.slice(0, p.edge)).filter((l) => l.length)];

export function drift({ FW, FH, ASPECT, label, curves, stars, jxx, jxy, jyy, blur, hidden, log = () => {} }) {
  const W = FW >> 1, H = FH >> 1, N = W * H, at = (x, y) => clamp(Math.round(y * 2 + 0.5), 0, FH - 1) * FW + clamp(Math.round(x * 2 + 0.5), 0, FW - 1), X = (x) => (x + 0.5) / W * ASPECT, Y = (y) => (y + 0.5) / H;
  // How far a place is from a line, over 0 on its left going along it, and the line's nearest point; nothing where that is an end of it.
  const beside = (l, x, y) => { let best = null; for (let i = 0; i + 1 < l.length; i++) { const [a, b] = l[i], dx = l[i + 1][0] - a, dy = l[i + 1][1] - b, n = dx * dx + dy * dy, t = ((x - a) * dx + (y - b) * dy) / n, k = clamp(t), u = a + dx * k, v = b + dy * k, far = Math.hypot(x - u, y - v); if (!best || far < best.far) best = { far, at: [u, v], side: Math.sign(dx * (y - b) - dy * (x - a)) || 1, end: i === 0 && t < 0 || i === l.length - 2 && t > 1 }; } return best.end ? null : best; };
  const outside = stars.filter((s) => !s.inMoon), moon = stars.find((s) => s.still), own = new Uint8Array(N); for (let i = 0; i < N; i++) own[i] = partOf(label[at(i % W, i / W | 0)], X(i % W), Y(i / W | 0));
  // The way each stream is told to go, here and there.
  const gx = new Float32Array(N), gy = new Float32Array(N), ways = NAMES.map((n) => { const l = []; for (const w of WAYS[n]) { const p = w; for (let i = 0; i + 1 < p.length; i++) { const [a, b] = p[i], [c, d] = p[i + 1], far = Math.hypot(c - a, d - b) + 1e-9, n2 = Math.ceil(far / 0.01); for (let k = 0; k < n2; k++) { const t = (k + 0.5) / n2, m = 1 / n2 / 0.01; l.push(a + (c - a) * t, b + (d - b) * t, (c - a) * m, (d - b) * m); } } } return l; });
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
  const right = new Uint8Array(N), below = new Uint8Array(N), edges = borders(curves).flatMap((c) => c.slice(1).map((p, i) => [(p[0] + c[i][0]) / 2, (p[1] + c[i][1]) / 2, p[0] - c[i][0], p[1] - c[i][1]])), rim = new Uint8Array(N);
  const parts = (i, j) => own[i] !== own[j] && gx[i] * gx[j] + gy[i] * gy[j] < -0.1, source = (i, j) => own[i] !== own[j] && SOURCES.some((s) => (own[i] === NAMES.indexOf(s.part) || own[j] === NAMES.indexOf(s.part)) && (beside(s.line, X(i % W), Y(i / W | 0))?.far ?? 1) < 0.006); // There one goes under the other: nothing in common either, but it isn't turned aside.
  for (let y = 0; y < H; y++) for (let x = 0; x < W; x++) { const i = y * W + x; if (x + 1 < W) { const p = parts(i, i + 1), u = source(i, i + 1); right[i] = !p && !u; if (p && !u) rim[i] = rim[i + 1] = 1; } if (y + 1 < H) { const p = parts(i, i + W), u = source(i, i + W); below[i] = !p && !u; if (p && !u) rim[i] = rim[i + W] = 1; } }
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
  const from = new Float32Array(N * 4), depth = new Float32Array(N).fill(-1), STEP = 0.0025, REACH = 0.06, side = new Float32Array(N), across = (x, y) => { for (let t = 0; t < 5; t++) { const s = outside.find((q) => q !== moon && Math.hypot(x - q.x, y - q.y) < q.r * 1.03 - 1e-6); if (!s) return covers(x, y) > 0 ? null : [x, y]; const dx = x - s.x, dy = y - s.y, r = Math.hypot(dx, dy) + 1e-6, k = (2.06 * s.r - r) / r; x = s.x + dx * k; y = s.y + dy * k; } return null; };
  const out = (px, py, s) => {
    let edge = null, far = 0; walk(px, py, STEP * s, 64, ([a, b], u, v, k) => { if (covers(a, b) > 0) return false; let l = 0, h = 1; for (let t = 0; t < 7; t++) { const m = (l + h) / 2; if (covers(u + (a - u) * m, v + (b - v) * m) > 0) l = m; else h = m; } edge = [u + (a - u) * h, v + (b - v) * h]; far = k + h; return true; });
    if (!edge) return null; const line = [edge]; walk(edge[0], edge[1], STEP * s, Math.ceil(far) + 1, (p) => { if (covers(p[0], p[1]) > 0) return true; line.push(p); return false; });
    const n = line.length - 1; if (n < 2) return { at: edge }; const t = far % (2 * n), k = t < n ? t : 2 * n - t, i = Math.min(k | 0, n - 1), e = k - i; return { far, at: [0, 1].map((c) => line[i][c] * (1 - e) + line[i + 1][c] * e) }; // In a narrow gap it goes there and back.
  };
  for (let y = 0; y < H; y++) for (let x = 0; x < W; x++) {
    const px = X(x), py = Y(y), i = y * W + x, near = outside.find((q) => q !== moon && Math.abs(Math.hypot(px - q.x, py - q.y) - q.r * 1.03) < 0.009);
    if (near) depth[i] = clamp((near.r * 1.03 - Math.hypot(px - near.x, py - near.y)) / 0.009, -1, 1);
    if (covers(px, py) <= 0) {
      if (near) { const dx = px - near.x, dy = py - near.y, r = Math.hypot(dx, dy) + 1e-6, k = 2 * (near.r * 1.03 - r) / r; from.set([dx * k, dy * k, dx * k, dy * k], i * 4); }
      for (const s of SOURCES) { // Near where one comes out from under another: on which side it is, and what those of the other side find here.
        const n = beside(s.line, px, py); if (!n || n.far > REACH) continue; side[i] = n.side * n.far / REACH; if (near) continue;
        const ax = (n.at[0] - px) / (n.far + 1e-9), ay = (n.at[1] - py) / (n.far + 1e-9), e = 0.004, vx1 = of(vx, n.at[0] + ax * e, n.at[1] + ay * e), vy1 = of(vy, n.at[0] + ax * e, n.at[1] + ay * e), m = Math.hypot(vx1, vy1) + 1e-6, over = (vx1 * ax + vy1 * ay) / m, back = [2 * ax * n.far, 2 * ay * n.far]; let a = back, b = back;
        if (Math.abs(over) > 0.25) { const t = n.far / Math.abs(over), g = Math.sign(over), at = [px + vx1 / m * t * g, py + vy1 / m * t * g], to = walk(at[0], at[1], STEP * g, Math.round(t / STEP)), way = [to[0] - px, to[1] - py]; if (over > 0) a = way; else b = way; }
        from.set([...a, ...b], i * 4);
      }
      continue;
    }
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
  // The way xy (speed 1 is the strokes' own), how short, how deep under something (-1 to 1, over 0 is hidden; it goes on evenly over a star's edge, and so does what follows, so that the edge is as fine as the screen), where a hidden place has its paint from: coming, going. After them all: on which side of a source every place is.
  const data = new Int16Array(N * 9); for (let i = 0; i < N; i++) data[N * 8 + i] = Math.round(side[i] * 32767); for (let i = 0; i < N; i++) [vx[i] / 2, vy[i] / 2, short[i], depth[i] / 2, ...from.subarray(i * 4, i * 4 + 4).map((v) => v * 2)].forEach((v, c) => { data[i * 8 + c] = Math.round(clamp(v, -1, 1) * 32767); });
  return { W, H, data, vx, vy, short, from, own, gx, gy, parts, source }; // and for the strokes: the stream of every place and the way it was told to go, where two part, where one comes from under another
}
