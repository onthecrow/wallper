#include "common.glsl"
// What is under the painted strokes: the painting without its detail, the sky or the ground in front of it.
in vec2 vUv;
layout(location = 0) out vec4 oColor;
layout(location = 1) out vec4 oHeight;
uniform sampler2D uPaint; // the sky or the ground
uniform sampler2D uMasks; // the ground, the lit windows
uniform bool uIsGround;

void main() {
    vec2 p = uView.xy + vUv * uView.zw;
    float a = 1.0;
    vec3 c;
    if (uIsGround) {
        p -= sway(p);
        a = smoothstep(0.35, 0.65, texture(uMasks, toUv(p)).r);
        c = textureLod(uPaint, toUv(p), 2.585).rgb * 0.8;
    } else {
        c = textureLod(uPaint, toUv(p), 4.585).rgb * 0.82;
    }
    oColor = vec4(c, a);
    oHeight = vec4(0.12, 0.0, 0.0, a);
}
