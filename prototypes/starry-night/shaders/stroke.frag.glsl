in vec3 vColor; in vec2 vAt; in vec2 vPaint; in float vSeed; in float vThere; flat in vec3 vShift;
layout(location = 0) out vec4 oColor;
layout(location = 1) out vec4 oHeight;
uniform sampler2D uBristles, uSky, uGround;
uniform bool uIsGround, uFromScan;
void main() {
    float b = texture(uBristles, vec2(vAt.x * 0.22 + vSeed, vAt.y * 0.16 + vSeed * 3.7)).r;
    float ends = min(vAt.x * 7.0, (1.0 - vAt.x) * 4.5) - b * 0.9; // Bristles leave the canvas one after another.
    float a = smoothstep(0.0, 0.35, ends) * smoothstep(1.0, 0.72, abs(vAt.y) + (b - 0.5) * 0.3) * vThere;
    if (a < 0.02) discard;
    vec3 c = vColor * (0.86 + 0.28 * b);
    if (uFromScan) c = uIsGround ? texture(uGround, vPaint / vec2(uAspect, 1.0)).rgb : texture(uSky, vPaint / vec2(uAspect, 1.0)).rgb + vShift;
    float h = (0.34 + 0.34 * b + 0.22 * (1.0 - vAt.y * vAt.y));
    oColor = vec4(c, a); oHeight = vec4(h, 0.0, 0.0, a);
}
