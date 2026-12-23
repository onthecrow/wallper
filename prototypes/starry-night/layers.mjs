// What stands before the sky is three layers, each painted on past its edge, so that one moves over the other: the cypress before all, the
// village, which stands still, and the land with its hills and trees, which goes on beneath both. They are in the painting's two pictures,
// where there is room. In `layers`: the cypress in its own place, and so is the land right of MIDDLE; left of it the land lies ASIDE, where the
// painting has the sky. In `sky`: the village, in its own place, but for the steeple, which has the sky behind it: that is in `layers`, APART.
export const W = 4096, H = 3286, MIDDLE = 2048, ASIDE = [1792, -2134]; // pixels of prepare.mjs's picture; scan.frag has the same as parts of it
export const STEEPLE = 2612, APART = [0, -700]; // over this line the village is its steeple only; how far off that lies
const PAST = 60, BENEATH = 90, MARGIN = 80; // how far the cypress and the village go on past their edges, the land beneath the cypress, the land's piece past MIDDLE and the picture's edges
const ROCKS = 64; // how far the land goes on beneath the village, which doesn't move
const CLEAR = 1930; // Left of it nothing of the land is in its own place.
export const CYPRESS = 1, LAND = 2, LAND_ASIDE = 3, VILLAGE = 4; // 0: nobody's

// How far the nearest of the pixels in `is` lies, for every pixel: two sweeps, each row there and back.
function nearest(is, w, h) {
  const FAR = 9999, dx = new Int16Array(w * h).fill(FAR), dy = new Int16Array(w * h).fill(FAR);
  for (let i = 0; i < w * h; i++) if (is[i]) dx[i] = dy[i] = 0;
  const look = (i, j, x, y) => { if (dx[j] === FAR) return; const a = dx[j] + x, b = dy[j] + y; if (a * a + b * b < dx[i] * dx[i] + dy[i] * dy[i]) { dx[i] = a; dy[i] = b; } };
  const sweep = (y, s) => {
    for (let x = 0; x < w; x++) { const i = y * w + x, j = i - s * w; if (y - s >= 0 && y - s < h) { look(i, j, 0, -s); if (x) look(i, j - 1, -1, -s); if (x < w - 1) look(i, j + 1, 1, -s); } if (x) look(i, i - 1, -1, 0); }
    for (let x = w - 2; x >= 0; x--) { const i = y * w + x; look(i, i + 1, 1, 0); }
  };
  for (let y = 0; y < h; y++) sweep(y, 1);
  for (let y = h - 1; y >= 0; y--) sweep(y, -1);
  return (i) => [dx[i], dy[i]];
}

/**
 * For every pixel of the picture of the layers: whose it is, and the pixel of the scan it has its paint from (-1: none, too deep to be seen);
 * and `inSky`, the same for the village in the picture of the sky (-1: the sky's own paint stays).
 * Past an edge a layer has its own paint from as far on this side of it, as in a mirror: the land along its strokes, `way` says how they go.
 * `cypress` and `village` are how much each pixel is theirs.
 */
export function layers(cypress, village, way) {
  const n = W * H, whose = new Uint8Array(n), from = new Int32Array(n).fill(-1), inSky = new Int32Array(n).fill(-1);
  const is = (f) => { const m = new Uint8Array(n); for (let i = 0; i < n; i++) m[i] = f(i) ? 1 : 0; return m; }, off = ([dx, dy]) => Math.hypot(dx, dy);
  const toCypress = nearest(is((i) => cypress[i] > 0.5), W, H), offCypress = nearest(is((i) => cypress[i] <= 0.5), W, H);
  const toVillage = nearest(is((i) => village[i] > 0.5), W, H), offVillage = nearest(is((i) => village[i] <= 0.5), W, H);
  // Not the few pixels of an edge itself, where the paint of both is mixed; and the land's strokes end a little before it, on bare canvas.
  const pure = { [CYPRESS]: is((i) => off(offCypress(i)) > 4), [VILLAGE]: is((i) => off(offVillage(i)) > 4 && off(toCypress(i)) > 12), [LAND]: is((i) => off(toCypress(i)) > 12 && off(toVillage(i)) > 12) };
  const near = Object.fromEntries(Object.entries(pure).map(([k, m]) => [k, nearest(m, W, H)]));
  const source = (kind, x, y, far) => { // of the paint of one of them at x, y
    const i = y * W + x, own = pure[kind]; if (own[i]) return i;
    let [dx, dy] = near[kind](i); const least = Math.hypot(dx, dy); if (least > far) return -1;
    if (kind === LAND) { // The nearer way out along the strokes, if it isn't much longer than the shortest.
      const [a, b] = way(x, y);
      out: for (let t = Math.floor(least); t < least * 2 + 4; t++) for (const s of [1, -1]) { const X = Math.round(x + a * t * s), Y = Math.round(y + b * t * s); if (X >= 0 && Y >= 0 && X < W && Y < H && own[Y * W + X]) { dx = X - x; dy = Y - y; break out; } }
    }
    for (const k of [2, 1.75, 1.5, 1.25, 1]) { const a = Math.round(x + dx * k), b = Math.round(y + dy * k); if (a >= 0 && b >= 0 && a < W && b < H && own[b * W + a]) return b * W + a; }
    return (y + dy) * W + x + dx;
  };
  const land = (x, y) => source(LAND, x, y, cypress[y * W + x] > 0.5 ? BENEATH : ROCKS), house = (x, y) => source(VILLAGE, x, y, cypress[y * W + x] > 0.5 ? BENEATH + 12 : PAST);
  for (let y = 0; y < H; y++) for (let x = 0; x < W; x++) {
    const i = y * W + x, tree = source(CYPRESS, x, y, PAST);
    if (tree >= 0) { whose[i] = CYPRESS; from[i] = tree; } else if (x >= CLEAR) { whose[i] = LAND; from[i] = land(x, y); }
    if (y >= STEEPLE - PAST) inSky[i] = house(x, y);
  }
  for (let y = Math.floor(H * 0.64); y < H + MARGIN; y++) for (let x = -MARGIN; x < MIDDLE + MARGIN; x++) {
    const i = (y + ASIDE[1]) * W + x + ASIDE[0]; if (whose[i] === CYPRESS || y + ASIDE[1] > H / 2) throw new Error('No room for the land beside the cypress');
    whose[i] = LAND_ASIDE; from[i] = land(x < 0 ? -1 - x : x, y < H ? y : 2 * H - 1 - y);
  }
  for (let y = 0; y < STEEPLE + PAST; y++) for (let x = 2200; x < 2480; x++) { // the steeple alone, not the roofs beside it
    const q = house(x, y); if (q < 0) continue;
    const i = (y + APART[1]) * W + x + APART[0]; if (whose[i] === CYPRESS || whose[i] === LAND_ASIDE) throw new Error('No room for the steeple'); whose[i] = VILLAGE; from[i] = q;
  }
  return { whose, from, inSky };
}
