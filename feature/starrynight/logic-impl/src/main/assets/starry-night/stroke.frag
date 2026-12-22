#include "common.glsl"
in vec2 vAt;
in vec2 vPaint;
in float vSeed;
in float vThere;
flat in vec3 vShift;
layout(location = 0) out vec4 oColor;
layout(location = 1) out vec4 oHeight;
uniform sampler2D uBristles, uPaint;

void main() {
    float b = texture(uBristles, vec2(vAt.x * 0.22 + vSeed, vAt.y * 0.16 + vSeed * 3.7)).r;
    float ends = min(vAt.x * 7.0, (1.0 - vAt.x) * 4.5) - b * 0.9; // Bristles leave the canvas one after another.
    float a = smoothstep(0.0, 0.35, ends) * smoothstep(1.0, 0.72, abs(vAt.y) + (b - 0.5) * 0.3) * vThere;
    if (a < 0.02) discard;
    oColor = vec4(texture(uPaint, toUv(vPaint)).rgb + vShift, a);
    oHeight = vec4(0.34 + 0.34 * b + 0.22 * (1.0 - vAt.y * vAt.y), 0.0, 0.0, a);
}
