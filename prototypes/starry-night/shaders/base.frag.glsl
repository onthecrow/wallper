// What is under the painted strokes: the painting without its detail, the sky or the ground.
in vec2 vUv;
layout(location = 0) out vec4 oColor;
layout(location = 1) out vec4 oHeight;
uniform sampler2D uSky, uGround, uCells;
uniform bool uIsGround;
void main() {
    vec2 screen = uView.xy + vUv * uView.zw, p = screen - stir(screen); float a = 1.0; vec3 c;
    if (uIsGround) { p -= sway(p); a = smoothstep(0.35, 0.65, max(texture(uMask, toUv(p)).b, texture(uCells, toUv(p)).b)); c = textureLod(uGround, toUv(p), 3.0).rgb * 0.8; }
    else c = textureLod(uSky, toUv(p), 5.0).rgb * 0.82;
    oColor = vec4(c, a); oHeight = vec4(0.12, 0.0, 0.0, a);
}
