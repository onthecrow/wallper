// Places: x is 0..uAspect, y is 0..1 of the painting's height, y goes down.
uniform highp sampler2D uField;   // the strokes' direction times their speed: sky xy, and that of what is in uLayers
uniform highp sampler2D uMask;    // the land in front of the sky, its trees, the land with the steeple, lit windows; the cypress and the village are in uCells
uniform highp sampler2D uStarMap; // how much of a star's halo it is, which star
uniform highp sampler2D uStir;    // how far a finger has pushed the paint
uniform float uAspect;
uniform vec4 uView;      // the part on the screen: x, y, width, height
uniform vec4 uOn;        // sky, stars, trees, village: 0 still, 1 alive
uniform float uFlowTime; // seconds, faster in the wind
uniform float uTime;     // seconds
uniform vec4 uClock;     // seconds the sky, the stars, the trees and the village have moved for
uniform float uTick;     // the number of the repainting
uniform float uFlow;     // how much the strokes flow
uniform float uBoil;     // how much they are repainted
uniform float uWind;
uniform vec4 uSway;      // the cypress: middle x, half width, top y, base y

float hash(vec2 p) { vec3 q = fract(vec3(p.xyx) * vec3(0.1031, 0.1030, 0.0973)); q += dot(q, q.yzx + 33.33); return fract((q.x + q.y) * q.z); }
float noise(vec2 p) {
    vec2 i = floor(p), f = fract(p); f = f * f * (3.0 - 2.0 * f);
    return mix(mix(hash(i), hash(i + vec2(1, 0)), f.x), mix(hash(i + vec2(0, 1)), hash(i + vec2(1, 1)), f.x), f.y);
}
vec2 toUv(vec2 p) { return p / vec2(uAspect, 1.0); }
vec2 stir(vec2 p) { return texture(uStir, toUv(p)).xy; }
// The cypress leans the more the higher, in two slow waves that climb it.
vec2 sway(vec2 p) {
    float up = clamp((uSway.w - p.y) / (uSway.w - uSway.z), 0.0, 1.2), side = 1.0 - smoothstep(0.6, 1.0, abs(p.x - uSway.x) / uSway.y);
    float w = pow(up, 1.6) * side * uOn.z * (1.0 + 1.5 * uWind);
    return vec2(0.011 * sin(uTime * 0.9 - up * 2.2) + 0.005 * sin(uTime * 1.7 - up * 5.0 + 1.0) + 0.012 * uWind, 0.0) * w;
}
// The wind over the hills, -1..1: gusts from the left, one after another, and what stands near leans together.
float breeze(vec2 p, float clock, float own) {
    float quick = fract(clock / 5040.0 * 1200.0) * 6.2831853, slow = fract(clock / 5040.0 * 530.0) * 6.2831853, gust = fract(clock / 5040.0 * 250.0) * 6.2831853; // Whole times in the 5040 s the clock starts over after.
    return (0.68 * sin(quick - p.x * 12.0 + p.y * 6.0 + own) + 0.32 * sin(slow - p.x * 7.0 - p.y * 4.0)) * (0.7 + 0.3 * sin(gust - p.x * 4.0 + 4.0 * noise(p * 5.0)));
}
