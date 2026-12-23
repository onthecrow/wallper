// Where something of the painting ends: a line drawn by hand on the scan as prepare.mjs crops it (4096 x 3286), and near that line the paint's own colour.
export const SIZE = [4096, 3286];
const NEAR = 9; // how far from the line, in pixels of the scan, the colour may move the edge

/**
 * How much of each pixel of the scan (`rgb`, `whole` x `h`) is inside the lines `outlines` and in none of `without`, 0..1.
 * Only the `box` of the picture is looked at: its left edge and its width. `blur` and `polygon` are prepare.mjs's.
 */
export function drawn(rgb, whole, h, { box, outlines, without = [] }, polygon, blur) {
  const k = whole / SIZE[0], left = Math.round(box[0] * k), w = Math.round(box[1] * k), n = w * h, clamp = (x, a = 0, b = 1) => Math.min(b, Math.max(a, x));
  const shape = (points) => polygon(points.map(([x, y]) => [(x * k - left) / w, y / SIZE[1]]), w, h), hand = new Float32Array(n);
  for (const o of outlines) shape(o).forEach((v, i) => { if (v) hand[i] = 1; });
  for (const o of without) shape(o).forEach((v, i) => { if (v) hand[i] = 0; });
  const line = blur(hand, w, h, NEAR * k * 0.6), inside = [], outside = [], out = hand.map((v) => 1 - v), mIn = blur(hand, w, h, 11 * k), mOut = blur(out, w, h, 11 * k), soft = [];
  for (let c = 0; c < 3; c++) {
    const a = new Float32Array(n), b = new Float32Array(n), s = new Float32Array(n);
    for (let i = 0; i < n; i++) { const v = rgb[((i / w | 0) * whole + left + i % w) * 3 + c]; s[i] = v; a[i] = v * hand[i]; b[i] = v * out[i]; }
    inside.push(blur(a, w, h, 11 * k)); outside.push(blur(b, w, h, 11 * k)); soft.push(blur(s, w, h, 1.2 * k));
  }
  const is = new Float32Array(n);
  for (let i = 0; i < n; i++) {
    if (line[i] < 0.02 || line[i] > 0.98) { is[i] = hand[i]; continue; }
    let like = 0, far = 0; // 1: the colour of what is inside the line here, 0: of what is outside it
    for (let c = 0; c < 3; c++) { const a = inside[c][i] / (mIn[i] + 1e-6), b = outside[c][i] / (mOut[i] + 1e-6); like += (soft[c][i] - b) * (a - b); far += (a - b) ** 2; }
    const sure = clamp((Math.sqrt(far) - 12) / 40);
    is[i] = clamp((line[i] - 0.5) * 1.5 + (clamp(like / (far + 1e-6), -0.3, 1.3) - 0.5) * sure * 0.9 + 0.5);
  }
  const even = blur(is.map((v) => (v > 0.5 ? 1 : 0)), w, h, 2.2 * k); // neither single hairs nor holes
  const strip = blur(even.map((v) => clamp((v - 0.5) * 4 + 0.5)), w, h, 0.6), all = new Float32Array(whole * h);
  for (let y = 0; y < h; y++) all.set(strip.subarray(y * w, (y + 1) * w), y * whole + left);
  return all;
}
