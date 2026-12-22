// Every stroke where it was painted, as a number of its own: what tells the scan's paint apart by strokes. Blue: it is the cypress's, alpha: a star's.
in vec3 vColor; in vec2 vAt; in vec2 vPaint; in float vSeed; in float vThere; flat in vec3 vShift;
layout(location = 0) out vec4 oCell;
uniform sampler2D uBristles;
void main() {
    float b = texture(uBristles, vec2(vAt.x * 0.22 + vSeed, vAt.y * 0.16 + vSeed * 3.7)).r;
    if (min(vAt.x * 7.0, (1.0 - vAt.x) * 4.5) - b * 0.9 < 0.1 || abs(vAt.y) + (b - 0.5) * 0.3 > 0.9) discard;
    oCell = vec4(vShift.x, vShift.x, vShift.y, vShift.z);
}
