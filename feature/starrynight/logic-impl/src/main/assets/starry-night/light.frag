#include "common.glsl"
// Light on the paint's relief, the stars', the moon's and the windows' glow.
in vec2 vUv;
layout(location = 0) out vec4 oColor;
uniform sampler2D uPicture, uHeight; // as painted, of the screen's part of the painting or of a little more
uniform sampler2D uMasks; // the land, the lit windows
uniform sampler2D uCells; // the third: how much the cypress covers
uniform sampler2D uGlow;  // which star, how much of its halo it is
uniform vec2 uPixel;      // one pixel of the picture
uniform vec2 uPaintedAt;  // where in the picture the screen's top left corner is
uniform vec4 uPaintedBy;  // the way over it from there along the screen's top edge, xy, and down its side, zw
uniform vec2 uPainted;    // how much of the picture is painted, from its corner
uniform vec2 uLight;      // where the light comes from, across the picture
uniform float uSharp;     // pixels the slope is taken over
uniform vec3 uMoon;       // its middle and its halo's radius
uniform float uLevel;     // how much of it all is there: 0 black, 1 the whole picture
uniform vec3 uTint;       // the user's: what each channel of the picture is multiplied by, all ones without one
uniform vec3 uBeyond;     // what is past the painting's edges, where the settings' screen shows it

// Past what is painted there are pixels of another time.
vec2 inside(vec2 q) { return min(q, uPainted - uPixel * 0.5); }

void main() {
    vec2 q = inside(uPaintedAt + uPaintedBy.xy * vUv.x + uPaintedBy.zw * vUv.y), d = uPixel * uSharp;
    vec3 c = texture(uPicture, q).rgb;
    float right = texture(uHeight, inside(q + vec2(d.x, 0))).r, left = texture(uHeight, q - vec2(d.x, 0)).r;
    float above = texture(uHeight, inside(q + vec2(0, d.y))).r, below = texture(uHeight, q - vec2(0, d.y)).r;
    vec3 n = normalize(vec3(left - right, below - above, 0.357)), to = normalize(vec3(uLight, 0.9));
    vec3 h = normalize(to + vec3(0, 0, 1));
    float lit = dot(n, to) / to.z, shine = pow(max(dot(n, h), 0.0), 28.0) - pow(h.z, 28.0);
    c *= clamp(mix(1.0, lit, 0.75), 0.45, 1.6);
    c += max(shine, 0.0) * 0.26 * (0.05 + c * 1.2);

    vec2 p = onPainting(vUv);
    float sky = (1.0 - texture(uMasks, toUv(p)).r) * (1.0 - texture(uCells, toUv(p - sway(p))).b);
    vec2 star = texture(uGlow, toUv(p)).rg;
    float beat = sin(phase(0.7 + star.r * 0.8) + star.r * 40.0) * 0.6 + sin(phase(1.9 + star.r) + star.r * 90.0) * 0.4;
    float glow = star.g * sky;
    c *= 1.0 + glow * beat * 0.16;
    c += glow * (0.5 + 0.5 * beat) * vec3(0.10, 0.085, 0.03);

    // The moon: rings of light go out from it, a gleam runs along the crescent the way its paint goes.
    vec2 m = p - uMoon.xy;
    float far = length(m) / uMoon.z;
    if (far < 1.7 && sky > 0.0) {
        float ring = sin(far * 13.0 - phase(1.3)) * 0.65 + sin(far * 21.0 - phase(1.9) + 1.7) * 0.35;
        float near = smoothstep(1.7, 0.8, far) * smoothstep(0.30, 0.55, far);
        c *= 1.0 + sky * near * ring * (ring > 0.0 ? 0.17 : 0.07);
        c += sky * near * max(ring, 0.0) * vec3(0.07, 0.065, 0.025);
        float orange = smoothstep(0.30, 0.50, c.r - c.b) * smoothstep(0.62, 0.52, far);
        float along = fract(atan(m.y, m.x) / 6.2831853), head = fract(uTime / 7.0) * 1.5 - 0.35, e = (along - head) / 0.10;
        c += sky * orange * exp(-e * e) * vec3(0.36, 0.27, 0.10);
    }

    // The windows: a candle in each, now low, now flaring, its light on the walls round it.
    float window = smoothstep(0.08, 0.55, texture(uMasks, toUv(p)).g);
    float wall = textureLod(uMasks, toUv(p), 4.0).g * 1.3 + textureLod(uMasks, toUv(p), 5.5).g * 7.0;
    if (window + wall > 0.004) {
        vec2 w = p * 9.0;
        float low = noise(w + vec2(uTime * 1.1, 3.0));
        float fast = noise(w * 1.3 + vec2(7.0, uTime * 4.5)) * 0.6 + noise(w + vec2(uTime * 12.0, 11.0)) * 0.4;
        float flame = smoothstep(0.22, 0.72, low * 0.55 + fast * 0.45); // 0: nearly out, 1: flaring
        c *= 1.0 + window * (flame * 1.7 - 0.72);
        c += window * flame * vec3(0.38, 0.20, 0.0);
        c += min(wall, 0.85) * flame * vec3(0.95, 0.50, 0.08) * (0.30 + c);
    }
    vec2 edge = min(p, vec2(uAspect, 1.0) - p);
    float within = clamp(min(edge.x, edge.y) / (abs(dFdy(vUv.y)) * length(uScreen.zw)) + 0.5, 0.0, 1.0);
    oColor = vec4(mix(uBeyond, min(c, 1.0) * uTint * uLevel, within), 1.0);
}
