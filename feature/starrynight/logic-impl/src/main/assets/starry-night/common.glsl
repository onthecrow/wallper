// Places on the painting: x is 0..uAspect, y is 0..1 of its height, y goes down.
precision highp float;
precision highp int;
precision highp sampler2D;

uniform float uAspect;
uniform vec4 uView;    // the part on the screen: x, y, width, height
uniform float uTime;   // seconds, starts over after LOOP
uniform vec4 uCypress; // its middle's x, half its width, its top's y, its base's y

// Whatever repeats does so a whole number of times in LOOP: nothing jumps when the time starts over.
const float LOOP = 5040.0, TURN = 6.2831853;

vec2 toUv(vec2 p) { return p / vec2(uAspect, 1.0); }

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
