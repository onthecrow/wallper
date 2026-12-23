// Places on the painting: x is 0..uAspect, y is 0..1 of its height, y goes down.
precision highp float;
precision highp int;
precision highp sampler2D;

uniform float uAspect;
uniform vec2 uCorner;  // the place under the screen's top left corner
uniform vec4 uScreen;  // the way over the painting from there along the screen's top edge, xy, and down its side, zw
uniform float uTime;   // seconds, starts over after LOOP
uniform vec4 uCypress; // its middle's x, half its width, its top's y, its base's y

// Whatever repeats does so a whole number of times in LOOP: nothing jumps when the time starts over.
const float LOOP = 5040.0, TURN = 6.2831853;

vec2 toUv(vec2 p) { return p / vec2(uAspect, 1.0); }

// The place under [q] of the screen, 0..1 each way from its top left corner.
vec2 onPainting(vec2 q) { return uCorner + uScreen.xy * q.x + uScreen.zw * q.y; }

// How far a wave has come that goes by about [speed] radians a second.
float phase(float speed) { return uTime * floor(speed * LOOP / TURN + 0.5) * TURN / LOOP; }

float hash(vec2 p) {
    vec3 q = fract(vec3(p.xyx) * vec3(0.1031, 0.1030, 0.0973));
    q += dot(q, q.yzx + 33.33);
    return fract((q.x + q.y) * q.z);
}

float noise(vec2 p) {
    vec2 i = floor(p), f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(hash(i), hash(i + vec2(1, 0)), f.x), mix(hash(i + vec2(0, 1)), hash(i + vec2(1, 1)), f.x), f.y);
}

// The cypress leans the more the higher, in two slow waves that climb it.
vec2 sway(vec2 p) {
    float up = clamp((uCypress.w - p.y) / (uCypress.w - uCypress.z), 0.0, 1.2);
    float side = 1.0 - smoothstep(0.6, 1.0, abs(p.x - uCypress.x) / uCypress.y);
    return vec2(0.011 * sin(phase(0.9) - up * 2.2) + 0.005 * sin(phase(1.7) - up * 5.0 + 1.0), 0.0) * pow(up, 1.6) * side;
}

// The wind over the hills, -1..1: gusts from the left, one after another, and what stands near leans together.
float breeze(vec2 p, float own) {
    float quick = fract(uTime / LOOP * 1200.0) * TURN, slow = fract(uTime / LOOP * 530.0) * TURN;
    float gust = fract(uTime / LOOP * 250.0) * TURN;
    return (0.68 * sin(quick - p.x * 12.0 + p.y * 6.0 + own) + 0.32 * sin(slow - p.x * 7.0 - p.y * 4.0))
        * (0.7 + 0.3 * sin(gust - p.x * 4.0 + 4.0 * noise(p * 5.0)));
}
