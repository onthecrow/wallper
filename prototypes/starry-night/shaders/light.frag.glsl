// Light on the paint's relief, the stars' and the windows' glow.
in vec2 vUv;
layout(location = 0) out vec4 oColor;
uniform sampler2D uPicture, uHeight, uCells;
uniform vec2 uPixel;    // one pixel of the picture
uniform float uRelief;  // 0 none, 1 strong
uniform vec2 uLight;    // where the light comes from, across the picture
uniform float uSharp;   // pixels the slope is taken over
uniform float uStarTime;
uniform vec3 uMoon;     // its middle and its halo's radius
void main() {
    vec2 q = vec2(vUv.x, 1.0 - vUv.y), d = uPixel * uSharp;
    vec3 c = texture(uPicture, q).rgb;
    if (uRelief > 0.0) {
        float r = texture(uHeight, q + vec2(d.x, 0)).r, l = texture(uHeight, q - vec2(d.x, 0)).r, u = texture(uHeight, q + vec2(0, d.y)).r, w = texture(uHeight, q - vec2(0, d.y)).r;
        vec3 n = normalize(vec3((l - r), (w - u), 0.5 / (0.2 + uRelief * 1.2))), to = normalize(vec3(uLight, 0.9)), h = normalize(to + vec3(0, 0, 1));
        float lit = dot(n, to) / to.z, shine = pow(max(dot(n, h), 0.0), 28.0) - pow(h.z, 28.0);
        c *= clamp(mix(1.0, lit, 0.35 + 0.4 * uRelief), 0.45, 1.6);
        c += max(shine, 0.0) * uRelief * 0.26 * (0.05 + c * 1.2);
    }
    vec2 screen = uView.xy + vUv * uView.zw, p = screen - stir(screen);
    vec4 star = texture(uStarMap, toUv(p)); float open = (1.0 - texture(uMask, toUv(p)).r) * (1.0 - texture(uCells, toUv(p - sway(p))).b); // the sky, where nothing stands before it
    float beat = sin(uStarTime * (0.7 + star.g * 0.8) + star.g * 40.0) * 0.6 + sin(uStarTime * (1.9 + star.g) + star.g * 90.0) * 0.4;
    float glow = star.b * uOn.y * open;
    c *= 1.0 + glow * beat * 0.16; c += glow * (0.5 + 0.5 * beat) * vec3(0.10, 0.085, 0.03);
    // The moon: rings of light go out from it, a gleam runs along the crescent the way its paint goes.
    vec2 m = p - uMoon.xy; float far = length(m) / uMoon.z, up = uOn.y * open;
    if (far < 1.7 && up > 0.0) {
        float ring = sin(far * 13.0 - uStarTime * 1.3) * 0.65 + sin(far * 21.0 - uStarTime * 1.9 + 1.7) * 0.35, near = smoothstep(1.7, 0.8, far) * smoothstep(0.30, 0.55, far);
        c *= 1.0 + up * near * ring * (ring > 0.0 ? 0.17 : 0.07); c += up * near * max(ring, 0.0) * vec3(0.07, 0.065, 0.025);
        float orange = smoothstep(0.30, 0.50, c.r - c.b) * smoothstep(0.62, 0.52, far), along = fract(atan(m.y, m.x) / 6.2831853), head = fract(uStarTime / 7.0) * 1.5 - 0.35, d = (along - head) / 0.10;
        c += up * orange * exp(-d * d) * vec3(0.36, 0.27, 0.10);
    }
    // The windows: a candle in each, now low, now flaring, its light on the walls round it.
    float window = smoothstep(0.08, 0.55, texture(uMask, toUv(p)).a) * uOn.w, wall = (textureLod(uMask, toUv(p), 4.0).a * 1.3 + textureLod(uMask, toUv(p), 5.5).a * 7.0) * uOn.w;
    if (window + wall > 0.004) {
        vec2 w = p * 9.0; float low = noise(w + vec2(uTime * 1.1, 3.0)), fast = noise(w * 1.3 + vec2(7.0, uTime * 4.5)) * 0.6 + noise(w + vec2(uTime * 12.0, 11.0)) * 0.4;
        float flame = smoothstep(0.22, 0.72, low * 0.55 + fast * 0.45); // 0: nearly out, 1: flaring
        c *= 1.0 + window * (flame * 1.7 - 0.72); c += window * flame * vec3(0.38, 0.20, 0.0);
        c += min(wall, 0.85) * flame * vec3(0.95, 0.50, 0.08) * (0.30 + c);
    }
    oColor = vec4(c, 1.0);
}
